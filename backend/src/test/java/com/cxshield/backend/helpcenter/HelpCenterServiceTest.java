package com.cxshield.backend.helpcenter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.cxshield.backend.helpcenter.HelpArticleRepository.HelpArticleRow;

class HelpCenterServiceTest {

	private HelpArticleRepository repository;
	private HelpCenterService service;

	@BeforeEach
	void setUp() {
		repository = new HelpArticleRepository(null, true);
		service = new HelpCenterService(repository);
	}

	@Test
	void searchesPublishedArticlesByKeywordCategoryAndIndustry() {
		service.create("Cách quét mã QR", "Khởi tạo", "Hướng dẫn quét mã QR tại quầy", null, "F&B", "D3-09", true);
		service.create("Cài đặt Google Place", "Tích hợp", "Nhập Place ID", null, "Nha khoa", "D3-05", true);
		service.create("Bài nháp", "Khởi tạo", "Chưa công bố", null, "F&B", "D3-09", false);

		assertThat(service.search("QR", null, null, null)).hasSize(1);
		assertThat(service.search(null, "Khởi tạo", null, null)).hasSize(1);
		assertThat(service.search(null, null, "F&B", null)).hasSize(1);
		assertThat(service.search(null, null, null, "D3-09")).hasSize(1);
		assertThat(service.listAllForAdmin()).hasSize(3);
		assertThat(service.listCategories()).containsExactly("Khởi tạo", "Tích hợp");
	}

	@Test
	void slugifiesVietnameseTitleWithoutDiacritics() {
		assertThat(HelpCenterService.slugify("Cách cài đặt QR")).isEqualTo("cach-cai-dat-qr");
		assertThat(HelpCenterService.slugify("Đăng nhập Google Workspace!"))
			.isEqualTo("dang-nhap-google-workspace");
	}

	@Test
	void draftArticleIsNotPubliclyVisible() {
		HelpArticleRow draft = service.create("Bài nháp", "Chung", null, null, null, null, false);
		assertThat(service.search(null, null, null, null)).isEmpty();
		assertThatThrownBy(() -> service.getArticle(draft.slug())).hasMessageContaining("chưa được công bố");
	}

	@Test
	void duplicateSlugIsRejected() {
		service.create("Hướng dẫn QR", "Chung", null, null, null, null, true);
		assertThatThrownBy(() -> service.create("Hướng dẫn QR", "Chung", null, null, null, null, true))
			.hasMessageContaining("trùng");
	}
}
