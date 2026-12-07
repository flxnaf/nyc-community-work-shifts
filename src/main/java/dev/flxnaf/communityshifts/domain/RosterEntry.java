package dev.flxnaf.communityshifts.domain;

public record RosterEntry(long signupId, long residentId, String residentName, SignupStatus status) {
}
