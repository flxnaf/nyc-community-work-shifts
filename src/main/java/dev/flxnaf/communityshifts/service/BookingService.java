package dev.flxnaf.communityshifts.service;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import dev.flxnaf.communityshifts.domain.Borough;
import dev.flxnaf.communityshifts.domain.ResidentShift;
import dev.flxnaf.communityshifts.domain.RosterEntry;
import dev.flxnaf.communityshifts.domain.Shift;
import dev.flxnaf.communityshifts.domain.SignupStatus;

/**
 * Books shifts for residents, shows rosters to the organizer who posted a shift,
 * records completions, and lists a resident's shifts with simulated earnings.
 */
@Service
public class BookingService {
    private static final ZoneId NEW_YORK = ZoneId.of("America/New_York");

    private final JdbcTemplate jdbc;
    private final Clock clock;

    public BookingService(JdbcTemplate jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    /**
     * Reserves one spot. The shift row stays locked until the transaction ends, so
     * concurrent requests for the same shift run their checks one at a time.
     */
    @Transactional
    public BookingResult book(long residentId, long shiftId) {
        List<ShiftSlot> locked = jdbc.query(
                "SELECT shift_date, start_time, capacity FROM shifts WHERE id = ? FOR UPDATE",
                (rs, rowNum) -> new ShiftSlot(
                        rs.getObject("shift_date", LocalDate.class),
                        rs.getObject("start_time", LocalTime.class),
                        rs.getInt("capacity")),
                shiftId);
        if (locked.isEmpty() || !isUpcoming(locked.get(0))) {
            return BookingResult.SHIFT_UNAVAILABLE;
        }

        int existing = count("SELECT COUNT(*) FROM signups WHERE shift_id = ? AND resident_id = ?", shiftId, residentId);
        if (existing > 0) {
            return BookingResult.DUPLICATE;
        }

        int usedSpots = count("SELECT COUNT(*) FROM signups WHERE shift_id = ? AND status IN ('BOOKED', 'COMPLETED')",
                shiftId);
        if (usedSpots >= locked.get(0).capacity()) {
            return BookingResult.FULL;
        }

        try {
            jdbc.update("INSERT INTO signups (shift_id, resident_id, status) VALUES (?, ?, 'BOOKED')",
                    shiftId, residentId);
        } catch (DuplicateKeyException uniquePairViolated) {
            return BookingResult.DUPLICATE;
        }
        return BookingResult.BOOKED;
    }

    /**
     * Returns the sign-ups for a shift the organizer posted. The result is empty both for a
     * missing shift and for another organizer's shift, so the two cases look the same.
     */
    @Transactional(readOnly = true)
    public Optional<List<RosterEntry>> getRoster(long organizerId, long shiftId) {
        if (!ownsShift(organizerId, shiftId)) {
            return Optional.empty();
        }
        List<RosterEntry> roster = jdbc.query("""
                SELECT s.id, s.resident_id, r.display_name, s.status
                FROM signups s
                JOIN residents r ON r.id = s.resident_id
                WHERE s.shift_id = ?
                ORDER BY s.id
                """,
                (rs, rowNum) -> new RosterEntry(
                        rs.getLong("id"),
                        rs.getLong("resident_id"),
                        rs.getString("display_name"),
                        SignupStatus.valueOf(rs.getString("status"))),
                shiftId);
        return Optional.of(roster);
    }

    /**
     * Marks one booked sign-up completed. Only the organizer who posted its shift may do this.
     * Repeating the call changes nothing, so the resident's earnings stay the same.
     */
    @Transactional
    public CompletionResult complete(long organizerId, long signupId) {
        List<SignupRow> locked = jdbc.query(
                "SELECT shift_id, status FROM signups WHERE id = ? FOR UPDATE",
                (rs, rowNum) -> new SignupRow(rs.getLong("shift_id"), SignupStatus.valueOf(rs.getString("status"))),
                signupId);
        if (locked.isEmpty() || !ownsShift(organizerId, locked.get(0).shiftId())) {
            return CompletionResult.UNAVAILABLE;
        }
        if (locked.get(0).status() == SignupStatus.COMPLETED) {
            return CompletionResult.ALREADY_COMPLETED;
        }

        int updated = jdbc.update("UPDATE signups SET status = 'COMPLETED' WHERE id = ? AND status = 'BOOKED'",
                signupId);
        return updated == 1 ? CompletionResult.COMPLETED : CompletionResult.ALREADY_COMPLETED;
    }

    /**
     * Lists the resident's sign-ups with their shifts. A completed sign-up earns the shift's
     * fixed pay; a booked one earns zero.
     */
    @Transactional(readOnly = true)
    public List<ResidentShift> getResidentShifts(long residentId) {
        return jdbc.query("""
                SELECT s.id AS signup_id, s.status,
                       sh.id AS shift_id, sh.organizer_id, sh.task, sh.worksite, sh.borough,
                       sh.shift_date, sh.start_time, sh.end_time, sh.capacity, sh.pay_cents
                FROM signups s
                JOIN shifts sh ON sh.id = s.shift_id
                WHERE s.resident_id = ?
                ORDER BY sh.shift_date, sh.start_time, s.id
                """,
                (rs, rowNum) -> {
                    Shift shift = mapShift(rs);
                    SignupStatus status = SignupStatus.valueOf(rs.getString("status"));
                    int earnedCents = status == SignupStatus.COMPLETED ? shift.payCents() : 0;
                    return new ResidentShift(rs.getLong("signup_id"), shift, status, earnedCents);
                },
                residentId);
    }

    private boolean isUpcoming(ShiftSlot shift) {
        return LocalDateTime.of(shift.date(), shift.start())
                .atZone(NEW_YORK)
                .toInstant()
                .isAfter(clock.instant());
    }

    private boolean ownsShift(long organizerId, long shiftId) {
        List<Long> owners = jdbc.queryForList("SELECT organizer_id FROM shifts WHERE id = ?", Long.class, shiftId);
        return !owners.isEmpty() && owners.get(0) == organizerId;
    }

    private int count(String sql, Object... args) {
        Integer count = jdbc.queryForObject(sql, Integer.class, args);
        return count == null ? 0 : count;
    }

    private static Shift mapShift(ResultSet rs) throws SQLException {
        return new Shift(
                rs.getLong("shift_id"),
                rs.getLong("organizer_id"),
                rs.getString("task"),
                rs.getString("worksite"),
                Borough.valueOf(rs.getString("borough")),
                rs.getObject("shift_date", LocalDate.class),
                rs.getObject("start_time", LocalTime.class),
                rs.getObject("end_time", LocalTime.class),
                rs.getInt("capacity"),
                rs.getInt("pay_cents"));
    }

    private record ShiftSlot(LocalDate date, LocalTime start, int capacity) {
    }

    private record SignupRow(long shiftId, SignupStatus status) {
    }
}
