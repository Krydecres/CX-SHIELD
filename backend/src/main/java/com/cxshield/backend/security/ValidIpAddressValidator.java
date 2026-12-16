package com.cxshield.backend.security;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

/** Bộ kiểm tra cho {@link ValidIpAddress}; null được bỏ qua để @NotBlank báo lỗi riêng. */
public class ValidIpAddressValidator implements ConstraintValidator<ValidIpAddress, String> {

	@Override
	public boolean isValid(String value, ConstraintValidatorContext context) {
		if (value == null) {
			return true;
		}
		return IpAddressValidator.isValidIpAddress(value);
	}

}
