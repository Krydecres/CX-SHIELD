package com.cxshield.backend.security;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

/**
 * SCRUM-615: ràng buộc định dạng IPv4/IPv6 cho địa chỉ IP trong
 * {@code BlockIpRequest} — sai định dạng bị chặn ngay ở tầng validate DTO
 * (HTTP 400) trước khi service ghi vào {@code blocked_ips}.
 */
@Documented
@Constraint(validatedBy = ValidIpAddressValidator.class)
@Target({ ElementType.FIELD, ElementType.RECORD_COMPONENT, ElementType.PARAMETER })
@Retention(RetentionPolicy.RUNTIME)
public @interface ValidIpAddress {

	String message() default "Địa chỉ IP không đúng định dạng IPv4 hoặc IPv6.";

	Class<?>[] groups() default {};

	Class<? extends Payload>[] payload() default {};

}
