package dev.flxnaf.communityshifts.web;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

/**
 * Browser operations backed by the project's profile, shift, and booking services.
 * View records contain the fields rendered by the Thymeleaf templates.
 */
public interface BrowserServices {
    List<ActingProfile> profiles(ActingProfile.Role role);

    Optional<ActingProfile> findProfile(ActingProfile.Role role, long id);

    List<ShiftListing> openShifts(String borough);

    List<ShiftListing> postedShifts(long organizerId);

    void postShift(long organizerId, ShiftForm form);

    BookingOutcome book(long residentId, long shiftId);

    Optional<List<RosterRow>> roster(long organizerId, long shiftId);

    CompletionOutcome complete(long organizerId, long signupId);

    List<HistoryRow> history(long residentId);

    record ShiftView(long id, String task, String worksite, String borough, LocalDate shiftDate,
                     LocalTime startTime, LocalTime endTime, int payCents) {}

    record ShiftListing(ShiftView shift, int remainingSpots) {}

    record RosterRow(long signupId, String residentName, SignupStatus status) {}

    record HistoryRow(ShiftView shift, SignupStatus status, int earnedCents) {}

    enum BookingOutcome { BOOKED, DUPLICATE, FULL, SHIFT_UNAVAILABLE }

    enum CompletionOutcome { COMPLETED, ALREADY_COMPLETED, UNAVAILABLE }

    enum SignupStatus { BOOKED, COMPLETED }
}
