package dev.flxnaf.communityshifts.service;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalTime;

import org.springframework.jdbc.core.RowMapper;

import dev.flxnaf.communityshifts.domain.Borough;
import dev.flxnaf.communityshifts.domain.Shift;

public class ShiftRowMapper implements RowMapper<Shift> {
    public static final String SHIFT_COLUMNS =
            "id, organizer_id, task, worksite, borough, shift_date, start_time, end_time, capacity, pay_cents";

    @Override
    public Shift mapRow(ResultSet rs, int rownum) throws SQLException {
        return new Shift(
                rs.getLong("id"),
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
}
