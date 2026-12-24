package com.smartvault.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class DocumentRenameRequest {

    @NotBlank(message = "Document title is required.")
    @Size(min = 1, max = 200, message = "Document title must be between 1 and 200 characters.")
    private String title;

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }
}
