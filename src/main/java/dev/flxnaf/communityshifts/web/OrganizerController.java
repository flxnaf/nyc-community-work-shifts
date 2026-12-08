package dev.flxnaf.communityshifts.web;

import java.util.List;
import java.util.Optional;

import dev.flxnaf.communityshifts.domain.Borough;
import dev.flxnaf.communityshifts.domain.RosterEntry;
import dev.flxnaf.communityshifts.domain.ShiftInput;
import dev.flxnaf.communityshifts.service.BookingService;
import dev.flxnaf.communityshifts.service.CompletionResult;
import dev.flxnaf.communityshifts.service.ShiftService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.SessionAttribute;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import static dev.flxnaf.communityshifts.web.ActingProfile.SESSION_KEY;

@Controller
public class OrganizerController {
    private final ShiftService shiftService;
    private final BookingService bookingService;

    public OrganizerController(ShiftService shiftService, BookingService bookingService) {
        this.shiftService = shiftService;
        this.bookingService = bookingService;
    }

    @GetMapping("/organizer/shifts")
    public String shifts(@SessionAttribute(name = SESSION_KEY, required = false) ActingProfile profile, Model model) {
        if (profile == null || profile.isResident()) {
            return "redirect:/profiles";
        }

        model.addAttribute("shiftForm", ShiftForm.empty());
        return postedShifts(profile.id(), model);
    }

    @PostMapping("/organizer/shifts")
    public String post(@SessionAttribute(name = SESSION_KEY, required = false) ActingProfile profile,
                       @ModelAttribute("shiftForm") ShiftForm form, BindingResult errors, Model model,
                       RedirectAttributes redirect) {
        if (profile == null || profile.isResident()) {
            return "redirect:/profiles";
        }

        if (errors.hasErrors() || !form.isComplete() || !BrowserPageAdvice.isBorough(form.borough())) {
            model.addAttribute("formError", "Enter a task, worksite, borough, date, times, capacity, and pay.");
            return postedShifts(profile.id(), model);
        }
        if (!form.endTime().isAfter(form.startTime())) {
            model.addAttribute("formError", "The end time must be after the start time.");
            return postedShifts(profile.id(), model);
        }
        int payCents;
        try {
            payCents = form.payCents();
        } catch (ArithmeticException invalidPay) {
            model.addAttribute("formError", "Enter a supported dollar amount with at most two decimal places.");
            return postedShifts(profile.id(), model);
        }

        ShiftInput input = new ShiftInput(form.task(), form.worksite(), Borough.valueOf(form.borough()),
                form.shiftDate(), form.startTime(), form.endTime(), form.capacity(), payCents);
        try {
            shiftService.createShift(profile.id(), input);
        } catch (IllegalArgumentException invalidShift) {
            model.addAttribute("formError", "Check the shift details and make sure it starts in the future.");
            return postedShifts(profile.id(), model);
        }

        redirect.addFlashAttribute("message", "Shift posted.");
        return "redirect:/organizer/shifts";
    }

    @GetMapping("/organizer/shifts/{shiftId}/roster")
    public String roster(@SessionAttribute(name = SESSION_KEY, required = false) ActingProfile profile,
                         @PathVariable long shiftId, Model model, RedirectAttributes redirect) {
        if (profile == null || profile.isResident()) {
            return "redirect:/profiles";
        }

        Optional<List<RosterEntry>> roster = bookingService.getRoster(profile.id(), shiftId);
        if (roster.isEmpty()) {
            redirect.addFlashAttribute("message", "This shift roster is unavailable.");
            return "redirect:/organizer/shifts";
        }

        model.addAttribute("shiftId", shiftId);
        model.addAttribute("roster", roster.get());
        return "roster";
    }

    @PostMapping("/organizer/signups/{signupId}/complete")
    public String complete(@SessionAttribute(name = SESSION_KEY, required = false) ActingProfile profile,
                           @PathVariable long signupId, @RequestParam(required = false) Long shiftId,
                           RedirectAttributes redirect) {
        if (profile == null || profile.isResident()) {
            return "redirect:/profiles";
        }

        CompletionResult result = bookingService.complete(profile.id(), signupId);
        redirect.addFlashAttribute("message", switch (result) {
            case COMPLETED -> "Sign-up marked complete.";
            case ALREADY_COMPLETED -> "This sign-up is already complete.";
            case UNAVAILABLE -> "This sign-up is unavailable.";
        });

        if (result == CompletionResult.UNAVAILABLE || shiftId == null || shiftId <= 0) {
            return "redirect:/organizer/shifts";
        }
        // The roster route verifies ownership again. This ID only chooses the redirect.
        redirect.addAttribute("shiftId", shiftId);
        return "redirect:/organizer/shifts/{shiftId}/roster";
    }

    private String postedShifts(long organizerId, Model model) {
        model.addAttribute("shifts", shiftService.listOrganizerShifts(organizerId));
        return "organizer-shifts";
    }
}
