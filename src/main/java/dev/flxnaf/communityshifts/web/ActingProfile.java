package dev.flxnaf.communityshifts.web;

public record ActingProfile(Role role, long id, String displayName) {
    public static final String SESSION_KEY = "actingProfile";

    public enum Role {
        RESIDENT, ORGANIZER
    }

    public boolean isResident() {
        return role == Role.RESIDENT;
    }
}
