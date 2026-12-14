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

import com.cxshield.backend.entity.Branch;
import com.cxshield.backend.platform.TenantAdminRepository;
import com.cxshield.backend.platform.TenantAdminRepository.BusinessRow;
import com.cxshield.backend.repository.BranchRepository;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Chặn API của cơ sở đang bị tạm khoá (SUSPENDED).
 *
 * <p>
 * Áp dụng cho API có {@code businessId} trên path/query, và cả API chỉ có {@code branchId}
 * — khi đó tra ngược chi nhánh về cơ sở (SCRUM-580). Platform admin được miễn để còn mở lại
 * cơ sở; nhóm endpoint công khai và bảo mật tài khoản được miễn ở {@link SsoWebConfig}.
 * </p>
 */
@Component
public class BusinessStatusInterceptor implements HandlerInterceptor {

	private static final Logger log = LoggerFactory.getLogger(BusinessStatusInterceptor.class);

	private final TenantAdminRepository tenantRepository;

	private final BranchRepository branchRepository;

	public BusinessStatusInterceptor(TenantAdminRepository tenantRepository, BranchRepository branchRepository) {
		this.tenantRepository = tenantRepository;
		this.branchRepository = branchRepository;
	}

	@Override
	public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
		Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
		if (authentication == null || !(authentication.getPrincipal() instanceof Jwt)) {
			return true;
		}
		try {
			UUID businessId = resolveBusinessId(request);
			if (businessId == null) {
				return true;
			}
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
			log.warn("Không kiểm tra được trạng thái cơ sở cho {} {}", request.getMethod(), request.getRequestURI(), ex);
			return true;
		}
	}

	private UUID resolveBusinessId(HttpServletRequest request) {
		UUID direct = pathVariable(request, "businessId");
		if (direct != null) {
			return direct;
		}
		// SCRUM-580: nhiều API chỉ có chi nhánh trên path (/branches/{branchId}/complaints,
		// .../google-place, .../alert-rules...). Thiếu bước tra ngược này thì cơ sở bị tạm
		// khoá vẫn đọc được dữ liệu chi nhánh của mình.
		UUID branchId = pathVariable(request, "branchId");
		if (branchId == null) {
			branchId = parseUuid(request.getParameter("branchId"));
		}
		if (branchId != null) {
			return branchRepository.findById(branchId).map(Branch::getBusinessId).orElse(null);
		}
		return parseUuid(request.getParameter("businessId"));
	}

	private static UUID pathVariable(HttpServletRequest request, String name) {
		Object attribute = request.getAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE);
		if (attribute instanceof Map<?, ?> variables) {
			Object raw = variables.get(name);
			if (raw != null) {
				return parseUuid(raw.toString());
			}
		}
		return null;
	}

	private static UUID parseUuid(String raw) {
		if (raw == null || raw.isBlank()) {
			return null;
		}
		try {
			return UUID.fromString(raw.trim());
		}
		catch (IllegalArgumentException ignored) {
			return null;
		}
	}

}
