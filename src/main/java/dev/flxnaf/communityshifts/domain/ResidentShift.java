package dev.flxnaf.communityshifts.domain;

public record ResidentShift(long signupId, Shift shift, SignupStatus status, int earnedCents) {
}
