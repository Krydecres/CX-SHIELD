import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:url_launcher/url_launcher.dart';

import '../core/models/rate_result_model.dart';
import '../core/models/survey_init_model.dart';
import '../core/services/recaptcha_service.dart';
import '../core/services/survey_api_service.dart';
import '../core/services/voice_recognition_service.dart';
import '../core/widgets/reward_offer_card.dart';
import '../core/widgets/voice_audio_player.dart';
import 'm1_01_rating_screen.dart';
import 'm1_05_urgent_call_screen.dart';
import 'm1_06_thank_you_screen.dart';
import 'm2_02_voucher_screen.dart';

/// Định dạng thời lượng ghi âm dạng `mm:ss` (ví dụ `00:00`, `01:05`).
String formatRecordingElapsed(int totalSeconds) {
  final minutes = (totalSeconds ~/ 60).toString().padLeft(2, '0');
  final seconds = (totalSeconds % 60).toString().padLeft(2, '0');
  return '$minutes:$seconds';
}

/// Màn hình M1-04: Phân luồng Khách Chưa Hài lòng (1-3 sao) tới Form Góp ý Nội bộ
/// User story 3: [E1.3] Phân luồng Khách Chưa Hài lòng tới Form Góp ý Nội bộ
/// Kèm E1.4: Lối đi đánh giá công khai (chống review gating)
/// Kèm E20.1: Ghi âm góp ý bằng giọng nói
class M104FeedbackScreen extends StatefulWidget {
  final SurveyInitModel surveyData;
  final RateResultModel rateResult;
  final SurveyApiService? apiService;
  final VoiceRecognitionService? voiceService;

  const M104FeedbackScreen({
    super.key,
    required this.surveyData,
    required this.rateResult,
    this.apiService,
    this.voiceService,
  });

  @override
  State<M104FeedbackScreen> createState() => _M104FeedbackScreenState();
}

class _M104FeedbackScreenState extends State<M104FeedbackScreen> {
  final _formKey = GlobalKey<FormState>();
  final _commentController = TextEditingController();
  final _phoneController = TextEditingController();
  late final SurveyApiService _apiService;
  late final VoiceRecognitionService _voiceService;

  bool _consentToContact = true;
  bool _isRecording = false;
  bool _isTranscribing = false;
  bool _hasVoiceTranscript = false;
  bool _isSubmitting = false;

  // SCRUM-601/604: nút ghi âm tách riêng phía dưới ô góp ý; nút chuyển giọng nói
  // thành chữ nằm trong suffix của ô nhập liệu. Hai luồng chạy độc lập, có thể chạy cùng lúc.
  Timer? _recordingTimer;
  int _recordingSeconds = 0;
  String _voiceTranscript = '';
  bool _hasAudioRecording = false;
  String? _audioPreviewUrl;

  // Regex kiểm tra số điện thoại Việt Nam chuẩn (10 chữ số, đầu 03, 05, 07, 08, 09 hoặc +84)
  static final RegExp _vnPhoneRegex = RegExp(r'^(0|\+84)(3|5|7|8|9)[0-9]{8}$');

  // Danh sách chủ đề góp ý gợi ý (Feedback Topics - E1.3)
  List<Map<String, dynamic>> _topics = const [
    {'id': 'e1eebc99-9c0b-4ef8-bb6d-6bb9bd380001', 'name': 'Món ăn / Đồ uống'},
    {'id': 'e1eebc99-9c0b-4ef8-bb6d-6bb9bd380002', 'name': 'Thái độ phục vụ'},
    {'id': 'e1eebc99-9c0b-4ef8-bb6d-6bb9bd380003', 'name': 'Thời gian chờ đợi'},
    {
      'id': 'e1eebc99-9c0b-4ef8-bb6d-6bb9bd380004',
      'name': 'Không gian & Vệ sinh',
    },
    {'id': 'e1eebc99-9c0b-4ef8-bb6d-6bb9bd380005', 'name': 'Giá cả & Hóa đơn'},
  ];
  final Set<String> _selectedTopics = {};

  void _handleBack() {
    if (Navigator.of(context).canPop()) {
      Navigator.of(context).pop();
    } else {
      Navigator.of(context).pushReplacement(
        MaterialPageRoute(
          builder: (_) => M101RatingScreen(qrCode: widget.surveyData.qrCode),
        ),
      );
    }
  }

  @override
  void initState() {
    super.initState();
    _apiService = widget.apiService ?? SurveyApiService();
    _voiceService = widget.voiceService ?? VoiceRecognitionService();
    _commentController.addListener(() {
      if (_hasVoiceTranscript &&
          _commentController.text.trim().isEmpty &&
          mounted) {
        setState(() => _hasVoiceTranscript = false);
      }
    });
    _loadTopics();
  }

  Future<void> _loadTopics() async {
    try {
      final loaded = await _apiService.getFeedbackTopics();
      if (mounted && loaded.isNotEmpty) {
        setState(() {
          _topics = loaded;
        });
      }
    } catch (_) {
      // Không lấy được chủ đề gợi ý thì vẫn hiện form trống, không chặn khách gửi góp ý.
    }
  }

  @override
  void dispose() {
    _recordingTimer?.cancel();
    unawaited(_voiceService.dispose());
    _commentController.dispose();
    _phoneController.dispose();
    super.dispose();
  }

  void _startRecordingTimer() {
    _recordingTimer?.cancel();
    _recordingTimer = Timer.periodic(const Duration(seconds: 1), (_) {
      if (mounted) {
        setState(() => _recordingSeconds++);
      }
    });
  }

  /// Dừng ghi âm audio (nút ghi âm tách riêng), cập nhật preview để khách nghe lại trước khi gửi.
  Future<VoiceRecording?> _stopRecording() async {
    _recordingTimer?.cancel();
    _recordingTimer = null;
    final recording = await _voiceService.stopAudioRecording();
    if (!mounted) return recording;
    setState(() {
      _isRecording = false;
      // Audit: bản ghi rỗng (bytes trống) không coi là có ghi âm để tránh upload thất bại
      // chặn cả góp ý dạng chữ hợp lệ.
      if (recording != null && recording.bytes.isNotEmpty) {
        _hasAudioRecording = true;
        _audioPreviewUrl = recording.objectUrl;
        _recordingSeconds = recording.durationSeconds;
      }
    });
    return recording;
  }

  /// Xóa bản ghi âm + preview và reset trạng thái transcript giọng nói.
  /// Nội dung đã hiện trong ô góp ý được giữ nguyên như văn bản người dùng nhập.
  void _deleteRecording() {
    _voiceService.clearRecording();
    setState(() {
      _hasAudioRecording = false;
      _audioPreviewUrl = null;
      _recordingSeconds = 0;
      _hasVoiceTranscript = false;
      _voiceTranscript = '';
    });
  }

  void _showVoiceError(String error) {
    if (!mounted) return;
    ScaffoldMessenger.of(context).showSnackBar(
      SnackBar(
        content: Text(error),
        backgroundColor: const Color(0xFFDC2626),
        duration: const Duration(seconds: 4),
      ),
    );
  }

  /// Nút chuyển giọng nói thành chữ nằm trong ô góp ý: bật/tắt STT độc lập với ghi âm.
  Future<void> _toggleTranscription() async {
    if (_isTranscribing) {
      await _voiceService.stopTranscription();
      if (mounted) setState(() => _isTranscribing = false);
      return;
    }

    // Giữ nguyên văn bản người dùng đã nhập; giọng nói chỉ được nối/thay vào sau.
    // Audit: mỗi kết quả mới thay đúng đoạn giọng nói trước đó trong ô hiện tại
    // (thay vì dựng lại từ baseText đóng băng) để không mất phần người dùng sửa tay.
    try {
      final started = await _voiceService.startTranscription(
        onResult: (text) {
          final voiceText = text.trim();
          if (!mounted || voiceText.isEmpty) return;
          setState(() {
            final current = _commentController.text;
            final previous = _voiceTranscript;
            String combined;
            if (previous.isNotEmpty && current.contains(previous)) {
              combined = current.replaceFirst(previous, voiceText);
            } else {
              final separator = current.isEmpty || current.endsWith(' ')
                  ? ''
                  : ' ';
              combined = '$current$separator$voiceText';
            }
            if (combined.length > 1000) {
              combined = combined.substring(0, 1000);
            }
            _voiceTranscript = voiceText;
            _commentController.value = TextEditingValue(
              text: combined,
              selection: TextSelection.collapsed(offset: combined.length),
            );
            _hasVoiceTranscript = true;
          });
        },
        onError: (error) {
          if (!mounted) return;
          setState(() => _isTranscribing = false);
          _showVoiceError(error);
        },
        onEnd: () {
          if (mounted && _isTranscribing) {
            setState(() => _isTranscribing = false);
          }
        },
      );
      if (!mounted) {
        // Audit: rời màn hình khi đang xin quyền — dừng ngay để không ghi âm mồ côi.
        await _voiceService.stopTranscription();
        return;
      }
      setState(() => _isTranscribing = started);
      if (started) {
        ScaffoldMessenger.of(context).showSnackBar(
          const SnackBar(
            content: Text(
              'Đang chuyển giọng nói thành chữ. Hãy nói vào micro.',
            ),
            backgroundColor: Color(0xFF2563EB),
            duration: Duration(seconds: 3),
          ),
        );
      }
    } on PlatformException catch (error) {
      if (!mounted) return;
      setState(() => _isTranscribing = false);
      _showVoiceError(error.message ?? 'Không thể truy cập micro.');
    }
  }

  /// Nút ghi âm tách riêng: bật/tắt ghi file âm thanh (MediaRecorder) độc lập với STT.
  Future<void> _toggleRecording() async {
    if (_isRecording) {
      final stopped = await _stopRecording();
      if (!mounted) return;
      // Audit: chỉ báo thành công khi thật sự có dữ liệu âm thanh.
      final hasAudio = stopped != null && stopped.bytes.isNotEmpty;
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(
          content: Text(
            hasAudio
                ? 'Đã dừng thu âm giọng nói.'
                : 'Bản ghi âm trống, vui lòng thu lại nếu cần.',
          ),
          backgroundColor: hasAudio
              ? const Color(0xFF059669)
              : const Color(0xFFD97706),
          duration: const Duration(seconds: 2),
        ),
      );
      return;
    }

    try {
      final started = await _voiceService.startAudioRecording(
        onError: _showVoiceError,
      );
      if (!started) {
        if (mounted) setState(() => _isRecording = false);
        return;
      }
      if (!mounted) {
        // Audit: rời màn hình khi đang xin quyền — dừng ngay để không ghi âm mồ côi.
        await _voiceService.stopAudioRecording();
        return;
      }
      setState(() {
        _isRecording = true;
        _recordingSeconds = 0;
        _hasAudioRecording = false;
        _audioPreviewUrl = null;
      });
      _startRecordingTimer();
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(
          content: Text(
            'Đang ghi âm. Hãy nói vào micro rồi bấm "Dừng thu âm".',
          ),
          backgroundColor: Color(0xFFDC2626),
          duration: Duration(seconds: 3),
        ),
      );
    } on PlatformException catch (error) {
      if (!mounted) return;
      setState(() => _isRecording = false);
      _showVoiceError(error.message ?? 'Không thể truy cập micro.');
    }
  }

  Future<void> _submitFeedback() async {
    if (_isSubmitting) return;
    if (!_formKey.currentState!.validate()) {
      return;
    }

    setState(() => _isSubmitting = true);
    if (_isTranscribing) {
      await _voiceService.stopTranscription();
      if (!mounted) return;
      setState(() => _isTranscribing = false);
    }
    if (_isRecording) {
      await _stopRecording();
      if (!mounted) return;
    }

    final comment = _commentController.text.trim();
    final phone = _phoneController.text.trim();
    String? complaintTrackingLink;

    final selectedIds = <String>[];
    for (final t in _topics) {
      final name = t['name']?.toString() ?? '';
      final id = t['id']?.toString() ?? '';
      if (_selectedTopics.contains(name) && id.isNotEmpty) {
        selectedIds.add(id);
      }
    }

    String? recaptchaToken;
    try {
      recaptchaToken = await RecaptchaService.execute(
        RecaptchaService.actionSubmitFeedback,
      );
    } catch (e) {
      if (!mounted) return;
      setState(() => _isSubmitting = false);
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(
          content: Text(
            'Không thể xác minh bảo mật reCAPTCHA, vui lòng thử lại.',
          ),
          backgroundColor: Colors.red,
        ),
      );
      return;
    }

    // Gửi dữ liệu lưu vào bảng feedbacks, feedback_topic_links và kích hoạt sự kiện E2.2
    try {
      // SCRUM-601: có bản ghi âm thì upload lên Spring Boot trước để lấy voiceRecordUrl,
      // sau đó mới submit feedback kèm voiceRecordUrl + transcriptText + sttStatus.
      String? voiceRecordUrl;
      final recording = _voiceService.lastRecording;
      if (recording != null &&
          _hasAudioRecording &&
          recording.bytes.isNotEmpty) {
        voiceRecordUrl = await _apiService.uploadVoiceRecording(
          bytes: recording.bytes,
          fileName: recording.fileName,
          mimeType: recording.mimeType,
        );
        if (!mounted) return;
      }

      final transcriptText = _voiceTranscript.trim().isNotEmpty
          ? _voiceTranscript.trim()
          : (_hasVoiceTranscript ? comment : null);
      final sttStatus = (transcriptText != null && transcriptText.isNotEmpty)
          ? 'COMPLETED'
          : (voiceRecordUrl != null ? 'FAILED' : null);

      final feedbackResult = await _apiService.submitFeedback(
        responseId: widget.rateResult.responseId,
        commentText: comment,
        customerPhone: phone.isNotEmpty ? phone : null,
        consentToContact: _consentToContact,
        isUrgentCallback: widget.rateResult.allowUrgentCall,
        transcriptText: transcriptText,
        voiceRecordUrl: voiceRecordUrl,
        sttStatus: sttStatus,
        voiceDurationSeconds: recording?.durationSeconds,
        topicIds: selectedIds.isNotEmpty ? selectedIds : null,
        recaptchaToken: recaptchaToken,
      );
      complaintTrackingLink = feedbackResult.complaintTrackingLink;
    } catch (e) {
      if (!mounted) return;
      setState(() => _isSubmitting = false);
      final raw = e.toString().replaceFirst('Exception: ', '').trim();
      final message = raw.isNotEmpty
          ? raw
          : 'Không thể gửi góp ý lúc này. Vui lòng thử lại.';
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(content: Text(message), backgroundColor: Colors.red),
      );
      return;
    }

    if (!mounted) return;

    // Chuyển sang màn cảm ơn M1-06 (tiêu chí hoàn thành)
    Navigator.of(context).pushReplacement(
      MaterialPageRoute(
        builder: (_) => M106ThankYouScreen(
          surveyData: widget.surveyData,
          rateResult: widget.rateResult,
          complaintTrackingLink: complaintTrackingLink,
        ),
      ),
    );
  }

  /// User Story 4 (E1.4): Lối đi đánh giá công khai cho khách 1–3 sao (Chống review gating)
  /// Không bắt buộc điền form, mở trực tiếp trang Google Maps chính thức của cơ sở
  Future<void> _openPublicGoogleReview() async {
    // 1. Ghi nhận bypass và lấy link Google Maps chính thức của cơ sở
    final reviewUrl = await _apiService.recordPublicBypass(
      responseId: widget.rateResult.responseId,
    );

    if (!mounted) return;

    ScaffoldMessenger.of(context).showSnackBar(
      SnackBar(
        content: Text(
          'Đang mở trang đánh giá chính thức của ${widget.surveyData.businessName}...',
        ),
        backgroundColor: const Color(0xFF1E3A8A),
        duration: const Duration(seconds: 3),
      ),
    );

    // 2. Mở đúng liên kết Google Maps của cơ sở
    final uri = Uri.parse(reviewUrl);
    try {
      await launchUrl(uri, mode: LaunchMode.externalApplication);
    } catch (_) {
      await launchUrl(uri);
    }
  }

  @override
  Widget build(BuildContext context) {
    final stars = widget.rateResult.starRating;

    return PopScope(
      canPop: false,
      onPopInvokedWithResult: (didPop, _) {
        if (!didPop) {
          _handleBack();
        }
      },
      child: Scaffold(
        backgroundColor: const Color(0xFFF9FAFB),
        appBar: AppBar(
          leading: IconButton(
            icon: const Icon(Icons.arrow_back_rounded),
            onPressed: _handleBack,
            tooltip: 'Quay lại khảo sát',
          ),
          title: const Text(
            'M1-04: Góp ý riêng cho cơ sở',
            style: TextStyle(fontSize: 16, fontWeight: FontWeight.w600),
          ),
          centerTitle: true,
          backgroundColor: Colors.white,
          elevation: 0.5,
        ),
        body: SafeArea(
          child: Center(
            child: ConstrainedBox(
              constraints: const BoxConstraints(maxWidth: 480),
              child: SingleChildScrollView(
                padding: const EdgeInsets.symmetric(
                  horizontal: 24,
                  vertical: 20,
                ),
                child: Form(
                  key: _formKey,
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      // 1. Banner thấu hiểu & lời xin lỗi
                      Container(
                        width: double.infinity,
                        padding: const EdgeInsets.all(16),
                        decoration: BoxDecoration(
                          color: const Color(0xFFFEF2F2),
                          borderRadius: BorderRadius.circular(16),
                          border: Border.all(color: const Color(0xFFFEE2E2)),
                        ),
                        child: Row(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            const Text('🙏', style: TextStyle(fontSize: 24)),
                            const SizedBox(width: 12),
                            Expanded(
                              child: Column(
                                crossAxisAlignment: CrossAxisAlignment.start,
                                children: [
                                  Text(
                                    'Chúng tôi thành thật xin lỗi!',
                                    style: TextStyle(
                                      fontSize: 15,
                                      fontWeight: FontWeight.w700,
                                      color: Colors.red.shade900,
                                    ),
                                  ),
                                  const SizedBox(height: 4),
                                  Text(
                                    'Bạn đã đánh giá $stars sao. Ban Quản lý ${widget.surveyData.businessName} sẽ tiếp nhận trực tiếp phản ánh này để giải quyết thỏa đáng.',
                                    style: TextStyle(
                                      fontSize: 13,
                                      color: Colors.red.shade800,
                                      height: 1.3,
                                    ),
                                  ),
                                ],
                              ),
                            ),
                          ],
                        ),
                      ),

                      if (widget.rateResult.rewardAward != null) ...[
                        const SizedBox(height: 16),
                        RewardOfferCard(
                          offer: widget.rateResult.rewardAward!,
                          onViewVoucher: () => Navigator.of(context).push(
                            MaterialPageRoute(
                              builder: (_) => M202VoucherScreen(
                                offer: widget.rateResult.rewardAward!,
                              ),
                            ),
                          ),
                        ),
                      ],

                      // Lối tắt khẩn cấp cho khách 1 sao (Epic 26.1: M1-05)
                      if (widget.rateResult.allowUrgentCall || stars == 1) ...[
                        const SizedBox(height: 14),
                        InkWell(
                          onTap: () {
                            Navigator.of(context).push(
                              MaterialPageRoute(
                                builder: (_) => M105UrgentCallScreen(
                                  surveyData: widget.surveyData,
                                  responseId: widget.rateResult.responseId,
                                ),
                              ),
                            );
                          },
                          borderRadius: BorderRadius.circular(12),
                          child: Container(
                            padding: const EdgeInsets.symmetric(
                              horizontal: 14,
                              vertical: 12,
                            ),
                            decoration: BoxDecoration(
                              color: const Color(0xFFFFFBEB),
                              borderRadius: BorderRadius.circular(12),
                              border: Border.all(
                                color: const Color(0xFFFDE68A),
                              ),
                            ),
                            child: const Row(
                              children: [
                                Icon(
                                  Icons.flash_on_rounded,
                                  color: Color(0xFFD97706),
                                  size: 20,
                                ),
                                SizedBox(width: 10),
                                Expanded(
                                  child: Text(
                                    'Cần giải quyết nóng tại bàn? Bấm vào đây để gọi Quản lý',
                                    style: TextStyle(
                                      fontSize: 12,
                                      fontWeight: FontWeight.bold,
                                      color: Color(0xFF92400E),
                                    ),
                                  ),
                                ),
                                Icon(
                                  Icons.chevron_right_rounded,
                                  color: Color(0xFFD97706),
                                ),
                              ],
                            ),
                          ),
                        ),
                      ],

                      const SizedBox(height: 20),

                      // 2. Chọn chủ đề góp ý nhanh (Feedback Topics)
                      const Text(
                        'Bạn chưa hài lòng về vấn đề gì?',
                        style: TextStyle(
                          fontSize: 14,
                          fontWeight: FontWeight.w700,
                        ),
                      ),
                      const SizedBox(height: 8),
                      Wrap(
                        spacing: 8,
                        runSpacing: 8,
                        children: _topics.map((topicItem) {
                          final topicName = topicItem['name']?.toString() ?? '';
                          final isSelected = _selectedTopics.contains(
                            topicName,
                          );
                          return FilterChip(
                            label: Text(
                              topicName,
                              style: TextStyle(
                                fontSize: 12,
                                fontWeight: isSelected
                                    ? FontWeight.bold
                                    : FontWeight.normal,
                                color: isSelected
                                    ? const Color(0xFF1E3A8A)
                                    : const Color(0xFF4B5563),
                              ),
                            ),
                            selected: isSelected,
                            selectedColor: const Color(0xFFDBEAFE),
                            backgroundColor: Colors.white,
                            shape: RoundedRectangleBorder(
                              borderRadius: BorderRadius.circular(10),
                              side: BorderSide(
                                color: isSelected
                                    ? const Color(0xFF2563EB)
                                    : const Color(0xFFE5E7EB),
                              ),
                            ),
                            onSelected: (selected) {
                              setState(() {
                                if (selected) {
                                  _selectedTopics.add(topicName);
                                } else {
                                  _selectedTopics.remove(topicName);
                                }
                              });
                            },
                          );
                        }).toList(),
                      ),

                      const SizedBox(height: 20),

                      // 3. Form góp ý: Nội dung (Bắt buộc, 3 - 1000 ký tự)
                      Row(
                        mainAxisAlignment: MainAxisAlignment.spaceBetween,
                        children: [
                          const Row(
                            children: [
                              Text(
                                'Chi tiết góp ý',
                                style: TextStyle(
                                  fontSize: 14,
                                  fontWeight: FontWeight.bold,
                                ),
                              ),
                              Text(
                                ' *',
                                style: TextStyle(
                                  fontSize: 14,
                                  fontWeight: FontWeight.bold,
                                  color: Colors.red,
                                ),
                              ),
                            ],
                          ),
                          Text(
                            '${_commentController.text.length}/1000',
                            style: const TextStyle(
                              fontSize: 12,
                              color: Color(0xFF9CA3AF),
                            ),
                          ),
                        ],
                      ),
                      const SizedBox(height: 8),

                      TextFormField(
                        controller: _commentController,
                        maxLines: 4,
                        maxLength: 1000,
                        buildCounter: (
                          context, {
                          required currentLength,
                          required isFocused,
                          maxLength,
                        }) => null,
                        onChanged: (_) => setState(() {}),
                        validator: (value) {
                          if (value == null || value.trim().isEmpty) {
                            return 'Vui lòng nhập nội dung góp ý để cơ sở cải thiện';
                          }
                          if (value.trim().length < 3) {
                            return 'Nội dung góp ý quá ngắn (tối thiểu 3 ký tự)';
                          }
                          return null;
                        },
                        decoration: InputDecoration(
                          hintText: 'Nhập nội dung chia sẻ về món ăn, nhân viên hoặc không gian...',
                          hintStyle: const TextStyle(
                            fontSize: 13,
                            color: Color(0xFF9CA3AF),
                          ),
                          suffixIcon: IconButton(
                            key: const Key('voice-stt-button'),
                            tooltip: _isTranscribing
                                ? 'Dừng chuyển giọng nói thành chữ'
                                : 'Chuyển giọng nói thành chữ',
                            onPressed: _isSubmitting
                                ? null
                                : _toggleTranscription,
                            icon: Icon(
                              _isTranscribing
                                  ? Icons.mic_rounded
                                  : Icons.mic_none_rounded,
                              size: 20,
                              color: _isTranscribing
                                  ? Colors.red
                                  : const Color(0xFF6B7280),
                            ),
                          ),
                          filled: true,
                          fillColor: Colors.white,
                          border: OutlineInputBorder(
                            borderRadius: BorderRadius.circular(12),
                            borderSide: const BorderSide(
                              color: Color(0xFFD1D5DB),
                            ),
                          ),
                          enabledBorder: OutlineInputBorder(
                            borderRadius: BorderRadius.circular(12),
                            borderSide: const BorderSide(
                              color: Color(0xFFE5E7EB),
                            ),
                          ),
                        ),
                      ),
                      const SizedBox(height: 10),

                      if (_isTranscribing) ...[
                        const SizedBox(height: 8),
                        Container(
                          padding: const EdgeInsets.symmetric(
                            horizontal: 12,
                            vertical: 8,
                          ),
                          decoration: BoxDecoration(
                            color: const Color(0xFFFFFBEB),
                            borderRadius: BorderRadius.circular(8),
                            border: Border.all(color: const Color(0xFFFDE68A)),
                          ),
                          child: const Row(
                            children: [
                              SizedBox(
                                width: 14,
                                height: 14,
                                child: CircularProgressIndicator(
                                  strokeWidth: 2,
                                  color: Color(0xFFD97706),
                                ),
                              ),
                              SizedBox(width: 8),
                              Expanded(
                                child: Text(
                                  'Đang chuyển giọng nói thành chữ (tiếng Việt)... Hãy nói vào mic, chữ sẽ tự động hiện lên ô góp ý phía trên!',
                                  style: TextStyle(
                                    fontSize: 12,
                                    color: Color(0xFF92400E),
                                  ),
                                ),
                              ),
                            ],
                          ),
                        ),
                      ],

                      // Nút ghi âm file âm thanh tách riêng (SCRUM-601); nút chuyển giọng nói
                      // thành chữ nằm trong ô góp ý phía trên (suffixIcon).
                      Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          if (_isRecording)
                            Container(
                              key: const Key('voice-recording-bar'),
                              padding: const EdgeInsets.symmetric(
                                horizontal: 12,
                                vertical: 10,
                              ),
                              decoration: BoxDecoration(
                                color: const Color(0xFFFEF2F2),
                                borderRadius: BorderRadius.circular(10),
                                border: Border.all(
                                  color: Colors.red,
                                  width: 1.8,
                                ),
                              ),
                              child: Row(
                                children: [
                                  const Icon(
                                    Icons.fiber_manual_record_rounded,
                                    color: Colors.red,
                                    size: 18,
                                  ),
                                  const SizedBox(width: 6),
                                  Text(
                                    formatRecordingElapsed(_recordingSeconds),
                                    key: const Key('voice-timer'),
                                    style: const TextStyle(
                                      fontSize: 13,
                                      fontWeight: FontWeight.bold,
                                      color: Colors.red,
                                      fontFeatures: [
                                        FontFeature.tabularFigures(),
                                      ],
                                    ),
                                  ),
                                  const SizedBox(width: 6),
                                  const Expanded(
                                    child: Text(
                                      'Đang ghi âm...',
                                      style: TextStyle(
                                        fontSize: 13,
                                        fontWeight: FontWeight.bold,
                                        color: Colors.red,
                                      ),
                                    ),
                                  ),
                                  ElevatedButton.icon(
                                    key: const Key('voice-stop-button'),
                                    style: ElevatedButton.styleFrom(
                                      backgroundColor: Colors.red.shade700,
                                      foregroundColor: Colors.white,
                                      padding: const EdgeInsets.symmetric(
                                        horizontal: 8,
                                        vertical: 6,
                                      ),
                                      textStyle: const TextStyle(fontSize: 12),
                                    ),
                                    onPressed: _toggleRecording,
                                    icon: const Icon(
                                      Icons.stop_rounded,
                                      size: 16,
                                    ),
                                    label: const Text('Dừng thu âm'),
                                  ),
                                ],
                              ),
                            )
                          else if (!_hasAudioRecording)
                            OutlinedButton.icon(
                              key: const Key('voice-record-button'),
                              style: OutlinedButton.styleFrom(
                                foregroundColor: const Color(0xFF374151),
                                backgroundColor: Colors.white,
                                side: const BorderSide(
                                  color: Color(0xFFD1D5DB),
                                ),
                                padding: const EdgeInsets.symmetric(
                                  horizontal: 14,
                                  vertical: 10,
                                ),
                                shape: RoundedRectangleBorder(
                                  borderRadius: BorderRadius.circular(10),
                                ),
                              ),
                              onPressed: _toggleRecording,
                              icon: const Icon(
                                Icons.mic_rounded,
                                size: 20,
                                color: Color(0xFF2563EB),
                              ),
                              label: const Text(
                                'Ghi âm góp ý (lưu file âm thanh)',
                                style: TextStyle(
                                  fontSize: 13,
                                  fontWeight: FontWeight.w600,
                                ),
                              ),
                            ),
                          if (!_isRecording && _hasAudioRecording) ...[
                            const SizedBox(height: 10),
                            const Text(
                              'Bản ghi âm của bạn:',
                              style: TextStyle(
                                fontSize: 13,
                                fontWeight: FontWeight.w600,
                              ),
                            ),
                            const SizedBox(height: 8),
                            VoiceAudioPlayer(
                              key: const Key('voice-preview'),
                              url: _audioPreviewUrl ?? '',
                            ),
                            const SizedBox(height: 8),
                            Row(
                              children: [
                                Expanded(
                                  child: Text(
                                    'Thời lượng: ${formatRecordingElapsed(_recordingSeconds)}',
                                    style: const TextStyle(
                                      fontSize: 12,
                                      color: Color(0xFF6B7280),
                                    ),
                                  ),
                                ),
                                OutlinedButton.icon(
                                  key: const Key('voice-delete-button'),
                                  style: OutlinedButton.styleFrom(
                                    foregroundColor: Colors.red.shade700,
                                    side: BorderSide(
                                      color: Colors.red.shade300,
                                    ),
                                    padding: const EdgeInsets.symmetric(
                                      horizontal: 8,
                                      vertical: 6,
                                    ),
                                    textStyle: const TextStyle(fontSize: 12),
                                  ),
                                  onPressed: _deleteRecording,
                                  icon: const Icon(
                                    Icons.delete_outline_rounded,
                                    size: 16,
                                  ),
                                  label: const Text('Xóa / Ghi lại'),
                                ),
                              ],
                            ),
                          ],
                        ],
                      ),

                      const SizedBox(height: 20),

                      // 4. Form góp ý: SĐT liên hệ (Không bắt buộc, nhưng kiểm tra đúng định dạng VN)
                      const Text(
                        'Số điện thoại liên hệ (không bắt buộc)',
                        style: TextStyle(
                          fontSize: 13,
                          fontWeight: FontWeight.w600,
                        ),
                      ),
                      const SizedBox(height: 6),
                      TextFormField(
                        controller: _phoneController,
                        keyboardType: TextInputType.phone,
                        validator: (value) {
                          if (value == null || value.trim().isEmpty) {
                            return null; // Không bắt buộc
                          }
                          final cleanPhone = value.trim().replaceAll(
                            RegExp(r'[\s.-]'),
                            '',
                          );
                          if (!_vnPhoneRegex.hasMatch(cleanPhone)) {
                            return 'Số điện thoại không đúng định dạng VN (ví dụ: 0901234567)';
                          }
                          return null;
                        },
                        decoration: InputDecoration(
                          hintText: 'Nhập số điện thoại để nhận phản hồi',
                          prefixIcon: const Icon(Icons.phone_rounded, size: 18),
                          filled: true,
                          fillColor: Colors.white,
                          border: OutlineInputBorder(
                            borderRadius: BorderRadius.circular(12),
                            borderSide: const BorderSide(
                              color: Color(0xFFD1D5DB),
                            ),
                          ),
                          enabledBorder: OutlineInputBorder(
                            borderRadius: BorderRadius.circular(12),
                            borderSide: const BorderSide(
                              color: Color(0xFFE5E7EB),
                            ),
                          ),
                        ),
                      ),

                      const SizedBox(height: 14),

                      // 5. Ô đồng ý cho cơ sở liên hệ (Consent checkbox)
                      CheckboxListTile(
                        value: _consentToContact,
                        onChanged: (val) {
                          setState(() => _consentToContact = val ?? false);
                        },
                        contentPadding: EdgeInsets.zero,
                        controlAffinity: ListTileControlAffinity.leading,
                        dense: true,
                        title: const Text(
                          'Tôi đồng ý cho cơ sở liên hệ lại để giải quyết và chăm sóc dịch vụ.',
                          style: TextStyle(
                            fontSize: 13,
                            color: Color(0xFF374151),
                          ),
                        ),
                      ),

                      const SizedBox(height: 24),

                      // 6. Nút gửi góp ý riêng
                      SizedBox(
                        width: double.infinity,
                        height: 50,
                        child: ElevatedButton(
                          style: ElevatedButton.styleFrom(
                            backgroundColor: const Color(0xFF1E3A8A),
                            foregroundColor: Colors.white,
                            elevation: 1,
                            shape: RoundedRectangleBorder(
                              borderRadius: BorderRadius.circular(14),
                            ),
                          ),
                          onPressed: _isSubmitting ? null : _submitFeedback,
                          child: _isSubmitting
                              ? const SizedBox(
                                  width: 22,
                                  height: 22,
                                  child: CircularProgressIndicator(
                                    color: Colors.white,
                                    strokeWidth: 2,
                                  ),
                                )
                              : const Text(
                                  'Gửi Góp Ý Riêng Tới Quản Lý',
                                  style: TextStyle(
                                    fontSize: 15,
                                    fontWeight: FontWeight.bold,
                                  ),
                                ),
                        ),
                      ),

                      const SizedBox(height: 24),

                      // 7. User Story 4 (E1.4): Lối đi đánh giá công khai cho khách 1–3 sao (Chống lọc đánh giá – review gating)
                      // Luôn hiển thị dưới form góp ý, không ẩn, không bắt buộc điền form trước
                      Container(
                        width: double.infinity,
                        padding: const EdgeInsets.symmetric(
                          horizontal: 16,
                          vertical: 14,
                        ),
                        decoration: BoxDecoration(
                          color: const Color(0xFFF3F4F6),
                          borderRadius: BorderRadius.circular(14),
                          border: Border.all(color: const Color(0xFFE5E7EB)),
                        ),
                        child: Column(
                          children: [
                            const Text(
                              'Bạn muốn chia sẻ trải nghiệm công khai?',
                              style: TextStyle(
                                fontSize: 13,
                                fontWeight: FontWeight.w600,
                                color: Color(0xFF374151),
                              ),
                            ),
                            const SizedBox(height: 4),
                            const Text(
                              'Cơ sở luôn tôn trọng quyền tự do đánh giá của bạn theo chính sách minh bạch của Google.',
                              textAlign: TextAlign.center,
                              style: TextStyle(
                                fontSize: 12,
                                color: Color(0xFF6B7280),
                                height: 1.3,
                              ),
                            ),
                            const SizedBox(height: 10),
                            TextButton.icon(
                              onPressed: _openPublicGoogleReview,
                              icon: const Icon(
                                Icons.open_in_new_rounded,
                                size: 16,
                                color: Color(0xFF1E3A8A),
                              ),
                              label: const Text(
                                'Đăng đánh giá công khai lên Google',
                                style: TextStyle(
                                  fontSize: 13,
                                  fontWeight: FontWeight.bold,
                                  color: Color(0xFF1E3A8A),
                                  decoration: TextDecoration.underline,
                                ),
                              ),
                            ),
                            const SizedBox(height: 8),
                            const Row(
                              mainAxisAlignment: MainAxisAlignment.center,
                              children: [
                                Icon(
                                  Icons.shield_outlined,
                                  size: 14,
                                  color: Color(0xFF9CA3AF),
                                ),
                                SizedBox(width: 4),
                                Flexible(
                                  child: Text(
                                    'Bảo vệ bởi reCAPTCHA ẩn • Tuân thủ chính sách Google Review',
                                    textAlign: TextAlign.center,
                                    style: TextStyle(
                                      fontSize: 11,
                                      color: Color(0xFF9CA3AF),
                                    ),
                                  ),
                                ),
                              ],
                            ),
                          ],
                        ),
                      ),
                      const SizedBox(height: 16),
                      Center(
                        child: TextButton.icon(
                          onPressed: _handleBack,
                          icon: const Icon(Icons.arrow_back, size: 16),
                          label: const Text('Chọn lại số sao đánh giá'),
                        ),
                      ),
                    ],
                  ),
                ),
              ),
            ),
          ),
        ),
      ),
    );
  }
}
