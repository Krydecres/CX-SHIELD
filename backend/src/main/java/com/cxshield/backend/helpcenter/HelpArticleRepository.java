package com.cxshield.backend.helpcenter;

import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Repository;

import com.cxshield.backend.config.SmokeTestMode;
import com.cxshield.backend.supabase.SupabaseAdminClient;
import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** Kho bài viết Help Center (SCRUM-469 / E33.1). */
@Repository
public class HelpArticleRepository {

	private static final ParameterizedTypeReference<List<HelpArticleRow>> ROWS = new ParameterizedTypeReference<>() {
	};

	private final SupabaseAdminClient supabase;
	private final boolean smokeMode;
	private final Map<UUID, HelpArticleRow> store = new ConcurrentHashMap<>();

	public HelpArticleRepository() {
		this(null, true);
	}

	@Autowired
	public HelpArticleRepository(SupabaseAdminClient supabase, @Autowired(required = false) SmokeTestMode smokeTestMode) {
		this(supabase, smokeTestMode != null && smokeTestMode.isEnabled());
	}

	HelpArticleRepository(SupabaseAdminClient supabase, boolean smokeMode) {
		this.supabase = supabase;
		this.smokeMode = smokeMode || supabase == null || !supabase.isEnabled();
	}

	public List<HelpArticleRow> findAll() {
		if (smokeMode) {
			return List.copyOf(store.values());
		}
		return supabase.select("help_articles", Map.of("select", "*"), ROWS);
	}

	public Optional<HelpArticleRow> findBySlug(String slug) {
		if (smokeMode) {
			return store.values().stream().filter(a -> slug.equals(a.slug())).findFirst();
		}
		return supabase.select("help_articles", Map.of("select", "*", "slug", "eq." + slug), ROWS)
			.stream()
			.findFirst();
	}

	public Optional<HelpArticleRow> findById(UUID id) {
		if (smokeMode) {
			return Optional.ofNullable(store.get(id));
		}
		return supabase.select("help_articles", Map.of("select", "*", "id", "eq." + id), ROWS)
			.stream()
			.findFirst();
	}

	public HelpArticleRow insert(HelpArticleRow row) {
		if (smokeMode) {
			store.put(row.id(), row);
			return row;
		}
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("id", row.id());
		body.put("slug", row.slug());
		body.put("title", row.title());
		body.put("category", row.category());
		body.put("body_markdown", row.bodyMarkdown());
		body.put("content", row.content());
		body.put("is_published", row.published());
		body.put("industry", row.industry());
		body.put("screen_code", row.screenCode());
		body.put("video_url", row.videoUrl());
		body.put("video_title", row.videoTitle());
		return supabase.insert("help_articles", body, ROWS).getFirst();
	}

	public void update(UUID id, String title, String category, String bodyMarkdown, String content,
			boolean published, String industry, String screenCode, String videoUrl, String videoTitle) {
		if (smokeMode) {
			HelpArticleRow old = store.get(id);
			if (old != null) {
				store.put(id, new HelpArticleRow(old.id(), old.slug(), title, category, bodyMarkdown, content,
						published, industry, screenCode, videoUrl, videoTitle, old.createdAt(), OffsetDateTime.now()));
			}
			return;
		}
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("title", title);
		body.put("category", category);
		body.put("body_markdown", bodyMarkdown);
		body.put("content", content);
		body.put("is_published", published);
		body.put("industry", industry);
		body.put("screen_code", screenCode);
		body.put("video_url", videoUrl);
		body.put("video_title", videoTitle);
		body.put("updated_at", OffsetDateTime.now().toString());
		supabase.update("help_articles", Map.of("id", "eq." + id), body);
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	/**
	 * Đọc từ PostgREST dạng snake_case nhưng trả về API dạng camelCase để Flutter
	 * model (bodyMarkdown / screenCode / published / videoUrl) parse được.
	 */
	public record HelpArticleRow(UUID id, String slug, String title, String category,
			@JsonAlias("body_markdown") String bodyMarkdown, String content,
			@JsonAlias("is_published") boolean published, String industry,
			@JsonAlias("screen_code") String screenCode,
			@JsonAlias("video_url") String videoUrl,
			@JsonAlias("video_title") String videoTitle,
			@JsonAlias("created_at") OffsetDateTime createdAt,
			@JsonAlias("updated_at") OffsetDateTime updatedAt) {
	}
}
