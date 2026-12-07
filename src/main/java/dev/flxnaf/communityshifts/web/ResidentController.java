package dev.flxnaf.communityshifts.web;

import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.SessionAttribute;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import static dev.flxnaf.communityshifts.web.ActingProfile.SESSION_KEY;

@Controller
public class ResidentController {
    private final Optional<BrowserServices> services;

    public ResidentController(Optional<BrowserServices> services) {
        this.services = services;
    }

    @GetMapping("/shifts")
    public String browse(@SessionAttribute(name = SESSION_KEY, required = false) ActingProfile profile,
                         @RequestParam(defaultValue = "") String borough, Model model) {
        if (profile == null || !profile.isResident()) {
            return "redirect:/profiles";
        }

        String selected = BrowserPageAdvice.isBorough(borough) ? borough : "";
        model.addAttribute("borough", selected);
        model.addAttribute("shifts", services.map(service -> service.openShifts(selected.isEmpty() ? null : selected))
                .orElseGet(List::of));
        return "shifts";
    }

    @GetMapping("/my-shifts")
    public String myShifts(@SessionAttribute(name = SESSION_KEY, required = false) ActingProfile profile, Model model) {
        if (profile == null || !profile.isResident()) {
            return "redirect:/profiles";
        }

        model.addAttribute("signups", services.map(service -> service.history(profile.id())).orElseGet(List::of));
        return "my-shifts";
    }

    @PostMapping("/shifts/{shiftId}/book")
    public String book(@SessionAttribute(name = SESSION_KEY, required = false) ActingProfile profile,
                       @PathVariable long shiftId, @RequestParam(defaultValue = "") String borough,
                       RedirectAttributes redirect) {
        if (profile == null || !profile.isResident()) {
            return "redirect:/profiles";
        }

        if (BrowserPageAdvice.isBorough(borough)) {
            redirect.addAttribute("borough", borough);
        }
        String message = services.map(service -> switch (service.book(profile.id(), shiftId)) {
            case BOOKED -> "Shift booked. You can find it in My shifts.";
            case DUPLICATE -> "You already booked this shift.";
            case FULL -> "This shift is full.";
            case SHIFT_UNAVAILABLE -> "This shift is no longer available.";
        }).orElse("Booking will be available when shift services are connected.");
        redirect.addFlashAttribute("message", message);
        return "redirect:/shifts";
    }
}
