package dev.flxnaf.communityshifts.web;

import java.util.List;
import java.util.Optional;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import static dev.flxnaf.communityshifts.web.ActingProfile.Role.ORGANIZER;
import static dev.flxnaf.communityshifts.web.ActingProfile.Role.RESIDENT;
import static dev.flxnaf.communityshifts.web.ActingProfile.SESSION_KEY;

@Controller
public class ProfileController {
    private final Optional<BrowserServices> services;

    public ProfileController(Optional<BrowserServices> services) {
        this.services = services;
    }

    private static final List<ActingProfile> PREVIEW_PROFILES = List.of(
            new ActingProfile(RESIDENT, 1, "Resident Alex"),
            new ActingProfile(RESIDENT, 2, "Resident Sam"),
            new ActingProfile(RESIDENT, 3, "Resident Jordan"),
            new ActingProfile(ORGANIZER, 1, "Demo City Organizer"));

    @GetMapping("/profiles")
    public String profiles(Model model) {
        model.addAttribute("residents", listProfiles(RESIDENT));
        model.addAttribute("organizers", listProfiles(ORGANIZER));
        return "profiles";
    }

    @PostMapping("/profiles/select")
    public String select(@RequestParam String role, @RequestParam long profileId, HttpServletRequest request,
                         RedirectAttributes redirect) {
        ActingProfile.Role selectedRole = switch (role) {
            case "RESIDENT" -> RESIDENT;
            case "ORGANIZER" -> ORGANIZER;
            default -> null;
        };
        Optional<ActingProfile> selected = selectedRole == null ? Optional.empty()
                : services.map(service -> service.findProfile(selectedRole, profileId))
                        .orElseGet(() -> listProfiles(selectedRole).stream()
                                .filter(profile -> profile.id() == profileId).findFirst());

        if (selected.isEmpty()) {
            redirect.addFlashAttribute("message", "Choose an available demo profile.");
            return "redirect:/profiles";
        }

        ActingProfile profile = selected.get();
        var session = request.getSession();
        request.changeSessionId();
        session.setAttribute(SESSION_KEY, profile);
        return profile.isResident() ? "redirect:/shifts" : "redirect:/organizer/shifts";
    }

    private List<ActingProfile> listProfiles(ActingProfile.Role role) {
        return services.map(service -> service.profiles(role))
                .orElseGet(() -> PREVIEW_PROFILES.stream().filter(profile -> profile.role() == role).toList());
    }
}
