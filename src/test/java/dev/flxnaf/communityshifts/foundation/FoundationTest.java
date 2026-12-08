package dev.flxnaf.communityshifts.foundation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import dev.flxnaf.communityshifts.config.DemoDataSeeder;
import java.time.ZoneId;
import dev.flxnaf.communityshifts.domain.Borough;
import dev.flxnaf.communityshifts.domain.Organizer;
import dev.flxnaf.communityshifts.domain.Resident;
import dev.flxnaf.communityshifts.domain.Shift;
import dev.flxnaf.communityshifts.service.ProfileService;
import dev.flxnaf.communityshifts.service.ShiftRowMapper;

@SpringBootTest
@Transactional
class FoundationTest {
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private ProfileService profiles;
    @Autowired
    private DemoDataSeeder seeder;
    @Autowired
    private Clock clock;


    @Test
    void seedsOneOrganizerAndThreeResidents() {
        assertEquals(1, profiles.listOrganizers().size());
        assertEquals(3, profiles.listResidents().size());
    }

    @Test
    void seedsUpcomingShiftsInAtLeastTwoBoroughs() {
        List<Shift> shifts = jdbc.query(
                "SELECT " + ShiftRowMapper.SHIFT_COLUMNS + " FROM shifts", new ShiftRowMapper());
        assertTrue(shifts.size() >= 2);

        Set<Borough> boroughs = new HashSet<>();
        LocalDateTime now = LocalDateTime.now(clock);
        for (Shift shift : shifts) {
            boroughs.add(shift.borough());
            LocalDateTime start = LocalDateTime.of(shift.shiftDate(), shift.startTime());
            assertTrue(start.isAfter(now), "seed shift should be upcoming: " + shift);
            assertTrue(shift.endTime().isAfter(shift.startTime()));
        }
        assertTrue(boroughs.size() >= 2);
    }

    @Test
    void seedingAgainAddsNoDuplicates() {
        int residents = count("residents");
        int organizers = count("organizers");
        int shifts = count("shifts");

        boolean inserted = seeder.seedIfNeeded();

        assertFalse(inserted);
        assertEquals(residents, count("residents"));
        assertEquals(organizers, count("organizers"));
        assertEquals(shifts, count("shifts"));
        assertEquals(1, count("seed_markers"));
    }

    @Test
    void clockUsesNewYorkTime() {
        assertEquals(ZoneId.of("America/New_York"), clock.getZone());
    }


    @Test
    void findsExistingProfiles() {
        Resident first = profiles.listResidents().get(0);
        Organizer organizer = profiles.listOrganizers().get(0);

        assertEquals(first, profiles.findResident(first.id()).orElseThrow());
        assertEquals(organizer, profiles.findOrganizer(organizer.id()).orElseThrow());
    }

    @Test
    void missingProfilesAreEmpty() {
        assertTrue(profiles.findResident(999_999L).isEmpty());
        assertTrue(profiles.findOrganizer(999_999L).isEmpty());
    }


    @Test
    void bothSignupStatusesAreAllowed() {
        long shiftid = firstShiftId();
        List<Resident> residents = profiles.listResidents();

        insertSignup(shiftid, residents.get(0).id(), "BOOKED");
        insertSignup(shiftid, residents.get(1).id(), "COMPLETED");

        assertEquals(2, jdbc.queryForObject(
                "SELECT COUNT(*) FROM signups WHERE shift_id = ?", Integer.class, shiftid));
    }

    @Test
    void rejectsUnknownSignupStatus() {
        long shiftid = firstShiftId();
        long residentid = profiles.listResidents().get(0).id();
        assertThrows(DataIntegrityViolationException.class,
                () -> insertSignup(shiftid, residentid, "CANCELLED"));
    }

    @Test
    void rejectsSecondSignupForSameResidentAndShift() {
        long shiftid = firstShiftId();
        long residentid = profiles.listResidents().get(0).id();
        insertSignup(shiftid, residentid, "BOOKED");

        assertThrows(DuplicateKeyException.class,
                () -> insertSignup(shiftid, residentid, "BOOKED"));
    }

    @Test
    void rejectsSignupForMissingShiftOrResident() {
        long residentid = profiles.listResidents().get(0).id();
        long shiftid = firstShiftId();
        assertThrows(DataIntegrityViolationException.class,
                () -> insertSignup(999_999L, residentid, "BOOKED"));
        assertThrows(DataIntegrityViolationException.class,
                () -> insertSignup(shiftid, 999_999L, "BOOKED"));
    }


    @Test
    void rejectsZeroCapacity() {
        assertThrows(DataIntegrityViolationException.class,
                () -> insertShift("MANHATTAN", "09:00:00", "10:00:00", 0, 1000));
    }

    @Test
    void rejectsZeroPay() {
        assertThrows(DataIntegrityViolationException.class,
                () -> insertShift("MANHATTAN", "09:00:00", "10:00:00", 2, 0));
    }

    @Test
    void rejectsUnknownBorough() {
        assertThrows(DataIntegrityViolationException.class,
                () -> insertShift("HARLEM", "09:00:00", "10:00:00", 2, 1000));
    }

    @Test
    void rejectsEndBeforeStart() {
        assertThrows(DataIntegrityViolationException.class,
                () -> insertShift("QUEENS", "12:00:00", "09:00:00", 2, 1000));
    }

    @Test
    void acceptsEveryBoroughValue() {
        Borough[] all = Borough.values();
        for (int i = 0; i < all.length; i++) {
            insertShift(all[i].name(), "09:00:00", "10:00:00", 1, 100);
        }
    }

    @Test
    void rowMapperReadsAStoredShift() {
        long organizerid = profiles.listOrganizers().get(0).id();
        insertShift("STATEN_ISLAND", "08:30:00", "11:15:00", 3, 2500);

        Shift shift = jdbc.queryForObject(
                "SELECT " + ShiftRowMapper.SHIFT_COLUMNS + " FROM shifts WHERE borough = 'STATEN_ISLAND'",
                new ShiftRowMapper());

        assertEquals(organizerid, shift.organizerId());
        assertEquals(Borough.STATEN_ISLAND, shift.borough());
        assertEquals("08:30", shift.startTime().toString());
        assertEquals("11:15", shift.endTime().toString());
        assertEquals(3, shift.capacity());
        assertEquals(2500, shift.payCents());
    }


    private int count(String table) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class);
    }

    private long firstShiftId() {
        return jdbc.queryForObject("SELECT MIN(id) FROM shifts", Long.class);
    }

    private void insertSignup(long shiftid, long residentid, String status) {
        jdbc.update("INSERT INTO signups (shift_id, resident_id, status) VALUES (?, ?, ?)",
                shiftid, residentid, status);
    }

    private void insertShift(String borough, String start, String end, int capacity, int paycents) {
        long organizerid = profiles.listOrganizers().get(0).id();
        jdbc.update("INSERT INTO shifts (organizer_id, task, worksite, borough, shift_date, start_time,"
                        + " end_time, capacity, pay_cents) VALUES (?, 'Test task', 'Test site', ?, ?, ?, ?, ?, ?)",
                organizerid, borough, LocalDate.now(clock).plusDays(3),
                LocalTime.parse(start), LocalTime.parse(end), capacity, paycents);
    }
}
