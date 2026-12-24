package com.smartvault.controller;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.boot.web.servlet.error.ErrorController;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.RequestMapping;

@Controller
public class CustomErrorController implements ErrorController {

    @RequestMapping("/error")
    public String handleError(HttpServletRequest request, Model model) {
        Object statusObj = request.getAttribute(RequestDispatcher.ERROR_STATUS_CODE);
        int status = statusObj != null ? Integer.parseInt(statusObj.toString()) : 500;
        String title = switch (status) {
            case 403 -> "Access Denied";
            case 404 -> "Page Not Found";
            case 413 -> "File Too Large";
            default -> "Something Went Wrong";
        };
        String message = switch (status) {
            case 403 -> "You do not have permission to access this resource.";
            case 404 -> "The page or resource you requested could not be found.";
            case 413 -> "The uploaded file exceeds the configured maximum upload size.";
            default -> "An unexpected error occurred. Please return to the dashboard and try again.";
        };
        model.addAttribute("statusCode", status);
        model.addAttribute("errorTitle", title);
        model.addAttribute("errorMessage", message);
        return "error/error";
    }
}
