package dev.flxnaf.communityshifts.web;

import java.util.List;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.SessionAttribute;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import static dev.flxnaf.communityshifts.web.ActingProfile.SESSION_KEY;

@Controller
public class OrganizerController {
    @GetMapping("/organizer/shifts")
    public String shifts(@SessionAttribute(name = SESSION_KEY, required = false) ActingProfile profile, Model model) {
        if (profile == null || profile.isResident()) {
            return "redirect:/profiles";
        }

        model.addAttribute("shiftForm", ShiftForm.empty());
        return postedShifts(model);
    }

    @PostMapping("/organizer/shifts")
    public String post(@SessionAttribute(name = SESSION_KEY, required = false) ActingProfile profile,
                       @ModelAttribute("shiftForm") ShiftForm form, BindingResult errors, Model model) {
        if (profile == null || profile.isResident()) {
            return "redirect:/profiles";
        }

        if (errors.hasErrors() || !form.isComplete() || !BrowserPageAdvice.isBorough(form.borough())) {
            model.addAttribute("formError", "Enter a task, worksite, borough, date, times, capacity, and pay.");
        } else if (!form.endTime().isAfter(form.startTime())) {
            model.addAttribute("formError", "The end time must be after the start time.");
        } else {
            try {
                form.payCents();
                model.addAttribute("message", "Posting will be available when shift services are connected.");
            } catch (ArithmeticException invalidPay) {
                model.addAttribute("formError", "Enter a supported dollar amount with at most two decimal places.");
            }
        }
        return postedShifts(model);
    }

    @GetMapping("/organizer/shifts/{shiftId}/roster")
    public String roster(@SessionAttribute(name = SESSION_KEY, required = false) ActingProfile profile,
                         @PathVariable long shiftId, Model model) {
        if (profile == null || profile.isResident()) {
            return "redirect:/profiles";
        }

        model.addAttribute("shiftId", shiftId);
        model.addAttribute("roster", List.of());
        return "roster";
    }

    @PostMapping("/organizer/signups/{signupId}/complete")
    public String complete(@SessionAttribute(name = SESSION_KEY, required = false) ActingProfile profile,
                           @PathVariable long signupId, RedirectAttributes redirect) {
        if (profile == null || profile.isResident()) {
            return "redirect:/profiles";
        }

        redirect.addFlashAttribute("message", "Completion will be available when booking services are connected.");
        return "redirect:/organizer/shifts";
    }

    private String postedShifts(Model model) {
        model.addAttribute("shifts", List.of());
        return "organizer-shifts";
    }
}
