package com.smartvault.dto;

public class DocumentMoveRequest {

    private String targetFolderUuid;

    public String getTargetFolderUuid() {
        return targetFolderUuid;
    }

    public void setTargetFolderUuid(String targetFolderUuid) {
        this.targetFolderUuid = targetFolderUuid;
    }
}
