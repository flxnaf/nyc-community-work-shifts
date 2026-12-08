package dev.flxnaf.communityshifts.service;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Service;

import dev.flxnaf.communityshifts.domain.Borough;
import dev.flxnaf.communityshifts.domain.Shift;
import dev.flxnaf.communityshifts.domain.ShiftAvailability;
import dev.flxnaf.communityshifts.domain.ShiftInput;

@Service
public class ShiftService {
    private static final String SELECT_WITH_USED =
            "SELECT s.id, s.organizer_id, s.task, s.worksite, s.borough, s.shift_date, s.start_time,"
                    + " s.end_time, s.capacity, s.pay_cents,"
                    + " (SELECT COUNT(*) FROM signups g WHERE g.shift_id = s.id) AS used_spots"
                    + " FROM shifts s";
    private static final String ORDER_BY = " ORDER BY s.shift_date, s.start_time, s.id";

    private static final ShiftRowMapper SHIFT_ROW = new ShiftRowMapper();
    private static final RowMapper<ShiftAvailability> AVAILABILITY_ROW = (rs, rownum) -> {
        Shift shift = SHIFT_ROW.mapRow(rs, rownum);
        int remaining = shift.capacity() - rs.getInt("used_spots");
        return new ShiftAvailability(shift, Math.max(remaining, 0));
    };

    private final JdbcTemplate jdbc;
    private final Clock clock;

    public ShiftService(JdbcTemplate jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    public Shift createShift(long organizerId, ShiftInput input) {
        validate(organizerId, input);
        String newtask = input.task().trim();
        String newworksite = input.worksite().trim();

        KeyHolder keys = new GeneratedKeyHolder();
        jdbc.update(con -> {
            PreparedStatement ps = con.prepareStatement(
                    "INSERT INTO shifts (organizer_id, task, worksite, borough, shift_date, start_time,"
                            + " end_time, capacity, pay_cents) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    Statement.RETURN_GENERATED_KEYS);
            ps.setLong(1, organizerId);
            ps.setString(2, newtask);
            ps.setString(3, newworksite);
            ps.setString(4, input.borough().name());
            ps.setObject(5, input.shiftDate());
            ps.setObject(6, input.startTime());
            ps.setObject(7, input.endTime());
            ps.setInt(8, input.capacity());
            ps.setInt(9, input.payCents());
            return ps;
        }, keys);

        long newid = keys.getKey().longValue();
        return new Shift(newid, organizerId, newtask, newworksite, input.borough(), input.shiftDate(),
                input.startTime(), input.endTime(), input.capacity(), input.payCents());
    }

    public List<ShiftAvailability> listOrganizerShifts(long organizerId) {
        return jdbc.query(SELECT_WITH_USED + " WHERE s.organizer_id = ?" + ORDER_BY, AVAILABILITY_ROW, organizerId);
    }

    public List<ShiftAvailability> listOpenShifts(Borough borough) {
        LocalDate today = LocalDate.now(clock);
        LocalTime nowtime = LocalTime.now(clock);

        String where = " WHERE (s.shift_date > ? OR (s.shift_date = ? AND s.start_time > ?))";
        List<Object> args = new ArrayList<Object>();
        args.add(today);
        args.add(today);
        args.add(nowtime);
        if (borough != null) {
            where = where + " AND s.borough = ?";
            args.add(borough.name());
        }

        List<ShiftAvailability> all = jdbc.query(SELECT_WITH_USED + where + ORDER_BY, AVAILABILITY_ROW, args.toArray());

        List<ShiftAvailability> open = new ArrayList<ShiftAvailability>();
        for (int i = 0; i < all.size(); i++) {
            if (all.get(i).remainingSpots() > 0) {
                open.add(all.get(i));
            }
        }
        return open;
    }

    private void validate(long organizerId, ShiftInput input) {
        if (input == null) {
            throw new IllegalArgumentException("Shift details are required.");
        }
        if (isBlank(input.task())) {
            throw new IllegalArgumentException("Task is required.");
        }
        if (isBlank(input.worksite())) {
            throw new IllegalArgumentException("Worksite is required.");
        }
        if (input.borough() == null) {
            throw new IllegalArgumentException("Borough is required.");
        }
        if (input.shiftDate() == null || input.startTime() == null || input.endTime() == null) {
            throw new IllegalArgumentException("Date, start time, and end time are required.");
        }
        if (!input.endTime().isAfter(input.startTime())) {
            throw new IllegalArgumentException("End time must be after start time on the same date.");
        }
        LocalDateTime start = LocalDateTime.of(input.shiftDate(), input.startTime());
        if (!start.isAfter(LocalDateTime.now(clock))) {
            throw new IllegalArgumentException("Start must be in the future.");
        }
        if (input.capacity() <= 0) {
            throw new IllegalArgumentException("Capacity must be at least 1.");
        }
        if (input.payCents() <= 0) {
            throw new IllegalArgumentException("Pay must be greater than zero.");
        }
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM organizers WHERE id = ?", Integer.class, organizerId);
        if (count == null || count == 0) {
            throw new IllegalArgumentException("Unknown organizer.");
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}
