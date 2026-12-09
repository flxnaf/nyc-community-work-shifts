package dev.flxnaf.communityshifts.web;

import java.io.Serializable;

public record ActingProfile(Role role, long id, String displayName) implements Serializable {
    public static final String SESSION_KEY = "actingProfile";

    public enum Role {
        RESIDENT, ORGANIZER
    }

    public boolean isResident() {
        return role == Role.RESIDENT;
    }
}
