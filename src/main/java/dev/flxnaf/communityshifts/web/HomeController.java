package dev.flxnaf.communityshifts.web;

import java.util.List;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class HomeController {
    @GetMapping("/")
    public String home() {
        return "home";
    }

    @GetMapping("/profiles")
    public String profileDraft(Model model) {
        model.addAttribute("residents", List.of());
        model.addAttribute("organizers", List.of());
        model.addAttribute("message", "Demo profiles will appear when profile lookup is connected.");
        return "profiles";
    }
}
