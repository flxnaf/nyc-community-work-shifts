package dev.flxnaf.communityshifts.domain;

import java.time.LocalDate;
import java.time.LocalTime;

public record Shift(long id, long organizerId, String task, String worksite, Borough borough,
                    LocalDate shiftDate, LocalTime startTime, LocalTime endTime, int capacity, int payCents) {
}
