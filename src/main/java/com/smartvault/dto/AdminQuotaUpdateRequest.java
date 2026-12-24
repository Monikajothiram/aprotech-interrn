package com.smartvault.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

public class AdminQuotaUpdateRequest {

    @Min(value = 1048576L, message = "Quota must be at least 1 MB.")
    @Max(value = 1099511627776L, message = "Quota cannot exceed 1 TB.")
    private long quotaBytes;

    public long getQuotaBytes() {
        return quotaBytes;
    }

    public void setQuotaBytes(long quotaBytes) {
        this.quotaBytes = quotaBytes;
    }
}
