package com.cxshield.backend.files;

import java.util.Base64;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.stereotype.Repository;

import com.cxshield.backend.db.Db;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Bảng {@code stored_files}: file người dùng tải lên lưu dạng {@code bytea}, đọc/ghi bằng JDBC
 * (vai trò service_role, bảng không mở cho anon/authenticated).
 */
@Repository
public class StoredFileRepository {

	private static final Pattern FILE_URL = Pattern.compile("/api/v1/public/files/([0-9a-fA-F-]{36})$");

	private final Db db;

	public StoredFileRepository(Db db) {
		this.db = db;
	}

	public UUID insert(UUID ownerId, String purpose, String fileName, String contentType, byte[] data) {
		return db.one(db.service(), IdRow.class, """
				insert into stored_files (owner_id, purpose, file_name, content_type, size_bytes, data)
				values (?, ?, ?, ?, ?, decode(?, 'base64'))
				returning id
				""", ownerId, purpose, fileName, contentType, data.length, Base64.getEncoder().encodeToString(data))
			.map(IdRow::id)
			.orElseThrow();
	}

	public Optional<StoredFile> find(UUID id) {
		return db.one(db.service(), StoredFileRow.class, """
				select id, owner_id, purpose, content_type, encode(data, 'base64') as data_base64
				from stored_files where id = ?
				""", id)
			.map(row -> new StoredFile(row.id(), row.ownerId(), row.purpose(), row.contentType(),
					Base64.getMimeDecoder().decode(row.dataBase64())));
	}

	public boolean isOwnedBy(UUID id, UUID ownerId) {
		return db.one(db.service(), Map.class, "select id from stored_files where id = ? and owner_id = ?", id, ownerId)
			.isPresent();
	}

	/** URL có trỏ tới file do chính người dùng này tải lên qua {@code POST /api/v1/files} không. */
	public boolean isOwnFileUrl(String url, UUID ownerId) {
		if (url == null || ownerId == null) {
			return false;
		}
		Matcher matcher = FILE_URL.matcher(url);
		return matcher.find() && isOwnedBy(UUID.fromString(matcher.group(1)), ownerId);
	}

	/** URL có trỏ tới một file đã tải lên qua API của backend không (không kiểm tra chủ sở hữu). */
	public boolean isStoredFileUrl(String url) {
		if (url == null) {
			return false;
		}
		Matcher matcher = FILE_URL.matcher(url);
		return matcher.find() && find(UUID.fromString(matcher.group(1))).isPresent();
	}

	public record StoredFile(UUID id, UUID ownerId, String purpose, String contentType, byte[] data) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	record IdRow(UUID id) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	record StoredFileRow(UUID id, @JsonProperty("owner_id") UUID ownerId, String purpose,
			@JsonProperty("content_type") String contentType, @JsonProperty("data_base64") String dataBase64) {
	}

}
