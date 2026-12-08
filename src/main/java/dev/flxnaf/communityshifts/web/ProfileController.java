package dev.flxnaf.communityshifts.web;

import java.util.Optional;

import dev.flxnaf.communityshifts.service.ProfileService;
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
    private final ProfileService profiles;

    public ProfileController(ProfileService profiles) {
        this.profiles = profiles;
    }

    @GetMapping("/profiles")
    public String profiles(Model model) {
        model.addAttribute("residents", profiles.listResidents());
        model.addAttribute("organizers", profiles.listOrganizers());
        return "profiles";
    }

    @PostMapping("/profiles/select")
    public String select(@RequestParam String role, @RequestParam long profileId, HttpServletRequest request,
                         RedirectAttributes redirect) {
        Optional<ActingProfile> selected = switch (role) {
            case "RESIDENT" -> profiles.findResident(profileId)
                    .map(resident -> new ActingProfile(RESIDENT, resident.id(), resident.displayName()));
            case "ORGANIZER" -> profiles.findOrganizer(profileId)
                    .map(organizer -> new ActingProfile(ORGANIZER, organizer.id(), organizer.displayName()));
            default -> Optional.empty();
        };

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
}
