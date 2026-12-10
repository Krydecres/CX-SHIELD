package com.cxshield.backend.security;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.HandlerMapping;

import com.cxshield.backend.platform.TenantAdminRepository;
import com.cxshield.backend.platform.TenantAdminRepository.BusinessRow;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Chặn API của cơ sở đang bị tạm khoá (SUSPENDED).
 * Chỉ áp dụng cho API có {@code businessId} trên path/query; platform admin được miễn
 * để còn mở lại cơ sở.
 */
@Component
public class BusinessStatusInterceptor implements HandlerInterceptor {

	private static final Logger log = LoggerFactory.getLogger(BusinessStatusInterceptor.class);

	private final TenantAdminRepository tenantRepository;

	public BusinessStatusInterceptor(TenantAdminRepository tenantRepository) {
		this.tenantRepository = tenantRepository;
	}

	@Override
	public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
		Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
		if (authentication == null || !(authentication.getPrincipal() instanceof Jwt)) {
			return true;
		}
		UUID businessId = resolveBusinessId(request);
		if (businessId == null) {
			return true;
		}
		try {
			Optional<BusinessRow> business = tenantRepository.findBusiness(businessId);
			if (business.isEmpty() || !"SUSPENDED".equalsIgnoreCase(business.get().status())) {
				return true;
			}
			response.setStatus(HttpServletResponse.SC_FORBIDDEN);
			response.setContentType("application/json;charset=UTF-8");
			response.getWriter()
				.write("{\"code\":\"BUSINESS_SUSPENDED\",\"message\":\"Cơ sở đang bị tạm khoá. Vui lòng liên hệ quản trị viên.\"}");
			return false;
		}
		catch (Exception ex) {
			// Lỗi tra cứu không được biến thành lỗi 403 hàng loạt; ghi log để điều tra.
			log.warn("Không kiểm tra được trạng thái cơ sở {}", businessId, ex);
			return true;
		}
	}

	private static UUID resolveBusinessId(HttpServletRequest request) {
		Object attribute = request.getAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE);
		if (attribute instanceof Map<?, ?> variables) {
			Object raw = variables.get("businessId");
			if (raw != null) {
				try {
					return UUID.fromString(raw.toString());
				}
				catch (IllegalArgumentException ignored) {
					return null;
				}
			}
		}
		String query = request.getParameter("businessId");
		if (query != null && !query.isBlank()) {
			try {
				return UUID.fromString(query);
			}
			catch (IllegalArgumentException ignored) {
				return null;
			}
		}
		return null;
	}
}
