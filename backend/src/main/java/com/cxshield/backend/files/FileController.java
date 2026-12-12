package com.cxshield.backend.files;

import java.io.IOException;
import java.time.Duration;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import com.cxshield.backend.common.ApiException;

/**
 * Tải ảnh (logo, đính kèm ticket) lên và xem lại. File lưu trong Postgres qua JDBC, thay cho Supabase Storage.
 */
@RestController
@RequestMapping("/api/v1")
public class FileController {

	static final long MAX_BYTES = 5L * 1024 * 1024;

	private static final Set<String> ALLOWED_TYPES = Set.of("image/png", "image/jpeg", "image/webp", "image/gif");

	private static final Set<String> PURPOSES = Set.of("LOGO", "TICKET_ATTACHMENT");

	private final StoredFileRepository files;

	public FileController(StoredFileRepository files) {
		this.files = files;
	}

	@PostMapping(path = "/files", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	public Map<String, Object> upload(@AuthenticationPrincipal Jwt jwt, @RequestParam("file") MultipartFile file,
			@RequestParam(name = "purpose", defaultValue = "LOGO") String purpose) throws IOException {
		String normalizedPurpose = purpose.trim().toUpperCase(java.util.Locale.ROOT);
		if (!PURPOSES.contains(normalizedPurpose)) {
			throw ApiException.badRequest("INVALID_PURPOSE", "Loại file không hợp lệ.");
		}
		if (file.isEmpty() || file.getSize() > MAX_BYTES) {
			throw ApiException.badRequest("INVALID_FILE_SIZE", "Ảnh phải có dung lượng từ 1 byte đến 5 MB.");
		}
		String contentType = file.getContentType() == null ? "" : file.getContentType().toLowerCase(java.util.Locale.ROOT);
		if (!ALLOWED_TYPES.contains(contentType)) {
			throw ApiException.badRequest("INVALID_FILE_TYPE", "Chỉ nhận ảnh PNG, JPG, WEBP hoặc GIF.");
		}
		UUID id = files.insert(UUID.fromString(jwt.getSubject()), normalizedPurpose, file.getOriginalFilename(),
				contentType, file.getBytes());
		String url = ServletUriComponentsBuilder.fromCurrentContextPath()
			.path("/api/v1/public/files/{id}")
			.buildAndExpand(id)
			.toUriString();
		return Map.of("id", id, "url", url);
	}

	@GetMapping("/public/files/{id}")
	public ResponseEntity<byte[]> download(@PathVariable UUID id) {
		StoredFileRepository.StoredFile file = files.find(id)
			.orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "FILE_NOT_FOUND", "Không tìm thấy file."));
		return ResponseEntity.ok()
			.contentType(MediaType.parseMediaType(file.contentType()))
			.cacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable())
			.header("X-Content-Type-Options", "nosniff")
			.body(file.data());
	}


}
