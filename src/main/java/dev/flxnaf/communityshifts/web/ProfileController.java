package dev.flxnaf.communityshifts.web;

import java.util.List;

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
    private static final List<ActingProfile> PREVIEW_PROFILES = List.of(
            new ActingProfile(RESIDENT, 1, "Resident Alex"),
            new ActingProfile(RESIDENT, 2, "Resident Sam"),
            new ActingProfile(RESIDENT, 3, "Resident Jordan"),
            new ActingProfile(ORGANIZER, 1, "Demo City Organizer"));

    @GetMapping("/profiles")
    public String profiles(Model model) {
        model.addAttribute("residents", PREVIEW_PROFILES.stream().filter(ActingProfile::isResident).toList());
        model.addAttribute("organizers", PREVIEW_PROFILES.stream().filter(profile -> !profile.isResident()).toList());
        return "profiles";
    }

    @PostMapping("/profiles/select")
    public String select(@RequestParam String role, @RequestParam long profileId, HttpServletRequest request,
                         RedirectAttributes redirect) {
        for (ActingProfile profile : PREVIEW_PROFILES) {
            if (profile.id() == profileId && profile.role().name().equals(role)) {
                request.getSession();
                request.changeSessionId();
                request.getSession().setAttribute(SESSION_KEY, profile);
                return profile.isResident() ? "redirect:/shifts" : "redirect:/organizer/shifts";
            }
        }

        redirect.addFlashAttribute("message", "Choose an available demo profile.");
        return "redirect:/profiles";
    }
}
