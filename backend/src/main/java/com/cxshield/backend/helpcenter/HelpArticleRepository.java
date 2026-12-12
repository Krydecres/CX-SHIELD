package com.cxshield.backend.helpcenter;

import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Repository;

import com.cxshield.backend.config.SmokeTestMode;
import com.cxshield.backend.db.Db;
import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** Kho bài viết Help Center (SCRUM-469 / E33.1). */
@Repository
public class HelpArticleRepository {

	private final Db db;
	private final boolean smokeMode;
	private final Map<UUID, HelpArticleRow> store = new ConcurrentHashMap<>();

	public HelpArticleRepository() {
		this(null, true);
	}

	@Autowired
	public HelpArticleRepository(Db db, @Autowired(required = false) SmokeTestMode smokeTestMode) {
		this(db, smokeTestMode != null && smokeTestMode.isEnabled());
	}

	HelpArticleRepository(Db db, boolean smokeMode) {
		this.db = db;
		this.smokeMode = smokeMode || db == null || !db.isEnabled();
	}

	public List<HelpArticleRow> findAll() {
		if (smokeMode) {
			return List.copyOf(store.values());
		}
		return db.list(db.service(), HelpArticleRow.class, "select * from help_articles");
	}

	public Optional<HelpArticleRow> findBySlug(String slug) {
		if (smokeMode) {
			return store.values().stream().filter(a -> slug.equals(a.slug())).findFirst();
		}
		return db.one(db.service(), HelpArticleRow.class, "select * from help_articles where slug = ?", slug);
	}

	public Optional<HelpArticleRow> findById(UUID id) {
		if (smokeMode) {
			return Optional.ofNullable(store.get(id));
		}
		return db.one(db.service(), HelpArticleRow.class, "select * from help_articles where id = ?", id);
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
		return db.insertReturning(db.service(), HelpArticleRow.class, "help_articles", body).orElseThrow();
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
		db.updateColumns(db.service(), "help_articles", body, "id = ?", id);
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	/**
	 * Đọc từ CSDL dạng snake_case nhưng trả về API dạng camelCase để Flutter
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
