package com.example.purnima.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * Serves the admin dashboard: {@code /} redirects to {@code /admin}, which is the static page
 * {@code classpath:/static/admin/index.html}. The dashboard reads the /api/cache/** and
 * /api/trace/** endpoints; it is not itself behind the API key, but those endpoints are.
 */
@Controller
public class AdminController {

    @GetMapping("/")
    public String root() {
        return "redirect:/admin";
    }

    @GetMapping("/admin")
    public String admin() {
        return "forward:/admin/index.html";
    }
}