import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:qr_flutter/qr_flutter.dart';

import '../core/models/reward_offer_model.dart';

class M202VoucherScreen extends StatefulWidget {
  const M202VoucherScreen({super.key, required this.offer, this.clock});

  final RewardOffer offer;
  final DateTime Function()? clock;

  @override
  State<M202VoucherScreen> createState() => _M202VoucherScreenState();
}

class _M202VoucherScreenState extends State<M202VoucherScreen> {
  Timer? _countdownTimer;
  DateTime? _expiresAt;
  Duration? _remaining;
  bool _expiryInvalid = false;

  DateTime get _now => widget.clock?.call() ?? DateTime.now();

  @override
  void initState() {
    super.initState();
    final expiryText = widget.offer.expiresAt;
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
    await Clipboard.setData(ClipboardData(text: widget.offer.voucherCode));
    if (!mounted) return;
    ScaffoldMessenger.of(context)
        .showSnackBar(const SnackBar(content: Text('Đã sao chép mã voucher.')));
  }

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final expired =
        _remaining != null &&
        (_remaining!.isNegative || _remaining == Duration.zero);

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
                        widget.offer.description,
                        textAlign: TextAlign.center,
                      ),
                      const SizedBox(height: 20),
                      Center(
                        child: Container(
                          padding: const EdgeInsets.all(12),
                          color: Colors.white,
                          child: (widget.offer.voucherCode.trim().isEmpty || expired || _expiryInvalid)
                              ? const SizedBox(
                                  width: 220,
                                  height: 220,
                                  child: Center(
                                    child: Text(
                                      'Mã voucher không khả dụng',
                                      textAlign: TextAlign.center,
                                      style: TextStyle(color: Color(0xFFB91C1C), fontWeight: FontWeight.w600),
                                    ),
                                  ),
                                )
                              : QrImageView(
                                  data: widget.offer.voucherCode,
                                  version: QrVersions.auto,
                                  size: 220,
                                  semanticsLabel:
                                      'Mã QR voucher ${widget.offer.voucherCode}',
                                ),
                        ),
                      ),
                      const SizedBox(height: 16),
                      SelectableText(
                        widget.offer.voucherCode,
                        textAlign: TextAlign.center,
                        style: theme.textTheme.headlineMedium?.copyWith(
                          fontWeight: FontWeight.bold,
                          letterSpacing: 1.5,
                        ),
                      ),
                      const SizedBox(height: 12),
                      OutlinedButton.icon(
                        onPressed: (widget.offer.voucherCode.trim().isEmpty || expired || _expiryInvalid)
                            ? null
                            : _copyVoucherCode,
                        icon: const Icon(Icons.copy_rounded),
                        label: const Text('Sao chép mã voucher'),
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
                      if (widget.offer.conditions != null &&
                          widget.offer.conditions!.trim().isNotEmpty) ...[
                        const SizedBox(height: 16),
                        Text('Điều kiện áp dụng: ${widget.offer.conditions}'),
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
    final hours = (seconds % Duration.secondsPerDay) ~/ Duration.secondsPerHour;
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
