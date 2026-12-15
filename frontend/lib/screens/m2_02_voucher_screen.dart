import 'dart:async';
import 'dart:convert';
import 'dart:ui' as ui;

import 'package:flutter/material.dart';
import 'package:flutter/rendering.dart';
import 'package:flutter/services.dart';
import 'package:qr_flutter/qr_flutter.dart';

import '../core/models/reward_offer_model.dart';
import '../core/services/voucher_image_saver.dart';
import '../core/services/voucher_storage.dart';

class M202VoucherScreen extends StatefulWidget {
  const M202VoucherScreen({super.key, this.offer, this.clock});

  /// Null khi vào thẳng bằng URL sau F5 — state tự khôi phục từ query/storage.
  final RewardOffer? offer;
  final DateTime Function()? clock;

  @override
  State<M202VoucherScreen> createState() => _M202VoucherScreenState();
}

class _M202VoucherScreenState extends State<M202VoucherScreen> {
  Timer? _countdownTimer;
  DateTime? _expiresAt;
  Duration? _remaining;
  bool _expiryInvalid = false;
  bool _savingImage = false;
  RewardOffer? _offer;
  final GlobalKey _voucherBoundaryKey = GlobalKey();

  DateTime get _now => widget.clock?.call() ?? DateTime.now();

  RewardOffer? _restoreFromStorage() {
    try {
      final json = readPersistedVoucherJson();
      if (json == null || json.trim().isEmpty) return null;
      final decoded = jsonDecode(json);
      if (decoded is! Map<String, dynamic>) return null;
      final offer = RewardOffer.fromJson(decoded);
      return offer.voucherCode.trim().isEmpty ? null : offer;
    } catch (_) {
      return null;
    }
  }

  String _offerQuery(RewardOffer offer) {
    final params = <String, String>{
      'voucherCode': offer.voucherCode,
      'name': offer.name,
      'type': offer.type,
      'value': '${offer.value}',
      'rewardId': offer.rewardId,
    };
    if (offer.expiresAt != null) params['expiresAt'] = offer.expiresAt!;
    if (offer.conditions != null) params['conditions'] = offer.conditions!;
    return params.entries
        .map((e) =>
            '${Uri.encodeQueryComponent(e.key)}=${Uri.encodeQueryComponent(e.value)}')
        .join('&');
  }

  @override
  void initState() {
    super.initState();
    _offer = widget.offer ?? _restoreFromStorage();
    final offer = _offer;
    if (offer != null) {
      // SCRUM-549: giữ state để F5/reload vẫn mở lại đúng voucher.
      persistVoucherJson(jsonEncode(offer.toJson()));
      syncVoucherUrl(_offerQuery(offer));
    }
    final expiryText = offer?.expiresAt;
    if (expiryText == null) return;

    _expiresAt = DateTime.tryParse(expiryText)?.toLocal();
    if (_expiresAt == null) {
      _expiryInvalid = true;
      return;
    }

    _updateRemaining();
    if (!_remaining!.isNegative && _remaining != Duration.zero) {
      _countdownTimer = Timer.periodic(const Duration(seconds: 1), (_) {
        if (!mounted) return;
        setState(_updateRemaining);
      });
    }
  }

  @override
  void dispose() {
    _countdownTimer?.cancel();
    super.dispose();
  }

  void _updateRemaining() {
    _remaining = _expiresAt!.difference(_now);
    if (_remaining!.isNegative || _remaining == Duration.zero) {
      _countdownTimer?.cancel();
    }
  }

  Future<void> _copyVoucherCode() async {
    final offer = _offer;
    if (offer == null) return;
    await Clipboard.setData(ClipboardData(text: offer.voucherCode));
    if (!mounted) return;
    ScaffoldMessenger.of(context)
        .showSnackBar(const SnackBar(content: Text('Đã sao chép mã voucher.')));
  }

  /// SCRUM-549: chụp phần hiển thị voucher (RepaintBoundary) thành PNG và tải xuống.
  Future<void> _saveVoucherImage() async {
    final offer = _offer;
    if (_savingImage || offer == null || offer.voucherCode.trim().isEmpty) {
      return;
    }
    setState(() => _savingImage = true);
    try {
      final boundary = _voucherBoundaryKey.currentContext?.findRenderObject()
          as RenderRepaintBoundary?;
      if (boundary == null) {
        throw StateError('Không lấy được vùng hiển thị voucher.');
      }
      final image = await boundary.toImage(pixelRatio: 3);
      final byteData = await image.toByteData(format: ui.ImageByteFormat.png);
      if (byteData == null) {
        throw StateError('Không tạo được ảnh PNG voucher.');
      }
      final safeCode =
          offer.voucherCode.trim().replaceAll(RegExp(r'[^A-Za-z0-9_-]'), '_');
      final saved = await saveVoucherImagePng(
        byteData.buffer.asUint8List(),
        'voucher-$safeCode.png',
      );
      if (!mounted) return;
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(
          content: Text(
            saved
                ? 'Đã lưu ảnh voucher.'
                : 'Không lưu được ảnh voucher trên thiết bị này. Hãy chụp ảnh màn hình để giữ mã.',
          ),
        ),
      );
    } catch (_) {
      if (!mounted) return;
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(
          content: Text(
              'Không lưu được ảnh voucher. Hãy chụp ảnh màn hình để giữ mã.'),
        ),
      );
    } finally {
      if (mounted) setState(() => _savingImage = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final expired =
        _remaining != null &&
        (_remaining!.isNegative || _remaining == Duration.zero);
    final offer = _offer;

    if (offer == null) {
      return Scaffold(
        backgroundColor: const Color(0xFFF9FAFB),
        appBar: AppBar(
          title: const Text('M2-02: Voucher của bạn'),
          centerTitle: true,
          backgroundColor: Colors.white,
        ),
        body: const SafeArea(
          child: Center(
            child: Padding(
              padding: EdgeInsets.all(24),
              child: Text(
                'Không tìm thấy thông tin voucher. Vui lòng quay lại từ màn nhận ưu đãi.',
                key: Key('voucher-not-found-message'),
                textAlign: TextAlign.center,
              ),
            ),
          ),
        ),
      );
    }

    final codeUnavailable =
        offer.voucherCode.trim().isEmpty || expired || _expiryInvalid;

    return Scaffold(
      backgroundColor: const Color(0xFFF9FAFB),
      appBar: AppBar(
        title: const Text('M2-02: Voucher của bạn'),
        centerTitle: true,
        backgroundColor: Colors.white,
      ),
      body: SafeArea(
        child: Center(
          child: ConstrainedBox(
            constraints: const BoxConstraints(maxWidth: 480),
            child: SingleChildScrollView(
              padding: const EdgeInsets.all(24),
              child: Card(
                child: Padding(
                  padding: const EdgeInsets.all(24),
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.stretch,
                    children: [
                      RepaintBoundary(
                        key: _voucherBoundaryKey,
                        child: Container(
                          color: Colors.white,
                          padding: const EdgeInsets.all(16),
                          child: Column(
                            mainAxisSize: MainAxisSize.min,
                            crossAxisAlignment: CrossAxisAlignment.stretch,
                            children: [
                              const Icon(
                                Icons.card_giftcard_rounded,
                                size: 44,
                                color: Color(0xFFB45309),
                              ),
                              const SizedBox(height: 12),
                              Text(
                                'Quà tri ân của bạn',
                                style: theme.textTheme.headlineSmall,
                                textAlign: TextAlign.center,
                              ),
                              const SizedBox(height: 8),
                              Text(
                                offer.description,
                                textAlign: TextAlign.center,
                              ),
                              const SizedBox(height: 20),
                              Center(
                                child: Container(
                                  padding: const EdgeInsets.all(12),
                                  color: Colors.white,
                                  child: codeUnavailable
                                      ? const SizedBox(
                                          width: 220,
                                          height: 220,
                                          child: Center(
                                            child: Text(
                                              'Mã voucher không khả dụng',
                                              textAlign: TextAlign.center,
                                              style: TextStyle(
                                                color: Color(0xFFB91C1C),
                                                fontWeight: FontWeight.w600,
                                              ),
                                            ),
                                          ),
                                        )
                                      : QrImageView(
                                          data: offer.voucherCode,
                                          version: QrVersions.auto,
                                          size: 220,
                                          semanticsLabel:
                                              'Mã QR voucher ${offer.voucherCode}',
                                        ),
                                ),
                              ),
                              const SizedBox(height: 16),
                              SelectableText(
                                offer.voucherCode,
                                textAlign: TextAlign.center,
                                style: theme.textTheme.headlineMedium?.copyWith(
                                  fontWeight: FontWeight.bold,
                                  letterSpacing: 1.5,
                                ),
                              ),
                              const SizedBox(height: 16),
                              Container(
                                padding: const EdgeInsets.all(14),
                                decoration: BoxDecoration(
                                  color: (expired || _expiryInvalid)
                                      ? const Color(0xFFFEF2F2)
                                      : const Color(0xFFFFFBEB),
                                  borderRadius: BorderRadius.circular(12),
                                ),
                                child: Text(
                                  _expiryMessage(expired),
                                  textAlign: TextAlign.center,
                                  style: TextStyle(
                                    fontWeight: FontWeight.w700,
                                    color: (expired || _expiryInvalid)
                                        ? const Color(0xFFB91C1C)
                                        : const Color(0xFF92400E),
                                  ),
                                ),
                              ),
                              if (offer.conditions != null &&
                                  offer.conditions!.trim().isNotEmpty) ...[
                                const SizedBox(height: 16),
                                Text('Điều kiện áp dụng: ${offer.conditions}'),
                              ],
                              const SizedBox(height: 16),
                              const Text(
                                'Voucher được cấp khi hoàn tất khảo sát; không cần đăng đánh giá Google.',
                                textAlign: TextAlign.center,
                                style: TextStyle(
                                  fontSize: 12,
                                  color: Color(0xFF6B7280),
                                ),
                              ),
                            ],
                          ),
                        ),
                      ),
                      const SizedBox(height: 16),
                      OutlinedButton.icon(
                        onPressed: codeUnavailable ? null : _copyVoucherCode,
                        icon: const Icon(Icons.copy_rounded),
                        label: const Text('Sao chép mã voucher'),
                      ),
                      const SizedBox(height: 12),
                      FilledButton.icon(
                        key: const Key('voucher-save-image-button'),
                        onPressed: (codeUnavailable || _savingImage)
                            ? null
                            : _saveVoucherImage,
                        icon: const Icon(Icons.download_rounded),
                        label: Text(
                            _savingImage ? 'Đang lưu ảnh…' : 'Lưu ảnh voucher'),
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

  String _expiryMessage(bool expired) {
    if (_expiryInvalid) return 'Không đọc được hạn sử dụng của voucher.';
    if (_expiresAt == null) return 'Voucher không có hạn sử dụng.';
    if (expired) return 'Voucher đã hết hạn.';
    return 'Thời gian còn lại: ${_formatRemaining(_remaining!)}'
        '\nHạn dùng đến ${_formatDate(_expiresAt!)}';
  }

  static String _formatRemaining(Duration remaining) {
    final seconds = remaining.inSeconds;
    final days = seconds ~/ Duration.secondsPerDay;
    final hours =
        (seconds % Duration.secondsPerDay) ~/ Duration.secondsPerHour;
    final minutes =
        (seconds % Duration.secondsPerHour) ~/ Duration.secondsPerMinute;
    final secondsPart = seconds % Duration.secondsPerMinute;
    final clock =
        '${hours.toString().padLeft(2, '0')}:${minutes.toString().padLeft(2, '0')}:${secondsPart.toString().padLeft(2, '0')}';
    return days > 0 ? '$days ngày $clock' : clock;
  }

  static String _formatDate(DateTime date) =>
      '${date.day.toString().padLeft(2, '0')}/${date.month.toString().padLeft(2, '0')}/${date.year}';
}
