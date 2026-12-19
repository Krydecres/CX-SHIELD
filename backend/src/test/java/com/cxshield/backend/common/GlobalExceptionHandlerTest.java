package com.cxshield.backend.common;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import com.cxshield.backend.db.DatabaseException;

class GlobalExceptionHandlerTest {

	private MockMvc mockMvc;

	@RestController
	static class DummyController {
		@GetMapping("/api/v1/test-ping")
		public String ping(@RequestParam String requiredParam) {
			return requiredParam;
		}

		@GetMapping("/api/v1/test-not-found")
		public String notFound() throws NoResourceFoundException {
			throw new NoResourceFoundException(HttpMethod.GET, "/api/v1/does-not-exist", "/api/v1/does-not-exist");
		}

		@GetMapping("/api/v1/test-crash")
		public String crash() {
			throw new RuntimeException("Sensitive JDBC SQL details");
		}

		@GetMapping("/api/v1/test-duplicate")
		public String duplicate() {
			throw new DatabaseException(409, "23505", "duplicate key value violates unique constraint loyalty_tiers_business_min_points_uidx");
		}
	}

	@BeforeEach
	void setUp() {
		mockMvc = MockMvcBuilders.standaloneSetup(new DummyController())
				.setControllerAdvice(new GlobalExceptionHandler())
				.build();
	}

	@Test
	void wrongHttpMethod_returns405WithStandardErrorBody() throws Exception {
		mockMvc.perform(post("/api/v1/test-ping").param("requiredParam", "ok"))
				.andExpect(status().isMethodNotAllowed())
				.andExpect(jsonPath("$.code").value("METHOD_NOT_ALLOWED"));
	}

	@Test
	void missingRequiredParam_returns400WithStandardErrorBody() throws Exception {
		mockMvc.perform(get("/api/v1/test-ping"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("BAD_REQUEST"));
	}

	@Test
	void noResourceFound_returns404WithStandardErrorBody() throws Exception {
		mockMvc.perform(get("/api/v1/test-not-found"))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("NOT_FOUND"));
	}

	@Test
	void unhandledException_returns500WithoutLeakingDetails() throws Exception {
		mockMvc.perform(get("/api/v1/test-crash"))
				.andExpect(status().isInternalServerError())
				.andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
				.andExpect(jsonPath("$.message").value("Đã xảy ra lỗi máy chủ, vui lòng thử lại sau."));
	}

	@Test
	void duplicateTierThreshold_returns409WithoutLeakingDatabaseDetails() throws Exception {
		mockMvc.perform(get("/api/v1/test-duplicate"))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("CONFLICT"))
				.andExpect(jsonPath("$.message").value("Giá trị này đã tồn tại trong cơ sở."));
	}

}
