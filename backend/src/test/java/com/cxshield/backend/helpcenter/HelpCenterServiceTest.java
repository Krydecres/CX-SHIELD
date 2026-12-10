package com.cxshield.backend.helpcenter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.oauth2.jwt.Jwt;

import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.helpcenter.HelpArticleRepository.HelpArticleRow;
import com.cxshield.backend.support.PlatformAdminRepository;

@ExtendWith(MockitoExtension.class)
class HelpCenterServiceTest {

	@Mock
	private PlatformAdminRepository adminRepository;

	@Mock
	private Jwt jwt;

	private HelpArticleRepository repository;
	private HelpCenterService service;

	@BeforeEach
	void setUp() {
		repository = new HelpArticleRepository(null, true);
		service = new HelpCenterService(repository, adminRepository);
	}

	@Test
	void searchesPublishedArticlesByKeywordCategoryAndIndustry() {
		service.create("Cách quét mã QR", "Khởi tạo", "Hướng dẫn quét mã QR tại quầy", null, "F&B", "D3-09",
				true, null, null);
		service.create("Cài đặt Google Place", "Tích hợp", "Nhập Place ID", null, "Nha khoa", "D3-05",
				true, null, null);
		service.create("Bài nháp", "Khởi tạo", "Chưa công bố", null, "F&B", "D3-09", false, null, null);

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
		HelpArticleRow draft = service.create("Bài nháp", "Chung", null, null, null, null, false, null, null);
		assertThat(service.search(null, null, null, null)).isEmpty();
		assertThatThrownBy(() -> service.getArticle(draft.slug())).hasMessageContaining("chưa được công bố");
	}

	@Test
	void duplicateSlugIsRejected() {
		service.create("Hướng dẫn QR", "Chung", null, null, null, null, true, null, null);
		assertThatThrownBy(() -> service.create("Hướng dẫn QR", "Chung", null, null, null, null, true, null, null))
			.hasMessageContaining("trùng");
	}

	@Test
	void keepsVideoMetadataAndSearchesByVideoTitle() {
		HelpArticleRow article = service.create("Cách đặt QR tại bàn", "Khởi tạo", "## QR", "Nội dung",
				"Cà phê & đồ uống", "D3-09", true,
				"https://www.youtube.com/watch?v=example", "Xem hướng dẫn 60 giây");

		assertThat(article.videoUrl()).isEqualTo("https://www.youtube.com/watch?v=example");
		assertThat(article.videoTitle()).isEqualTo("Xem hướng dẫn 60 giây");
		assertThat(service.search("60 giây", null, null, null)).containsExactly(article);
	}

	// SCRUM-591: người dùng thường không được quản lý bài viết trợ giúp của nền tảng.
	@Test
	void nonPlatformAdminIsRejected() {
		when(adminRepository.isPlatformAdmin(jwt)).thenReturn(false);

		assertThatThrownBy(() -> service.requireAdmin(jwt)).isInstanceOf(ApiException.class)
			.hasMessageContaining("nhân sự vận hành nền tảng");
	}

	@Test
	void platformAdminIsAllowed() {
		when(adminRepository.isPlatformAdmin(jwt)).thenReturn(true);

		service.requireAdmin(jwt);
	}

	@Test
	void missingJwtIsRejected() {
		when(adminRepository.isPlatformAdmin(null)).thenReturn(false);

		assertThatThrownBy(() -> service.requireAdmin(null)).isInstanceOf(ApiException.class);
	}

	// SCRUM-592: videoUrl được render thành liên kết nên phải chặn scheme nguy hiểm.
	@Test
	void createRejectsJavascriptVideoUrl() {
		assertThatThrownBy(() -> service.create("Bài có video độc", "Chung", null, null, null, null, true,
				"javascript:alert(1)", null))
			.isInstanceOf(ApiException.class)
			.hasMessageContaining("http:// hoặc https://");

		assertThat(service.listAllForAdmin()).isEmpty();
	}

	@Test
	void updateRejectsJavascriptVideoUrlAndKeepsOldValue() {
		HelpArticleRow article = service.create("Bài có video", "Chung", null, null, null, null, true,
				"https://www.youtube.com/watch?v=ok", "Xem");

		assertThatThrownBy(() -> service.update(article.id(), "Bài có video", "Chung", null, null, true, null, null,
				"javascript:alert(1)", "Xem"))
			.isInstanceOf(ApiException.class);

		assertThat(service.listAllForAdmin().getFirst().videoUrl())
			.isEqualTo("https://www.youtube.com/watch?v=ok");
	}

	@Test
	void acceptsHttpAndHttpsVideoUrlsAndEmptyValue() {
		assertThat(service.create("Video http", "Chung", null, null, null, null, true,
				"http://cdn.example.com/a.mp4", null).videoUrl())
			.isEqualTo("http://cdn.example.com/a.mp4");
		assertThat(service.create("Video https", "Chung", null, null, null, null, true,
				"https://cdn.example.com/b.mp4", null).videoUrl())
			.isEqualTo("https://cdn.example.com/b.mp4");
		assertThat(service.create("Không video", "Chung", null, null, null, null, true, "   ", null).videoUrl())
			.isNull();
	}

	@Test
	void rejectsNonHttpSchemesAndMalformedUrls() {
		for (String bad : new String[] { "javascript:alert(1)", "data:text/html;base64,PHNjcmlwdD4=",
				"//evil.example.com/x.mp4", "ftp://example.com/x.mp4", "not a url" }) {
			assertThatThrownBy(() -> service.create("Bài " + bad, "Chung", null, null, null, null, true, bad, null))
				.isInstanceOf(ApiException.class);
		}
	}
}
