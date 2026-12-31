package com.cxshield.backend.complaint;

import static com.cxshield.backend.complaint.ComplaintDtos.ComplaintResponse;
import static com.cxshield.backend.complaint.ComplaintDtos.TicketLogResponse;
import static com.cxshield.backend.complaint.ComplaintDtos.UpdateComplaintTicketRequest;

import java.util.List;
import java.util.UUID;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;


@RestController
@RequestMapping("/api/v1/branches/{branchId}/complaints")
public class ComplaintController {

	private final ComplaintService complaintService;

	public ComplaintController(ComplaintService complaintService) {
		this.complaintService = complaintService;
	}

	@GetMapping
	public List<ComplaintResponse> list(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID branchId) {
		return complaintService.list(jwt.getTokenValue(), branchId);
	}

	@GetMapping("/{feedbackId}")
	public ComplaintResponse get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID branchId,
			@PathVariable UUID feedbackId) {
		return complaintService.get(jwt.getTokenValue(), branchId, feedbackId);
	}

	@PutMapping("/{feedbackId}/ticket")
	public ComplaintResponse updateTicket(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID branchId,
			@PathVariable UUID feedbackId, @RequestBody UpdateComplaintTicketRequest request) {
		return complaintService.updateTicket(jwt.getTokenValue(), UUID.fromString(jwt.getSubject()), branchId, feedbackId, request);
	}

	/** SCRUM-165 (E18.2): nhật ký tiến độ xử lý theo thứ tự thời gian. */
	@GetMapping("/{feedbackId}/logs")
	public List<TicketLogResponse> logs(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID branchId,
			@PathVariable UUID feedbackId) {
		return complaintService.logs(jwt.getTokenValue(), branchId, feedbackId);
	}

	/** SCRUM-165 (E18.2): leo thang xử lý (tăng ưu tiên + ghi nhật ký + thông báo người phụ trách). */
	@PostMapping("/{feedbackId}/escalate")
	public ComplaintResponse escalate(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID branchId,
			@PathVariable UUID feedbackId) {
		return complaintService.escalate(jwt.getTokenValue(), UUID.fromString(jwt.getSubject()), branchId, feedbackId);
	}

	/** SCRUM-301 (E20.3): đính kèm / thay thế tệp âm thanh bằng chứng vào hồ sơ khiếu nại CRM. */
	@PostMapping(path = "/{feedbackId}/voice", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	public ComplaintResponse attachVoice(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID branchId,
			@PathVariable UUID feedbackId,
			@RequestParam("file") MultipartFile file,
			@RequestParam(name = "durationSeconds", required = false) Integer durationSeconds,
			@RequestParam(name = "transcriptText", required = false) String transcriptText) {
		return complaintService.attachVoice(jwt.getTokenValue(), UUID.fromString(jwt.getSubject()), branchId,
				feedbackId, file, durationSeconds, transcriptText);
	}

	/** SCRUM-301 (E20.3): gỡ tệp âm thanh đính kèm khỏi hồ sơ khiếu nại CRM. */
	@DeleteMapping("/{feedbackId}/voice")
	public ComplaintResponse removeVoice(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID branchId,
			@PathVariable UUID feedbackId) {
		return complaintService.removeVoice(jwt.getTokenValue(), UUID.fromString(jwt.getSubject()), branchId,
				feedbackId);
	}

	/** SCRUM-301 (E20.3): tải xuống tệp âm thanh bằng chứng của hồ sơ khiếu nại (có kiểm tra quyền chi nhánh). */
	@GetMapping("/{feedbackId}/voice/download")
	public ResponseEntity<byte[]> downloadVoice(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID branchId,
			@PathVariable UUID feedbackId) {
		ComplaintService.VoiceDownload download = complaintService.downloadVoice(jwt.getTokenValue(), branchId,
				feedbackId);
		return ResponseEntity.ok()
			.contentType(MediaType.parseMediaType(download.contentType()))
			.header(HttpHeaders.CONTENT_DISPOSITION,
					ContentDisposition.attachment().filename(download.fileName()).build().toString())
			.header("X-Content-Type-Options", "nosniff")
			.body(download.bytes());
	}
}
