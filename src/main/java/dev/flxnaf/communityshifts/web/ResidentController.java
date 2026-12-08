package dev.flxnaf.communityshifts.web;

import dev.flxnaf.communityshifts.domain.Borough;
import dev.flxnaf.communityshifts.service.BookingService;
import dev.flxnaf.communityshifts.service.ShiftService;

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
    private final ShiftService shiftService;
    private final BookingService bookingService;

    public ResidentController(ShiftService shiftService, BookingService bookingService) {
        this.shiftService = shiftService;
        this.bookingService = bookingService;
    }

    @GetMapping("/shifts")
    public String browse(@SessionAttribute(name = SESSION_KEY, required = false) ActingProfile profile,
                         @RequestParam(defaultValue = "") String borough, Model model) {
        if (profile == null || !profile.isResident()) {
            return "redirect:/profiles";
        }

        String selected = BrowserPageAdvice.isBorough(borough) ? borough : "";
        model.addAttribute("borough", selected);
        model.addAttribute("shifts", shiftService.listOpenShifts(selected.isEmpty() ? null : Borough.valueOf(selected)));
        return "shifts";
    }

    @GetMapping("/my-shifts")
    public String myShifts(@SessionAttribute(name = SESSION_KEY, required = false) ActingProfile profile, Model model) {
        if (profile == null || !profile.isResident()) {
            return "redirect:/profiles";
        }

        model.addAttribute("signups", bookingService.getResidentShifts(profile.id()));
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
        String message = switch (bookingService.book(profile.id(), shiftId)) {
            case BOOKED -> "Shift booked. You can find it in My shifts.";
            case DUPLICATE -> "You already booked this shift.";
            case FULL -> "This shift is full.";
            case SHIFT_UNAVAILABLE -> "This shift is no longer available.";
        };
        redirect.addFlashAttribute("message", message);
        return "redirect:/shifts";
    }
}
