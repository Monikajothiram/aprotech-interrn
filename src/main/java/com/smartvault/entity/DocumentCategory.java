package com.smartvault.entity;

public enum DocumentCategory {
    PDF("PDF Documents"),
    DOCUMENT("Word Documents"),
    SPREADSHEET("Spreadsheets"),
    PRESENTATION("Presentations"),
    TEXT("Text & CSV"),
    IMAGE("Images");

    private final String label;

    DocumentCategory(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    public static DocumentCategory fromExtension(String ext) {
        if (ext == null) {
            return TEXT;
        }
        return switch (ext.toLowerCase()) {
            case "pdf" -> PDF;
            case "docx" -> DOCUMENT;
            case "xlsx" -> SPREADSHEET;
            case "pptx" -> PRESENTATION;
            case "txt", "csv" -> TEXT;
            case "png", "jpg", "jpeg" -> IMAGE;
            default -> TEXT;
        };
    }
}
