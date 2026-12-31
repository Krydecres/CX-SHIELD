import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:qr_flutter/qr_flutter.dart';

import '../core/services/referral_landing_api.dart';

/// M2-04 (SCRUM-294 / E25.2): Trang Landing Page nhận quà dành cho người được giới thiệu.
class M204ReferralLandingScreen extends StatefulWidget {
  const M204ReferralLandingScreen({
    super.key,
    required this.referralCode,
    this.api,
  });

  final String referralCode;
  final ReferralLandingApi? api;

  @override
  State<M204ReferralLandingScreen> createState() => _M204ReferralLandingScreenState();
}

class _M204ReferralLandingScreenState extends State<M204ReferralLandingScreen> {
  static final _vnPhoneRegex = RegExp(r'^(0|\+84)(3|5|7|8|9)[0-9]{8}$');

  late final ReferralLandingApi _api = widget.api ?? ReferralLandingApi();
  final _formKey = GlobalKey<FormState>();
  final _phoneController = TextEditingController();
  final _nameController = TextEditingController();

  bool _loading = true;
  bool _claiming = false;
  String? _error;
  String? _claimError;
  ReferralLandingInfo? _landing;
  ClaimedReferralVoucher? _claimed;

  @override
  void initState() {
    super.initState();
    _load();
  }

  @override
  void dispose() {
    _phoneController.dispose();
    _nameController.dispose();
    super.dispose();
  }

  Future<void> _load() async {
    if (widget.referralCode.trim().isEmpty) {
      setState(() {
        _loading = false;
        _error = 'Thiếu mã giới thiệu trong đường dẫn.';
      });
      return;
    }
    setState(() {
      _loading = true;
      _error = null;
    });
    try {
      final info = await _api.fetchLanding(widget.referralCode);
      if (!mounted) return;
      setState(() {
        _landing = info;
        _loading = false;
      });
    } catch (e) {
      if (!mounted) return;
      setState(() {
        _error = e.toString().replaceFirst('Exception: ', '');
        _loading = false;
      });
    }
  }

  Future<void> _claim() async {
    if (_claiming || !_formKey.currentState!.validate()) return;
    setState(() {
      _claiming = true;
      _claimError = null;
    });
    try {
      final voucher = await _api.claimVoucher(
        code: widget.referralCode,
        refereePhone: _phoneController.text.trim(),
        refereeName: _nameController.text.trim(),
      );
      if (!mounted) return;
      setState(() {
        _claimed = voucher;
        _claiming = false;
      });
    } catch (e) {
      if (!mounted) return;
      setState(() {
        _claimError = e.toString().replaceFirst('Exception: ', '');
        _claiming = false;
      });
    }
  }

  Future<void> _copyVoucherCode(String code) async {
    await Clipboard.setData(ClipboardData(text: code));
    if (!mounted) return;
    ScaffoldMessenger.of(context).showSnackBar(
      const SnackBar(content: Text('Đã sao chép mã voucher!')),
    );
  }

  @override
  Widget build(BuildContext context) {
    final brandColor = _parseColor(_landing?.primaryColor ?? '#1E3A8A');
    return Scaffold(
      backgroundColor: const Color(0xFFF8FAFC),
      appBar: AppBar(
        backgroundColor: Colors.white,
        foregroundColor: const Color(0xFF0F172A),
        elevation: 0,
        title: const Text(
          'Quà tặng từ bạn bè · M2-04',
          style: TextStyle(fontSize: 16, fontWeight: FontWeight.w700),
        ),
      ),
      body: SafeArea(
        child: Center(
          child: SingleChildScrollView(
            padding: const EdgeInsets.all(20),
            child: ConstrainedBox(
              constraints: const BoxConstraints(maxWidth: 460),
              child: _buildCard(context, brandColor),
            ),
          ),
        ),
      ),
    );
  }

  Widget _buildCard(BuildContext context, Color brandColor) {
    if (_loading) {
      return const Padding(
        padding: EdgeInsets.all(40),
        child: Center(child: CircularProgressIndicator()),
      );
    }
    if (_error != null) {
      return Card(
        child: Padding(
          padding: const EdgeInsets.all(24),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              const Icon(Icons.error_outline, color: Color(0xFFDC2626), size: 42),
              const SizedBox(height: 12),
              Text(
                _error!,
                key: const Key('referral-error-text'),
                textAlign: TextAlign.center,
                style: const TextStyle(fontSize: 15, fontWeight: FontWeight.w600),
              ),
              const SizedBox(height: 16),
              OutlinedButton.icon(
                onPressed: _load,
                icon: const Icon(Icons.refresh),
                label: const Text('Thử lại'),
              ),
            ],
          ),
        ),
      );
    }

    final landing = _landing!;
    final claimed = _claimed;

    return Card(
      elevation: 2,
      shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(20)),
      child: Padding(
        padding: const EdgeInsets.all(24),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Container(
              padding: const EdgeInsets.all(16),
              decoration: BoxDecoration(
                color: brandColor.withValues(alpha: 0.08),
                borderRadius: BorderRadius.circular(14),
                border: Border.all(color: brandColor.withValues(alpha: 0.2)),
              ),
              child: Column(
                children: [
                  Icon(Icons.card_giftcard_rounded, size: 40, color: brandColor),
                  const SizedBox(height: 8),
                  Text(
                    landing.businessName,
                    textAlign: TextAlign.center,
                    style: TextStyle(fontSize: 20, fontWeight: FontWeight.w800, color: brandColor),
                  ),
                  if (landing.branchName?.isNotEmpty == true)
                    Text(
                      landing.branchName!,
                      style: const TextStyle(color: Color(0xFF475569), fontSize: 13),
                    ),
                  const SizedBox(height: 8),
                  Text(
                    '${landing.referrerDisplayName} tặng bạn ưu đãi trải nghiệm đầu tiên!',
                    textAlign: TextAlign.center,
                    style: const TextStyle(fontSize: 14, fontWeight: FontWeight.w600),
                  ),
                ],
              ),
            ),
            const SizedBox(height: 16),
            Container(
              padding: const EdgeInsets.all(14),
              decoration: BoxDecoration(
                color: const Color(0xFFECFDF5),
                borderRadius: BorderRadius.circular(12),
                border: Border.all(color: const Color(0xFFA7F3D0)),
              ),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    landing.rewardName,
                    style: const TextStyle(
                      fontSize: 16,
                      fontWeight: FontWeight.w700,
                      color: Color(0xFF065F46),
                    ),
                  ),
                  if (landing.rewardDescription?.isNotEmpty == true) ...[
                    const SizedBox(height: 4),
                    Text(
                      landing.rewardDescription!,
                      style: const TextStyle(fontSize: 13, color: Color(0xFF047857)),
                    ),
                  ],
                ],
              ),
            ),
            const SizedBox(height: 20),
            if (claimed != null)
              _buildClaimedVoucher(claimed, brandColor)
            else
              _buildClaimForm(brandColor),
          ],
        ),
      ),
    );
  }

  Widget _buildClaimForm(Color brandColor) {
    return Form(
      key: _formKey,
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          TextFormField(
            key: const Key('referral-phone-input'),
            controller: _phoneController,
            keyboardType: TextInputType.phone,
            decoration: const InputDecoration(
              labelText: 'Số điện thoại nhận voucher *',
              hintText: '0901234567',
              prefixIcon: Icon(Icons.phone_outlined),
              border: OutlineInputBorder(),
            ),
            validator: (value) {
              final cleaned = (value ?? '').trim().replaceAll(RegExp(r'[\s.-]'), '');
              if (cleaned.isEmpty) return 'Vui lòng nhập số điện thoại.';
              if (!_vnPhoneRegex.hasMatch(cleaned)) {
                return 'Số điện thoại không đúng định dạng Việt Nam.';
              }
              return null;
            },
          ),
          const SizedBox(height: 12),
          TextFormField(
            key: const Key('referral-name-input'),
            controller: _nameController,
            decoration: const InputDecoration(
              labelText: 'Họ tên của bạn (không bắt buộc)',
              prefixIcon: Icon(Icons.person_outline),
              border: OutlineInputBorder(),
            ),
          ),
          if (_claimError != null) ...[
            const SizedBox(height: 12),
            Text(
              _claimError!,
              key: const Key('referral-claim-error'),
              style: const TextStyle(color: Color(0xFFDC2626), fontWeight: FontWeight.w600),
            ),
          ],
          const SizedBox(height: 16),
          SizedBox(
            height: 48,
            child: FilledButton.icon(
              key: const Key('referral-claim-button'),
              style: FilledButton.styleFrom(backgroundColor: brandColor),
              onPressed: _claiming ? null : _claim,
              icon: _claiming
                  ? const SizedBox.square(
                      dimension: 18,
                      child: CircularProgressIndicator(strokeWidth: 2, color: Colors.white),
                    )
                  : const Icon(Icons.redeem_rounded),
              label: const Text('Nhận voucher khách mới'),
            ),
          ),
        ],
      ),
    );
  }

  Widget _buildClaimedVoucher(ClaimedReferralVoucher claimed, Color brandColor) {
    return Container(
      key: const Key('referral-voucher-card'),
      padding: const EdgeInsets.all(16),
      decoration: BoxDecoration(
        color: const Color(0xFFF8FAFC),
        borderRadius: BorderRadius.circular(16),
        border: Border.all(color: const Color(0xFFCBD5E1)),
      ),
      child: Column(
        children: [
          Text(
            claimed.message,
            textAlign: TextAlign.center,
            style: const TextStyle(fontWeight: FontWeight.w600, color: Color(0xFF047857)),
          ),
          const SizedBox(height: 14),
          QrImageView(
            data: claimed.voucherCode,
            size: 160,
            backgroundColor: Colors.white,
          ),
          const SizedBox(height: 12),
          SelectableText(
            claimed.voucherCode,
            key: const Key('referral-voucher-code'),
            style: TextStyle(
              fontSize: 22,
              fontWeight: FontWeight.w800,
              letterSpacing: 1.5,
              color: brandColor,
            ),
          ),
          if (claimed.expiresAt != null) ...[
            const SizedBox(height: 4),
            Text(
              'Hạn sử dụng: ${_formatDate(claimed.expiresAt!)}',
              style: const TextStyle(fontSize: 12, color: Color(0xFF64748B)),
            ),
          ],
          const SizedBox(height: 12),
          OutlinedButton.icon(
            key: const Key('referral-copy-voucher-button'),
            onPressed: () => _copyVoucherCode(claimed.voucherCode),
            icon: const Icon(Icons.copy_rounded, size: 18),
            label: const Text('Sao chép mã voucher'),
          ),
        ],
      ),
    );
  }

  static Color _parseColor(String hex) {
    final cleaned = hex.replaceFirst('#', '').trim();
    if (cleaned.length == 6) {
      final parsed = int.tryParse('FF$cleaned', radix: 16);
      if (parsed != null) return Color(parsed);
    }
    return const Color(0xFF1E3A8A);
  }

  static String _formatDate(DateTime d) =>
      '${d.day.toString().padLeft(2, '0')}/${d.month.toString().padLeft(2, '0')}/${d.year}';
}
