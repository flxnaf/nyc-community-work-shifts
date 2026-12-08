package dev.flxnaf.communityshifts.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import dev.flxnaf.communityshifts.domain.Borough;
import dev.flxnaf.communityshifts.domain.Shift;
import dev.flxnaf.communityshifts.domain.ShiftAvailability;
import dev.flxnaf.communityshifts.domain.ShiftInput;

@SpringBootTest
@Transactional
class ShiftServiceTest {
    @Autowired
    private ShiftService shifts;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private Clock clock;

    private long organizerid;
    private long otherorganizerid;
    private long[] residentids;
    private LocalDate future;

    @BeforeEach
    void setUp() {
        organizerid = jdbc.queryForObject("SELECT MIN(id) FROM organizers", Long.class);
        jdbc.update("INSERT INTO organizers (display_name) VALUES ('Other Organizer')");
        otherorganizerid = jdbc.queryForObject("SELECT MAX(id) FROM organizers", Long.class);

        List<Long> ids = jdbc.queryForList("SELECT id FROM residents ORDER BY id", Long.class);
        residentids = new long[ids.size()];
        for (int i = 0; i < ids.size(); i++) {
            residentids[i] = ids.get(i);
        }
        future = LocalDate.now(clock).plusDays(4);
    }


    @Test
    void createStoresTheShiftForThatOrganizer() {
        Shift shift = shifts.createShift(organizerid, cleanup(Borough.QUEENS, 2));

        assertTrue(shift.id() > 0);
        assertEquals(organizerid, shift.organizerId());
        assertEquals("Park cleanup", shift.task());
        assertEquals(2050, shift.payCents());

        ShiftAvailability listed = find(shifts.listOrganizerShifts(organizerid), shift.id());
        assertEquals(2, listed.remainingSpots());
    }

    @Test
    void createTrimsTaskAndWorksite() {
        ShiftInput input = new ShiftInput("  Park cleanup  ", "  Queensbridge Park ", Borough.QUEENS,
                future, LocalTime.of(10, 0), LocalTime.of(12, 0), 2, 2050);
        Shift shift = shifts.createShift(organizerid, input);
        assertEquals("Park cleanup", shift.task());
        assertEquals("Queensbridge Park", shift.worksite());
    }

    @Test
    void createRejectsMissingFields() {
        assertRejected(null);
        assertRejected(new ShiftInput(" ", "Site", Borough.QUEENS, future, LocalTime.of(10, 0), LocalTime.of(12, 0), 2, 100));
        assertRejected(new ShiftInput("Task", "", Borough.QUEENS, future, LocalTime.of(10, 0), LocalTime.of(12, 0), 2, 100));
        assertRejected(new ShiftInput("Task", "Site", null, future, LocalTime.of(10, 0), LocalTime.of(12, 0), 2, 100));
        assertRejected(new ShiftInput("Task", "Site", Borough.QUEENS, null, LocalTime.of(10, 0), LocalTime.of(12, 0), 2, 100));
        assertRejected(new ShiftInput("Task", "Site", Borough.QUEENS, future, null, LocalTime.of(12, 0), 2, 100));
        assertRejected(new ShiftInput("Task", "Site", Borough.QUEENS, future, LocalTime.of(10, 0), null, 2, 100));
    }

    @Test
    void createRejectsEndNotAfterStart() {
        assertRejected(new ShiftInput("Task", "Site", Borough.QUEENS, future, LocalTime.of(12, 0), LocalTime.of(10, 0), 2, 100));
        assertRejected(new ShiftInput("Task", "Site", Borough.QUEENS, future, LocalTime.of(10, 0), LocalTime.of(10, 0), 2, 100));
    }

    @Test
    void createRejectsAPastStart() {
        LocalDate yesterday = LocalDate.now(clock).minusDays(1);
        assertRejected(new ShiftInput("Task", "Site", Borough.QUEENS, yesterday, LocalTime.of(10, 0), LocalTime.of(12, 0), 2, 100));
    }

    @Test
    void createRejectsZeroCapacityOrPay() {
        assertRejected(new ShiftInput("Task", "Site", Borough.QUEENS, future, LocalTime.of(10, 0), LocalTime.of(12, 0), 0, 100));
        assertRejected(new ShiftInput("Task", "Site", Borough.QUEENS, future, LocalTime.of(10, 0), LocalTime.of(12, 0), 2, 0));
    }

    @Test
    void createRejectsUnknownOrganizer() {
        assertThrows(IllegalArgumentException.class, () -> shifts.createShift(999_999L, cleanup(Borough.QUEENS, 2)));
    }

    @Test
    void rejectedShiftIsNotStored() {
        int before = countShifts();
        assertRejected(new ShiftInput("Task", "Site", Borough.QUEENS, future, LocalTime.of(10, 0), LocalTime.of(12, 0), 0, 100));
        assertEquals(before, countShifts());
    }


    @Test
    void organizerSeesOnlyTheirOwnShifts() {
        Shift mine = shifts.createShift(organizerid, cleanup(Borough.QUEENS, 2));
        Shift theirs = shifts.createShift(otherorganizerid, cleanup(Borough.BRONX, 2));

        List<ShiftAvailability> mylist = shifts.listOrganizerShifts(organizerid);
        assertTrue(contains(mylist, mine.id()));
        assertFalse(contains(mylist, theirs.id()));
        for (ShiftAvailability item : mylist) {
            assertEquals(organizerid, item.shift().organizerId());
        }

        List<ShiftAvailability> theirlist = shifts.listOrganizerShifts(otherorganizerid);
        assertEquals(1, theirlist.size());
        assertEquals(theirs.id(), theirlist.get(0).shift().id());
    }

    @Test
    void organizerListKeepsPastAndFullShifts() {
        long pastid = insertPastShift();
        Shift full = shifts.createShift(organizerid, cleanup(Borough.QUEENS, 1));
        signUp(full.id(), residentids[0], "BOOKED");

        List<ShiftAvailability> mylist = shifts.listOrganizerShifts(organizerid);
        assertTrue(contains(mylist, pastid));
        assertEquals(0, find(mylist, full.id()).remainingSpots());
    }


    @Test
    void remainingSpotsCountBothBookedAndCompleted() {
        Shift shift = shifts.createShift(organizerid, cleanup(Borough.QUEENS, 3));
        signUp(shift.id(), residentids[0], "BOOKED");
        signUp(shift.id(), residentids[1], "COMPLETED");

        assertEquals(1, find(shifts.listOrganizerShifts(organizerid), shift.id()).remainingSpots());
        assertEquals(1, find(shifts.listOpenShifts(Borough.QUEENS), shift.id()).remainingSpots());
    }

    @Test
    void completingASignupDoesNotFreeItsSpot() {
        Shift shift = shifts.createShift(organizerid, cleanup(Borough.QUEENS, 2));
        signUp(shift.id(), residentids[0], "BOOKED");
        assertEquals(1, find(shifts.listOrganizerShifts(organizerid), shift.id()).remainingSpots());

        jdbc.update("UPDATE signups SET status = 'COMPLETED' WHERE shift_id = ?", shift.id());
        assertEquals(1, find(shifts.listOrganizerShifts(organizerid), shift.id()).remainingSpots());
    }


    @Test
    void openShiftsHideFullShifts() {
        Shift full = shifts.createShift(organizerid, cleanup(Borough.QUEENS, 2));
        signUp(full.id(), residentids[0], "BOOKED");
        signUp(full.id(), residentids[1], "COMPLETED");

        assertFalse(contains(shifts.listOpenShifts(null), full.id()));
        assertFalse(contains(shifts.listOpenShifts(Borough.QUEENS), full.id()));
    }

    @Test
    void openShiftsHidePastShifts() {
        long pastid = insertPastShift();
        assertFalse(contains(shifts.listOpenShifts(null), pastid));
    }

    @Test
    void openShiftsFilterByBorough() {
        Shift queens = shifts.createShift(organizerid, cleanup(Borough.QUEENS, 2));
        Shift bronx = shifts.createShift(organizerid, cleanup(Borough.BRONX, 2));

        List<ShiftAvailability> queenslist = shifts.listOpenShifts(Borough.QUEENS);
        assertTrue(contains(queenslist, queens.id()));
        assertFalse(contains(queenslist, bronx.id()));
        for (ShiftAvailability item : queenslist) {
            assertEquals(Borough.QUEENS, item.shift().borough());
        }
    }

    @Test
    void nullBoroughIncludesEveryBorough() {
        Shift queens = shifts.createShift(organizerid, cleanup(Borough.QUEENS, 2));
        Shift bronx = shifts.createShift(organizerid, cleanup(Borough.BRONX, 2));

        List<ShiftAvailability> all = shifts.listOpenShifts(null);
        assertTrue(contains(all, queens.id()));
        assertTrue(contains(all, bronx.id()));
    }

    @Test
    void openShiftsComeFromEveryOrganizer() {
        Shift theirs = shifts.createShift(otherorganizerid, cleanup(Borough.QUEENS, 2));
        assertTrue(contains(shifts.listOpenShifts(Borough.QUEENS), theirs.id()));
    }


    private ShiftInput cleanup(Borough borough, int capacity) {
        return new ShiftInput("Park cleanup", "Queensbridge Park", borough, future,
                LocalTime.of(10, 0), LocalTime.of(12, 0), capacity, 2050);
    }

    private void assertRejected(ShiftInput input) {
        assertThrows(IllegalArgumentException.class, () -> shifts.createShift(organizerid, input));
    }

    //createShift refuses past dates, so a past shift goes straight into the table
    private long insertPastShift() {
        jdbc.update("INSERT INTO shifts (organizer_id, task, worksite, borough, shift_date, start_time, end_time,"
                        + " capacity, pay_cents) VALUES (?, 'Old cleanup', 'Old site', 'QUEENS', ?, ?, ?, 2, 1000)",
                organizerid, LocalDate.now(clock).minusDays(2), LocalTime.of(10, 0), LocalTime.of(12, 0));
        return jdbc.queryForObject("SELECT MAX(id) FROM shifts", Long.class);
    }

    private void signUp(long shiftid, long residentid, String status) {
        jdbc.update("INSERT INTO signups (shift_id, resident_id, status) VALUES (?, ?, ?)", shiftid, residentid, status);
    }

    private int countShifts() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM shifts", Integer.class);
    }

    private static boolean contains(List<ShiftAvailability> list, long shiftid) {
        for (ShiftAvailability item : list) {
            if (item.shift().id() == shiftid) {
                return true;
            }
        }
        return false;
    }

    private static ShiftAvailability find(List<ShiftAvailability> list, long shiftid) {
        for (ShiftAvailability item : list) {
            if (item.shift().id() == shiftid) {
                return item;
            }
        }
        throw new AssertionError("shift " + shiftid + " not in list");
    }
}
