package com.sk.usermanager.external;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/** The /external demo page; the buttons call the /api/external/** endpoints from the browser. */
@Controller
public class ExternalPageController {

    @GetMapping("/external")
    public String page(Model model) {
        model.addAttribute("nav", "external");
        return "external";
    }
}
