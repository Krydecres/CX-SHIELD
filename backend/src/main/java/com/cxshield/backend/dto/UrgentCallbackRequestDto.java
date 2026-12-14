package com.cxshield.backend.dto;

import java.util.UUID;

public record UrgentCallbackRequestDto(UUID responseId, String customerPhone) {
}
