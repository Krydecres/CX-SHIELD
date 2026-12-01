package com.cxshield.backend.brand.dto;

import java.util.UUID;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * DTO cho API cấu hình thương hiệu trang khảo sát (SCRUM-276 / D3-06).
 */
public final class BrandDtos {

	private BrandDtos() {
	}

	public record BrandSettingsResponse(UUID businessId, String logoUrl, String primaryColor, String thankYouMessage) {
	}

	public record UpdateBrandSettingsRequest(
			@Size(max = 1000, message = "Đường dẫn logo tối đa 1000 ký tự.") String logoUrl,
			@NotBlank(message = "Mã màu thương hiệu không được để trống.")
			@Pattern(regexp = "^#[0-9A-Fa-f]{6}$", message = "Mã màu phải có dạng #RRGGBB.") String primaryColor,
			@Size(max = 500, message = "Thông điệp cảm ơn tối đa 500 ký tự.") String thankYouMessage) {
	}

}
