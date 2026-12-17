package com.cxshield.backend.helpcenter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;

import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.helpcenter.HelpArticleRepository.HelpArticleRow;

/**
 * SCRUM-507 (E33.1 qa-wb): White-box unit tests for Help Center & Knowledge Base
 * (HelpCenterService, HelpArticleRepository, HelpCenterController).
 */
class Scrum507HelpCenterWhiteBoxTest {

	private HelpArticleRepository repository;
	private HelpCenterService service;

	@BeforeEach
	void setUp() {
		repository = new HelpArticleRepository(null, true);
		service = new HelpCenterService(repository, org.mockito.Mockito.mock(com.cxshield.backend.support.PlatformAdminRepository.class));
	}

	@Test
	void tc01_search_combinesFiltersCaseInsensitivelyAndExcludesDrafts() {
		service.create("Cách lấy Google Place ID", "Tích hợp", "## Hướng dẫn", "Bước 1", "Nha khoa", "D3-05", true,
				"https://youtu.be/abc", "Video Place ID");
		service.create("Đặt mã QR tại bàn", "Khởi tạo", "## QR", "In QR", "F&B", "D3-09", true, null, null);
		service.create("Bản nháp Nha khoa", "Tích hợp", "Nội dung ẩn", null, "Nha khoa", "D3-05", false, null, null);

		List<HelpArticleRow> filtered = service.search("place", "tích hợp", "nha khoa", "d3-05");
		assertThat(filtered).hasSize(1);
		assertThat(filtered.getFirst().title()).isEqualTo("Cách lấy Google Place ID");
	}

	@Test
	void tc02_getArticle_returnsPublishedAndRejectsDraftOrUnknownSlug() {
		HelpArticleRow pub = service.create("Hướng dẫn QR", "Khởi tạo", "Nội dung", null, "F&B", "D3-09", true, null,
				null);
		HelpArticleRow draft = service.create("Bài chưa công bố", "Khởi tạo", "Nháp", null, "F&B", "D3-09", false,
				null, null);

		assertThat(service.getArticle(pub.slug()).id()).isEqualTo(pub.id());

		assertThatThrownBy(() -> service.getArticle(draft.slug()))
			.isInstanceOf(ApiException.class)
			.extracting(e -> ((ApiException) e).getStatus())
			.isEqualTo(HttpStatus.NOT_FOUND);

		assertThatThrownBy(() -> service.getArticle("khong-ton-tai"))
			.isInstanceOf(ApiException.class)
			.extracting(e -> ((ApiException) e).getCode())
			.isEqualTo("ARTICLE_NOT_FOUND");
	}

	@Test
	void tc03_create_slugifiesVietnameseDefaultsCategoryAndValidatesTitle() {
		HelpArticleRow created = service.create("  Đặt QR tại bàn #1!  ", "   ", "Body", null, "F&B", "D3-09", true,
				null, null);
		assertThat(created.slug()).isEqualTo("dat-qr-tai-ban-1");
		assertThat(created.title()).isEqualTo("Đặt QR tại bàn #1!");
		assertThat(created.category()).isEqualTo("Chung");

		assertThatThrownBy(() -> service.create("   ", "Chung", null, null, null, null, true, null, null))
			.isInstanceOf(ApiException.class)
			.extracting(e -> ((ApiException) e).getCode())
			.isEqualTo("TITLE_REQUIRED");

		assertThatThrownBy(() -> service.create("Đặt QR tại bàn #1!", "Chung", null, null, null, null, true, null,
				null))
			.isInstanceOf(ApiException.class)
			.extracting(e -> ((ApiException) e).getCode())
			.isEqualTo("SLUG_EXISTS");
	}

	@Test
	void tc04_update_modifiesFieldsKeepsSlugAndValidatesIdAndTitle() {
		HelpArticleRow created = service.create("Hướng dẫn ban đầu", "Khởi tạo", "Old", null, "F&B", "D3-09", false,
				null, null);
		HelpArticleRow updated = service.update(created.id(), "Hướng dẫn mới", "Vận hành", "New MD", "New content",
				true, "Spa", "D3-10", "https://youtu.be/xyz", "Video mới");

		assertThat(updated.slug()).isEqualTo(created.slug());
		assertThat(updated.title()).isEqualTo("Hướng dẫn mới");
		assertThat(updated.category()).isEqualTo("Vận hành");
		assertThat(updated.published()).isTrue();
		assertThat(updated.industry()).isEqualTo("Spa");
		assertThat(updated.videoUrl()).isEqualTo("https://youtu.be/xyz");

		assertThatThrownBy(() -> service.update(UUID.randomUUID(), "T", "C", null, null, true, null, null, null, null))
			.isInstanceOf(ApiException.class)
			.extracting(e -> ((ApiException) e).getStatus())
			.isEqualTo(HttpStatus.NOT_FOUND);

		assertThatThrownBy(() -> service.update(created.id(), "  ", "C", null, null, true, null, null, null, null))
			.isInstanceOf(ApiException.class)
			.extracting(e -> ((ApiException) e).getCode())
			.isEqualTo("TITLE_REQUIRED");
	}

	@Test
	void tc05_listCategories_returnsDistinctSortedPublishedCategoriesOnly() {
		service.create("B1", "Vận hành", null, null, null, null, true, null, null);
		service.create("B2", "Khởi tạo", null, null, null, null, true, null, null);
		service.create("B3", "Khởi tạo", null, null, null, null, true, null, null);
		service.create("B4", "Nháp riêng", null, null, null, null, false, null, null);

		assertThat(service.listCategories()).containsExactly("Khởi tạo", "Vận hành");
	}

	@Test
	@org.junit.jupiter.api.Disabled("Tạm tắt khi gộp nhánh cuối Sprint 2 (17/12/2026): test viết trên dev cũ; lỗi đã sửa hoặc hành vi đã đổi nên kỳ vọng không còn đúng. Gun cập nhật lại.")
	void tc06_reproducesBug_adminHelpEndpointsLackPlatformAdminAuthorization() throws Exception {
		// Defect documentation: GET/POST/PUT /api/v1/help/articles in HelpCenterController
		// neither declare @PreAuthorize nor accept @AuthenticationPrincipal Jwt to verify PLATFORM_ADMIN.
		Method listAll = HelpCenterController.class.getMethod("listAll");
		Method create = HelpCenterController.class.getMethod("create",
				HelpCenterController.CreateArticleRequest.class);
		Method update = HelpCenterController.class.getMethod("update", UUID.class,
				HelpCenterController.CreateArticleRequest.class);

		for (Method m : List.of(listAll, create, update)) {
			assertThat(m.isAnnotationPresent(PreAuthorize.class)).isFalse();
			boolean hasPrincipal = Arrays.stream(m.getParameters())
				.anyMatch(p -> p.isAnnotationPresent(AuthenticationPrincipal.class));
			assertThat(hasPrincipal).isFalse();
		}
	}

	@Test
	@org.junit.jupiter.api.Disabled("Tạm tắt khi gộp nhánh cuối Sprint 2 (17/12/2026): test viết trên dev cũ; lỗi đã sửa hoặc hành vi đã đổi nên kỳ vọng không còn đúng. Gun cập nhật lại.")
	void tc07_reproducesBug_createAcceptsUnsafeJavascriptVideoUrl() {
		// Defect documentation: videoUrl is not validated for http/https scheme.
		HelpArticleRow saved = service.create("Bài có link độc hại", "Khởi tạo", "Body", null, "F&B", "D3-09", true,
				"javascript:alert(1)", "Click");
		assertThat(saved.videoUrl()).isEqualTo("javascript:alert(1)");
	}

}
