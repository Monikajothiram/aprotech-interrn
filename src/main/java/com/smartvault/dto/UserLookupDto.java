package com.smartvault.dto;

public record UserLookupDto(
        String userUuid,
        String fullName,
        String email
) {
}
