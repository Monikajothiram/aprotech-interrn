package com.smartvault.controller;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
public class UserPageController {

    @GetMapping("/dashboard")
    public String dashboard(Model model) {
        model.addAttribute("activeNav", "dashboard");
        model.addAttribute("pageTitle", "Dashboard");
        return "dashboard/index";
    }

    @GetMapping("/documents")
    public String documents(@RequestParam(value = "folder", required = false) String folderUuid,
                            @RequestParam(value = "q", required = false) String query,
                            Model model) {
        model.addAttribute("activeNav", "documents");
        model.addAttribute("pageTitle", "My Documents");
        model.addAttribute("initialFolder", folderUuid != null ? folderUuid : "");
        model.addAttribute("initialQuery", query != null ? query : "");
        return "documents/list";
    }

    @GetMapping("/folders")
    public String folders(Model model) {
        model.addAttribute("activeNav", "folders");
        model.addAttribute("pageTitle", "My Folders");
        return "folders/index";
    }

    @GetMapping("/shared-with-me")
    public String sharedWithMe(Model model) {
        model.addAttribute("activeNav", "shared-with-me");
        model.addAttribute("pageTitle", "Shared With Me");
        return "sharing/shared-with-me";
    }

    @GetMapping("/shared-by-me")
    public String sharedByMe(Model model) {
        model.addAttribute("activeNav", "shared-by-me");
        model.addAttribute("pageTitle", "Shared By Me");
        return "sharing/shared-by-me";
    }

    @GetMapping("/recent")
    public String recent(Model model) {
        model.addAttribute("activeNav", "recent");
        model.addAttribute("pageTitle", "Recent Files");
        return "documents/recent";
    }

    @GetMapping("/favorites")
    public String favorites(Model model) {
        model.addAttribute("activeNav", "favorites");
        model.addAttribute("pageTitle", "Favorites");
        return "documents/favorites";
    }

    @GetMapping("/recycle-bin")
    public String recycleBin(Model model) {
        model.addAttribute("activeNav", "recycle-bin");
        model.addAttribute("pageTitle", "Recycle Bin");
        return "documents/recycle-bin";
    }

    @GetMapping("/activity")
    public String activity(Model model) {
        model.addAttribute("activeNav", "activity");
        model.addAttribute("pageTitle", "Activity Logs");
        return "activity/index";
    }

    @GetMapping("/notifications")
    public String notifications(Model model) {
        model.addAttribute("activeNav", "notifications");
        model.addAttribute("pageTitle", "Notifications");
        return "notifications/index";
    }

    @GetMapping("/reports")
    public String reports(Model model) {
        model.addAttribute("activeNav", "reports");
        model.addAttribute("pageTitle", "Reports & Analytics");
        return "reports/index";
    }

    @GetMapping("/settings")
    public String settings(Model model) {
        model.addAttribute("activeNav", "settings");
        model.addAttribute("pageTitle", "Settings");
        return "settings/index";
    }
}
