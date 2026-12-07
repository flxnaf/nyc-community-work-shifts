package dev.flxnaf.communityshifts.web;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.SessionAttribute;

import static dev.flxnaf.communityshifts.web.ActingProfile.SESSION_KEY;

@ControllerAdvice(assignableTypes = {
        HomeController.class, ProfileController.class, ResidentController.class, OrganizerController.class
})
public class BrowserPageAdvice {
    private final Optional<BrowserServices> services;

    public BrowserPageAdvice(Optional<BrowserServices> services) {
        this.services = services;
    }

    private static final Map<String, String> BOROUGHS;

    static {
        Map<String, String> boroughs = new LinkedHashMap<>();
        boroughs.put("BRONX", "Bronx");
        boroughs.put("BROOKLYN", "Brooklyn");
        boroughs.put("MANHATTAN", "Manhattan");
        boroughs.put("QUEENS", "Queens");
        boroughs.put("STATEN_ISLAND", "Staten Island");
        BOROUGHS = Collections.unmodifiableMap(boroughs);
    }

    static boolean isBorough(String borough) {
        return BOROUGHS.containsKey(borough);
    }

    @ModelAttribute("actingProfile")
    public ActingProfile actingProfile(@SessionAttribute(name = SESSION_KEY, required = false) ActingProfile profile) {
        return profile;
    }

    @ModelAttribute("servicesAvailable")
    public boolean servicesAvailable() {
        return services.isPresent();
    }

    @ModelAttribute("boroughs")
    public Map<String, String> boroughs() {
        return BOROUGHS;
    }
}
