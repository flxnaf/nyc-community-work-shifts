package dev.flxnaf.communityshifts.web;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;

import org.springframework.format.annotation.DateTimeFormat;

public record ShiftForm(
        String task,
        String worksite,
        String borough,
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate shiftDate,
        @DateTimeFormat(iso = DateTimeFormat.ISO.TIME) LocalTime startTime,
        @DateTimeFormat(iso = DateTimeFormat.ISO.TIME) LocalTime endTime,
        Integer capacity,
        BigDecimal pay
) {
    public static ShiftForm empty() {
        return new ShiftForm("", "", "", null, null, null, null, null);
    }

    public boolean isComplete() {
        return task != null && !task.isBlank()
                && worksite != null && !worksite.isBlank()
                && shiftDate != null && startTime != null && endTime != null
                && capacity != null && capacity > 0 && pay != null && pay.signum() > 0;
    }

    public int payCents() {
        return pay.movePointRight(2).intValueExact();
    }
}
