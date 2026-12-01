package com.cxshield.backend.dto;

import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record QrCodeRequestDto(
        @NotNull(message = "Chi nhánh không được để trống")
        UUID branchId,

        String code,

        String type, // TABLE, AREA, STAFF, SHIFT, DEPARTMENT

        String name,

        UUID shiftId,

        UUID membershipId,

        String status
) {
    public QrCodeRequestDto(UUID branchId, String code, String type, String name) {
        this(branchId, code, type, name, null, null, null);
    }
}
