package dev.flxnaf.communityshifts.domain;

public record SignUp(long id, long shiftId, long residentId, SignupStatus status) {
}
