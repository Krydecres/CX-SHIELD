package com.cxshield.backend.helpcenter;

import java.text.Normalizer;
import java.time.OffsetDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;

import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.common.ExternalUrlValidator;
import com.cxshield.backend.helpcenter.HelpArticleRepository.HelpArticleRow;
import com.cxshield.backend.support.PlatformAdminRepository;

/** SCRUM-469 / E33.1 — tìm kiếm bài viết theo ngành, màn hình và danh mục. */
@Service
public class HelpCenterService {

	private final HelpArticleRepository repository;
	private final PlatformAdminRepository adminRepository;

	public HelpCenterService(HelpArticleRepository repository, PlatformAdminRepository adminRepository) {
		this.repository = repository;
		this.adminRepository = adminRepository;
	}

	/**
	 * SCRUM-591: nội dung Trung tâm Trợ giúp là tài sản chung của toàn nền tảng. Chỉ nhân sự
	 * vận hành mới được xem bản nháp và sửa bài; người dùng thường chỉ đọc qua
	 * {@code /api/v1/public/help/**}.
	 */
	public void requireAdmin(Jwt jwt) {
		if (adminRepository == null || !adminRepository.isPlatformAdmin(jwt)) {
			throw new ApiException(HttpStatus.FORBIDDEN, "PLATFORM_ADMIN_REQUIRED",
					"Chỉ nhân sự vận hành nền tảng mới được quản lý bài viết trợ giúp.");
		}
	}

	public List<HelpArticleRow> search(String query, String category, String industry, String screenCode) {
		String needle = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
		return repository.findAll()
			.stream()
			.filter(HelpArticleRow::published)
			.filter(a -> category == null || category.isBlank() || category.equalsIgnoreCase(a.category()))
			.filter(a -> industry == null || industry.isBlank() || industry.equalsIgnoreCase(a.industry()))
			.filter(a -> screenCode == null || screenCode.isBlank() || screenCode.equalsIgnoreCase(a.screenCode()))
			.filter(a -> needle.isEmpty() || matches(a, needle))
			.sorted(Comparator.comparing(HelpArticleRow::updatedAt,
					Comparator.nullsLast(Comparator.reverseOrder())))
			.toList();
	}

	public List<HelpArticleRow> listAllForAdmin() {
		return repository.findAll()
			.stream()
			.sorted(Comparator.comparing(HelpArticleRow::updatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
			.toList();
	}

	public HelpArticleRow getArticle(String slug) {
		HelpArticleRow row = repository.findBySlug(slug)
			.orElseThrow(() -> ApiException.notFound("ARTICLE_NOT_FOUND", "Không tìm thấy bài viết."));
		if (!row.published()) {
			throw ApiException.notFound("ARTICLE_NOT_FOUND", "Bài viết chưa được công bố.");
		}
		return row;
	}

	public List<String> listCategories() {
		return repository.findAll()
			.stream()
			.filter(HelpArticleRow::published)
			.map(HelpArticleRow::category)
			.filter(c -> c != null && !c.isBlank())
			.distinct()
			.sorted()
			.toList();
	}

	public HelpArticleRow create(String title, String category, String bodyMarkdown, String content, String industry,
			String screenCode, boolean published, String videoUrl, String videoTitle) {
		if (title == null || title.isBlank()) {
			throw ApiException.badRequest("TITLE_REQUIRED", "Vui lòng nhập tiêu đề bài viết.");
		}
		String safeVideoUrl = ExternalUrlValidator.requireHttpUrl(videoUrl, "Đường dẫn video", "INVALID_VIDEO_URL");
		String slug = slugify(title);
		if (repository.findBySlug(slug).isPresent()) {
			throw ApiException.badRequest("SLUG_EXISTS", "Tiêu đề này đã trùng với một bài viết khác.");
		}
		OffsetDateTime now = OffsetDateTime.now();
		return repository.insert(new HelpArticleRow(UUID.randomUUID(), slug, title.trim(),
				category == null || category.isBlank() ? "Chung" : category.trim(), bodyMarkdown, content, published,
				industry, screenCode, safeVideoUrl, videoTitle, now, now));
	}

	public HelpArticleRow update(UUID id, String title, String category, String bodyMarkdown, String content,
			boolean published, String industry, String screenCode, String videoUrl, String videoTitle) {
		HelpArticleRow old = repository.findById(id)
			.orElseThrow(() -> ApiException.notFound("ARTICLE_NOT_FOUND", "Không tìm thấy bài viết."));
		if (title == null || title.isBlank()) {
			throw ApiException.badRequest("TITLE_REQUIRED", "Vui lòng nhập tiêu đề bài viết.");
		}
		// SCRUM-592: validate trước khi ghi để không lưu scheme nguy hiểm vào bài viết.
		String safeVideoUrl = ExternalUrlValidator.requireHttpUrl(videoUrl, "Đường dẫn video", "INVALID_VIDEO_URL");
		repository.update(id, title.trim(), category == null || category.isBlank() ? "Chung" : category.trim(),
				bodyMarkdown, content, published, industry, screenCode, safeVideoUrl, videoTitle);
		return repository.findById(id).orElse(old);
	}

	private static boolean matches(HelpArticleRow article, String needle) {
		return contains(article.title(), needle) || contains(article.content(), needle)
				|| contains(article.bodyMarkdown(), needle) || contains(article.category(), needle)
				|| contains(article.industry(), needle) || contains(article.screenCode(), needle)
				|| contains(article.videoTitle(), needle);
	}

	private static boolean contains(String value, String needle) {
		return value != null && value.toLowerCase(Locale.ROOT).contains(needle);
	}

	static String slugify(String title) {
		String normalized = Normalizer.normalize(title.replace("đ", "d").replace("Đ", "d"), Normalizer.Form.NFD)
			.replaceAll("\\p{M}", "")
			.toLowerCase(Locale.ROOT)
			.replaceAll("[^a-z0-9]+", "-")
			.replaceAll("^-|-$", "");
		return normalized.isEmpty() ? "bai-viet-" + UUID.randomUUID().toString().substring(0, 8) : normalized;
	}
}
