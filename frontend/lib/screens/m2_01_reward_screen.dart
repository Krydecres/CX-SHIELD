import 'package:flutter/material.dart';
import 'package:url_launcher/url_launcher.dart';

import '../core/api/api_client.dart';
import '../core/theme/app_colors.dart';
import '../core/widgets/notice_banner.dart';

final _vnPhonePattern = RegExp(r'^(\+84|0)[0-9]{9,10}$');

String? validateRewardPhone(String? value) {
  final text = (value ?? '').trim().replaceAll(RegExp(r'\s+'), '');
  if (text.isEmpty) return 'Vui lòng nhập số điện thoại.';
  if (!_vnPhonePattern.hasMatch(text)) {
    return 'Số điện thoại không hợp lệ (ví dụ 0901234567 hoặc +84901234567).';
  }
  return null;
}

class ClaimRewardResult {
  const ClaimRewardResult({
    required this.voucherCode,
    required this.channel,
    required this.messageStatus,
    required this.simulated,
    required this.notice,
    this.memberCardLink,
    this.portalLink,
  });

  final String voucherCode;
  final String channel;
  final String messageStatus;
  final bool simulated;
  final String notice;
  final String? memberCardLink;
  final String? portalLink;

  factory ClaimRewardResult.fromJson(Map<String, dynamic> json) =>
      ClaimRewardResult(
        voucherCode: json['voucherCode'] as String,
        channel: json['channel'] as String,
        messageStatus: json['messageStatus'] as String,
        simulated: json['simulated'] as bool? ?? false,
        notice: json['notice'] as String? ?? 'Đã ghi nhận yêu cầu nhận ưu đãi.',
        memberCardLink: json['memberCardLink'] as String?,
        portalLink: json['portalLink'] as String?,
      );
}

/// M2-01 · Nhận ưu đãi: khách hàng nhập SĐT và chọn kênh Zalo/SMS để nhận tin cảm ơn kèm mã Voucher.
class M201RewardScreen extends StatefulWidget {
  const M201RewardScreen({super.key, required this.businessId, this.apiClient});

  final String businessId;
  final ApiClient? apiClient;

  @override
  State<M201RewardScreen> createState() => _M201RewardScreenState();
}

class _M201RewardScreenState extends State<M201RewardScreen> {
  late final _api = widget.apiClient ?? ApiClient();
  final _formKey = GlobalKey<FormState>();
  final _phoneCtrl = TextEditingController();

  String _channel = 'ZALO';
  bool _submitting = false;
  String? _error;
  ClaimRewardResult? _result;

  /// Audit: link /reward thiếu hoặc sai businessId thì form không thể gửi thành công —
  /// báo rõ liên kết không hợp lệ thay vì hiện lỗi binding khó hiểu từ backend.
  bool get _hasValidBusinessId => RegExp(
    r'^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$',
  ).hasMatch(widget.businessId.trim());

  @override
  void dispose() {
    _phoneCtrl.dispose();
    super.dispose();
  }

  Future<void> _submit() async {
    if (_submitting) return;
    if (!_hasValidBusinessId) {
      setState(
        () => _error = 'Liên kết nhận ưu đãi không hợp lệ. Vui lòng quét lại mã QR tại cơ sở.',
      );
      return;
    }
    if (!(_formKey.currentState?.validate() ?? false)) return;
    setState(() {
      _submitting = true;
      _error = null;
    });
    try {
      final phone = _phoneCtrl.text.trim().replaceAll(RegExp(r'\s+'), '');
      final json = await _api.post('/public/rewards/claim', {
        'businessId': widget.businessId,
        'phone': phone,
        'channel': _channel,
      }) as Map<String, dynamic>;
      if (!mounted) return;
      setState(() {
        _result = ClaimRewardResult.fromJson(json);
        _submitting = false;
      });
    } on ApiException catch (e) {
      if (!mounted) return;
      setState(() {
        _error = e.message;
        _submitting = false;
      });
    } catch (_) {
      if (!mounted) return;
      setState(() {
        _error = 'Không thể đăng ký nhận ưu đãi, vui lòng thử lại.';
        _submitting = false;
      });
    }
  }

  @override
  Widget build(BuildContext context) {
    final c = context.colors;
    final theme = Theme.of(context);

    return Scaffold(
      body: Center(
        child: SingleChildScrollView(
          padding: const EdgeInsets.all(24),
          child: ConstrainedBox(
            constraints: const BoxConstraints(maxWidth: 460),
            child: Card(
              child: Padding(
                padding: const EdgeInsets.all(24),
                child: _result != null
                    ? Column(
                        crossAxisAlignment: CrossAxisAlignment.stretch,
                        mainAxisSize: MainAxisSize.min,
                        children: [
                          Icon(Icons.card_giftcard, size: 48, color: c.accent),
                          const SizedBox(height: 12),
                          Text(
                            'Nhận ưu đãi thành công',
                            style: theme.textTheme.headlineSmall,
                            textAlign: TextAlign.center,
                          ),
                          const SizedBox(height: 12),
                          NoticeBanner(
                            message: _result!.notice,
                            type: _result!.simulated
                                ? NoticeType.info
                                : NoticeType.success,
                          ),
                          if (_result!.memberCardLink?.isNotEmpty == true) ...[
                            const SizedBox(height: 12),
                            FilledButton.icon(
                              onPressed: () => launchUrl(
                                Uri.parse(_result!.memberCardLink!),
                                mode: LaunchMode.externalApplication,
                              ),
                              icon: const Icon(Icons.card_membership_outlined),
                              label: const Text('Mở thẻ thành viên và đổi quà'),
                            ),
                          ],
                          const SizedBox(height: 16),
                          Container(
                            padding: const EdgeInsets.all(16),
                            decoration: BoxDecoration(
                              color: c.secondarySoft,
                              borderRadius: BorderRadius.circular(12),
                            ),
                            child: Column(
                              children: [
                                Text(
                                  'Mã Voucher của bạn',
                                  style: theme.textTheme.bodySmall,
                                ),
                                const SizedBox(height: 4),
                                SelectableText(
                                  _result!.voucherCode,
                                  style: theme.textTheme.headlineMedium,
                                ),
                                if (_result!.portalLink != null && _result!.portalLink!.isNotEmpty) ...[
                                  const SizedBox(height: 12),
                                  SelectableText(_result!.portalLink!),
                                  const SizedBox(height: 8),
                                  FilledButton.icon(
                                    onPressed: () => launchUrl(Uri.parse(_result!.portalLink!),
                                        mode: LaunchMode.externalApplication),
                                    icon: const Icon(Icons.account_box_outlined),
                                    label: const Text('Mở ví voucher và lịch sử khảo sát'),
                                  ),
                                ],
                                const SizedBox(height: 4),
                                Text(
                                  _messageStatusText(_result!),
                                  style: theme.textTheme.bodySmall?.copyWith(
                                    color: c.textSecondary,
                                  ),
                                ),
                              ],
                            ),
                          ),
                        ],
                      )
                    : Form(
                        key: _formKey,
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.stretch,
                          mainAxisSize: MainAxisSize.min,
                          children: [
                            Text(
                              'Nhận ưu đãi',
                              style: theme.textTheme.headlineSmall,
                            ),
                            const SizedBox(height: 6),
                            Text(
                              'Nhập số điện thoại để nhận tin cảm ơn kèm mã Voucher qua Zalo hoặc SMS.',
                              style: theme.textTheme.bodyMedium?.copyWith(
                                color: c.textSecondary,
                              ),
                            ),
                            const SizedBox(height: 16),
                            if (!_hasValidBusinessId) ...[
                              const NoticeBanner(
                                message: 'Liên kết nhận ưu đãi không hợp lệ. Vui lòng quét lại mã QR tại cơ sở.',
                                type: NoticeType.warning,
                              ),
                              const SizedBox(height: 16),
                            ],
                            if (_error != null) ...[
                              NoticeBanner(
                                message: _error!,
                                type: NoticeType.error,
                              ),
                              const SizedBox(height: 16),
                            ],
                            TextFormField(
                              controller: _phoneCtrl,
                              enabled: !_submitting,
                              keyboardType: TextInputType.phone,
                              decoration: const InputDecoration(
                                labelText: 'Số điện thoại',
                                hintText: '0901234567',
                              ),
                              validator: validateRewardPhone,
                            ),
                            const SizedBox(height: 16),
                            DropdownButtonFormField<String>(
                              initialValue: _channel,
                              decoration: const InputDecoration(
                                labelText: 'Kênh nhận tin',
                              ),
                              items: const [
                                DropdownMenuItem(
                                  value: 'ZALO',
                                  child: Text('Zalo ZNS'),
                                ),
                                DropdownMenuItem(
                                  value: 'SMS',
                                  child: Text('Tin nhắn SMS'),
                                ),
                              ],
                              onChanged: _submitting
                                  ? null
                                  : (value) {
                                      if (value != null) {
                                        setState(() => _channel = value);
                                      }
                                    },
                            ),
                            const SizedBox(height: 20),
                            FilledButton(
                              onPressed: _submitting || !_hasValidBusinessId
                                  ? null
                                  : _submit,
                              child: _submitting
                                  ? const SizedBox(
                                      width: 18,
                                      height: 18,
                                      child: CircularProgressIndicator(
                                        strokeWidth: 2,
                                      ),
                                    )
                                  : const Text('Nhận mã ưu đãi'),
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

/// Khách chỉ cần biết tin đã tới hay chưa; mã voucher ở trên vẫn dùng được trong mọi trường hợp.
String _messageStatusText(ClaimRewardResult result) {
  final channel = result.channel == 'ZALO' ? 'Zalo' : result.channel;
  return switch (result.messageStatus) {
    'SENT' || 'DELIVERED' => 'Đã gửi mã qua $channel.',
    'PENDING' when !result.simulated => 'Mã sẽ được gửi qua $channel trong ít phút.',
    _ => 'Chưa gửi được qua $channel. Bạn hãy lưu lại mã ở trên để dùng.',
  };
}
