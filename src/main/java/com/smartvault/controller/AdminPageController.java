package com.smartvault.controller;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;

@Controller
@RequestMapping("/admin")
@PreAuthorize("hasRole('ADMIN')")
public class AdminPageController {

    @GetMapping
    public String dashboard(Model model) {
        model.addAttribute("activeNav", "admin-dashboard");
        model.addAttribute("pageTitle", "Admin Dashboard");
        return "admin/dashboard";
    }

    @GetMapping("/users")
    public String users(Model model) {
        model.addAttribute("activeNav", "admin-users");
        model.addAttribute("pageTitle", "User Management");
        return "admin/users";
    }

    @GetMapping("/documents")
    public String documents(Model model) {
        model.addAttribute("activeNav", "admin-documents");
        model.addAttribute("pageTitle", "Document Metadata");
        return "admin/documents";
    }

    @GetMapping("/audit-logs")
    public String auditLogs(Model model) {
        model.addAttribute("activeNav", "admin-audit");
        model.addAttribute("pageTitle", "System Audit Logs");
        return "admin/audit-logs";
    }

    @GetMapping("/reports")
    public String reports(Model model) {
        model.addAttribute("activeNav", "admin-reports");
        model.addAttribute("pageTitle", "Admin Reports");
        return "admin/reports";
    }
}
