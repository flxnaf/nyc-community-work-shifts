package dev.flxnaf.communityshifts.service;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.JdbcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import dev.flxnaf.communityshifts.domain.Borough;
import dev.flxnaf.communityshifts.domain.ResidentShift;
import dev.flxnaf.communityshifts.domain.RosterEntry;
import dev.flxnaf.communityshifts.domain.SignupStatus;

import static dev.flxnaf.communityshifts.service.BookingResult.BOOKED;
import static dev.flxnaf.communityshifts.service.BookingResult.DUPLICATE;
import static dev.flxnaf.communityshifts.service.BookingResult.FULL;
import static dev.flxnaf.communityshifts.service.BookingResult.SHIFT_UNAVAILABLE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

/**
 * Runs BookingService against an in-memory H2 database. Each test inserts its own fixture:
 * one organizer who posts a two-spot shift, a second organizer, and residents A, B and C.
 * Tests are not wrapped in a transaction, so the service's own transactions and row locks
 * behave as they do in the running app.
 */
@JdbcTest
@Import({BookingService.class, BookingServiceTest.FixedClock.class})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class BookingServiceTest {
    private static final ZoneId NEW_YORK = ZoneId.of("America/New_York");
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 1);
    private static final LocalTime NOW = LocalTime.of(9, 0);
    private static final int PAY_CENTS = 4500;
    private static final long MISSING_ID = 999_999L;

    @TestConfiguration
    static class FixedClock {
        @Bean
        @Primary
        Clock fixedClock() {
            return Clock.fixed(ZonedDateTime.of(TODAY, NOW, NEW_YORK).toInstant(), NEW_YORK);
        }
    }

    @Autowired
    private BookingService bookings;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private DataSource dataSource;

    private long organizer;
    private long otherOrganizer;
    private long residentA;
    private long residentB;
    private long residentC;
    private long twoSpotShift;

    @BeforeEach
    void insertFixture() {
        new ResourceDatabasePopulator(new ClassPathResource("booking-test-schema.sql")).execute(dataSource);
        jdbc.update("DELETE FROM signups");
        jdbc.update("DELETE FROM shifts");
        jdbc.update("DELETE FROM residents");
        jdbc.update("DELETE FROM organizers");

        organizer = insert("INSERT INTO organizers (display_name) VALUES (?)", "Parks Organizer");
        otherOrganizer = insert("INSERT INTO organizers (display_name) VALUES (?)", "Other Organizer");
        residentA = resident("Resident A");
        residentB = resident("Resident B");
        residentC = resident("Resident C");
        twoSpotShift = shift(organizer, TODAY.plusDays(5), LocalTime.of(10, 0), 2);
    }

    // ---- book ----

    @Test
    void twoSpotDemoBooksTwoResidentsThenReportsDuplicateAndFull() {
        assertThat(bookings.book(residentA, twoSpotShift)).isEqualTo(BOOKED);
        assertThat(bookings.book(residentA, twoSpotShift)).isEqualTo(DUPLICATE);
        assertThat(usedSpots(twoSpotShift)).isEqualTo(1);

        assertThat(bookings.book(residentB, twoSpotShift)).isEqualTo(BOOKED);
        assertThat(bookings.book(residentC, twoSpotShift)).isEqualTo(FULL);
        assertThat(usedSpots(twoSpotShift)).isEqualTo(2);
    }

    @Test
    void residentWhoAlreadyHoldsASpotOnAFullShiftGetsDuplicate() {
        bookings.book(residentA, twoSpotShift);
        bookings.book(residentB, twoSpotShift);

        assertThat(bookings.book(residentA, twoSpotShift)).isEqualTo(DUPLICATE);
    }

    @Test
    void missingShiftIsUnavailable() {
        assertThat(bookings.book(residentA, MISSING_ID)).isEqualTo(SHIFT_UNAVAILABLE);
    }

    @Test
    void shiftThatHasStartedIsUnavailable() {
        long yesterday = shift(organizer, TODAY.minusDays(1), LocalTime.of(10, 0), 2);
        long startsNow = shift(organizer, TODAY, NOW, 2);
        long startsInOneMinute = shift(organizer, TODAY, NOW.plusMinutes(1), 2);

        assertThat(bookings.book(residentA, yesterday)).isEqualTo(SHIFT_UNAVAILABLE);
        assertThat(bookings.book(residentA, startsNow)).isEqualTo(SHIFT_UNAVAILABLE);
        assertThat(bookings.book(residentA, startsInOneMinute)).isEqualTo(BOOKED);
        assertThat(usedSpots(yesterday) + usedSpots(startsNow)).isZero();
    }

    @Test
    void completedSignupsStillUseASpot() {
        bookings.book(residentA, twoSpotShift);
        bookings.book(residentB, twoSpotShift);
        bookings.complete(organizer, signupId(residentA, twoSpotShift));

        assertThat(bookings.book(residentC, twoSpotShift)).isEqualTo(FULL);
    }

    @Test
    void competingRequestsForTheLastSpotBookExactlyOne() throws Exception {
        long oneSpotShift = shift(organizer, TODAY.plusDays(3), LocalTime.of(8, 0), 1);
        List<Long> residents = new ArrayList<>();
        for (int i = 1; i <= 8; i++) {
            residents.add(resident("Racer " + i));
        }

        List<BookingResult> results = runTogether(residents.stream()
                .map(resident -> (Callable<BookingResult>) () -> bookings.book(resident, oneSpotShift))
                .toList());

        assertThat(results).filteredOn(result -> result == BOOKED).hasSize(1);
        assertThat(results).filteredOn(result -> result == FULL).hasSize(7);
        assertThat(usedSpots(oneSpotShift)).isEqualTo(1);
    }

    @Test
    void sameResidentSubmittingTwiceAtOnceBooksOnce() throws Exception {
        List<BookingResult> results = runTogether(List.<Callable<BookingResult>>of(
                () -> bookings.book(residentA, twoSpotShift),
                () -> bookings.book(residentA, twoSpotShift)));

        assertThat(results).containsExactlyInAnyOrder(BOOKED, DUPLICATE);
        assertThat(usedSpots(twoSpotShift)).isEqualTo(1);
    }

    // ---- getRoster ----

    @Test
    void owningOrganizerSeesTheRoster() {
        bookings.book(residentA, twoSpotShift);
        bookings.book(residentB, twoSpotShift);

        Optional<List<RosterEntry>> roster = bookings.getRoster(organizer, twoSpotShift);

        assertThat(roster).hasValueSatisfying(entries -> {
            assertThat(entries).extracting(RosterEntry::residentName).containsExactly("Resident A", "Resident B");
            assertThat(entries).extracting(RosterEntry::residentId).containsExactly(residentA, residentB);
            assertThat(entries).extracting(RosterEntry::status).containsOnly(SignupStatus.BOOKED);
        });
    }

    @Test
    void ownedShiftWithNoSignupsHasAnEmptyRoster() {
        assertThat(bookings.getRoster(organizer, twoSpotShift)).hasValueSatisfying(entries -> assertThat(entries).isEmpty());
    }

    @Test
    void rosterIsHiddenFromOtherOrganizersAndForMissingShifts() {
        bookings.book(residentA, twoSpotShift);

        assertThat(bookings.getRoster(otherOrganizer, twoSpotShift)).isEmpty();
        assertThat(bookings.getRoster(organizer, MISSING_ID)).isEmpty();
    }

    // ---- complete ----

    @Test
    void organizerCompletesASignupOnce() {
        bookings.book(residentA, twoSpotShift);
        long signup = signupId(residentA, twoSpotShift);

        assertThat(bookings.complete(organizer, signup)).isEqualTo(CompletionResult.COMPLETED);
        assertThat(bookings.complete(organizer, signup)).isEqualTo(CompletionResult.ALREADY_COMPLETED);
        assertThat(status(signup)).isEqualTo("COMPLETED");
    }

    @Test
    void otherOrganizerCannotCompleteASignup() {
        bookings.book(residentA, twoSpotShift);
        long signup = signupId(residentA, twoSpotShift);

        assertThat(bookings.complete(otherOrganizer, signup)).isEqualTo(CompletionResult.UNAVAILABLE);
        assertThat(status(signup)).isEqualTo("BOOKED");
    }

    @Test
    void missingSignupIsUnavailable() {
        assertThat(bookings.complete(organizer, MISSING_ID)).isEqualTo(CompletionResult.UNAVAILABLE);
    }

    // ---- getResidentShifts ----

    @Test
    void earningsAppearOnlyAfterCompletionAndStayTheSame() {
        long secondShift = shift(organizer, TODAY.plusDays(6), LocalTime.of(13, 0), 3);
        bookings.book(residentA, twoSpotShift);
        bookings.book(residentA, secondShift);

        assertThat(bookings.getResidentShifts(residentA))
                .extracting(ResidentShift::status, ResidentShift::earnedCents)
                .containsExactly(tuple(SignupStatus.BOOKED, 0), tuple(SignupStatus.BOOKED, 0));

        long signup = signupId(residentA, twoSpotShift);
        bookings.complete(organizer, signup);
        bookings.complete(organizer, signup);

        assertThat(bookings.getResidentShifts(residentA))
                .extracting(ResidentShift::signupId, ResidentShift::status, ResidentShift::earnedCents)
                .containsExactly(
                        tuple(signup, SignupStatus.COMPLETED, PAY_CENTS),
                        tuple(signupId(residentA, secondShift), SignupStatus.BOOKED, 0));
    }

    @Test
    void residentSeesOnlyTheirOwnShiftsWithFullShiftDetails() {
        bookings.book(residentA, twoSpotShift);
        bookings.book(residentB, twoSpotShift);

        List<ResidentShift> shifts = bookings.getResidentShifts(residentB);

        assertThat(shifts).hasSize(1);
        ResidentShift only = shifts.get(0);
        assertThat(only.signupId()).isEqualTo(signupId(residentB, twoSpotShift));
        assertThat(only.shift().id()).isEqualTo(twoSpotShift);
        assertThat(only.shift().organizerId()).isEqualTo(organizer);
        assertThat(only.shift().task()).isEqualTo("Plaza cleanup");
        assertThat(only.shift().worksite()).isEqualTo("Union Square");
        assertThat(only.shift().borough()).isEqualTo(Borough.MANHATTAN);
        assertThat(only.shift().shiftDate()).isEqualTo(TODAY.plusDays(5));
        assertThat(only.shift().startTime()).isEqualTo(LocalTime.of(10, 0));
        assertThat(only.shift().endTime()).isEqualTo(LocalTime.of(13, 0));
        assertThat(only.shift().capacity()).isEqualTo(2);
        assertThat(only.shift().payCents()).isEqualTo(PAY_CENTS);
    }

    @Test
    void residentWithNoSignupsHasNoShifts() {
        assertThat(bookings.getResidentShifts(residentC)).isEmpty();
    }

    // ---- helpers ----

    private <T> List<T> runTogether(List<Callable<T>> tasks) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(tasks.size());
        try {
            CountDownLatch start = new CountDownLatch(1);
            List<Future<T>> futures = new ArrayList<>();
            for (Callable<T> task : tasks) {
                futures.add(pool.submit(() -> {
                    start.await();
                    return task.call();
                }));
            }
            start.countDown();
            List<T> results = new ArrayList<>();
            for (Future<T> future : futures) {
                results.add(future.get(10, TimeUnit.SECONDS));
            }
            return results;
        } finally {
            pool.shutdownNow();
        }
    }

    private long resident(String name) {
        return insert("INSERT INTO residents (display_name) VALUES (?)", name);
    }

    private long shift(long organizerId, LocalDate date, LocalTime start, int capacity) {
        return insert("""
                INSERT INTO shifts (organizer_id, task, worksite, borough, shift_date, start_time, end_time,
                                    capacity, pay_cents)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                organizerId, "Plaza cleanup", "Union Square", "MANHATTAN", date, start, start.plusHours(3),
                capacity, PAY_CENTS);
    }

    private long insert(String sql, Object... args) {
        KeyHolder keys = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            for (int i = 0; i < args.length; i++) {
                statement.setObject(i + 1, args[i]);
            }
            return statement;
        }, keys);
        return keys.getKey().longValue();
    }

    private int usedSpots(long shiftId) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM signups WHERE shift_id = ?", Integer.class, shiftId);
    }

    private long signupId(long residentId, long shiftId) {
        return jdbc.queryForObject("SELECT id FROM signups WHERE resident_id = ? AND shift_id = ?", Long.class,
                residentId, shiftId);
    }

    private String status(long signupId) {
        return jdbc.queryForObject("SELECT status FROM signups WHERE id = ?", String.class, signupId);
    }
}
