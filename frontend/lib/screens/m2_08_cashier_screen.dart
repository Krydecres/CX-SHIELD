import 'dart:async';

import 'package:flutter/material.dart';
import 'package:mobile_scanner/mobile_scanner.dart';

import '../core/api/api_client.dart';
import '../core/session/session_controller.dart';
import '../core/widgets/admin_page.dart';
import '../core/widgets/form_label.dart';
import '../features/d6_01_rewards/voucher_redemption_api.dart';

/// M2-08 · Thu ngân đổi voucher bằng mã/QR hoặc ghi nhận phương thức POS.
class M208CashierScreen extends StatefulWidget {
  const M208CashierScreen({super.key, required this.session});

  final SessionController session;

  @override
  State<M208CashierScreen> createState() => _M208CashierScreenState();
}

class _M208CashierScreenState extends State<M208CashierScreen> {
  late final _api = VoucherRedemptionApi(widget.session.api);
  final _voucherCodeController = TextEditingController();

  bool _isSubmitting = false;
  bool _scannerOpen = false;
  bool _tableGiftSelected = false;
  String? _error;
  String? _success;

  @override
  void dispose() {
    _voucherCodeController.dispose();
    super.dispose();
  }

  Future<void> _redeemVoucher({
    String? scannedCode,
    VoucherRedemptionMethod? method,
  }) async {
    // Audit: chặn double-submit ngay trong hàm (kể cả quét QR burst cùng frame).
    if (_isSubmitting) return;
    final businessId = widget.session.business?.id;
    final branchId = widget.session.selectedBranch?.id;
    final code = (scannedCode ?? _voucherCodeController.text).trim();
    final redemptionMethod =
        method ??
        (_tableGiftSelected
            ? VoucherRedemptionMethod.pos
            : VoucherRedemptionMethod.manualCode);
    if (businessId == null) {
      setState(() => _error = 'Không tìm thấy cơ sở để đổi voucher.');
      return;
    }
    if (branchId == null) {
      setState(() => _error = 'Vui lòng chọn chi nhánh để đổi quà.');
      return;
    }
    if (code.isEmpty) {
      setState(() => _error = 'Vui lòng nhập hoặc quét mã voucher.');
      return;
    }

    setState(() {
      _isSubmitting = true;
      _scannerOpen = false;
      if (redemptionMethod == VoucherRedemptionMethod.qrScan) {
        _tableGiftSelected = false;
      }
      _error = null;
      _success = null;
    });
    try {
      final result = await _api.redeem(
        businessId: businessId,
        branchId: branchId,
        voucherCode: code,
        method: redemptionMethod,
      );
      if (!mounted) return;
      setState(() {
        _voucherCodeController.clear();
        _tableGiftSelected = false;
        _success = result.method == 'POS'
            ? 'Đã ghi nhận đổi voucher tại bàn.'
            : result.rewardName == null
            ? 'Đổi voucher thành công.'
            : 'Đổi thành công: ${result.rewardName}.';
      });
    } on ApiException catch (error) {
      if (!mounted) return;
      setState(() => _error = error.message);
    } catch (error) {
      // Audit: lỗi parse/network không phải ApiException trước đây làm _isSubmitting
      // không bao giờ reset → màn hình treo vô thời hạn.
      if (!mounted) return;
      setState(() => _error = 'Không thể đổi voucher. Vui lòng thử lại: $error');
    } finally {
      if (mounted) setState(() => _isSubmitting = false);
    }
  }

  void _onScan(BarcodeCapture capture) {
    if (_isSubmitting) return;
    final code = capture.barcodes
        .map((barcode) => barcode.rawValue)
        .whereType<String>()
        .firstOrNull;
    if (code == null || code.trim().isEmpty) return;
    unawaited(
      _redeemVoucher(scannedCode: code, method: VoucherRedemptionMethod.qrScan),
    );
  }

  @override
  Widget build(BuildContext context) {
    final business = widget.session.business;
    return AdminPage(
      title: 'M2-08: Thu ngân đổi quà',
      subtitle: business == null
          ? 'Quét hoặc nhập mã voucher để xác thực và áp dụng.'
          : 'Đổi quà tại ${business.displayName ?? business.brandName}.',
      children: [
        if (business == null)
          const SectionCard(
            title: 'Chưa chọn cơ sở',
            child: Text('Đăng nhập vào cơ sở trước khi đổi quà.'),
          )
        else ...[
          if (widget.session.branches.length > 1) ...[
            SectionCard(
              title: 'Chi nhánh',
              child: DropdownButtonFormField<String>(
                initialValue: widget.session.selectedBranch?.id,
                decoration: const InputDecoration(labelText: 'Đổi quà tại'),
                items: [
                  for (final branch in widget.session.branches)
                    DropdownMenuItem(
                      value: branch.id,
                      child: Text(branch.name),
                    ),
                ],
                onChanged: (id) {
                  final branch = widget.session.branches
                      .where((item) => item.id == id)
                      .firstOrNull;
                  if (branch != null) widget.session.selectBranch(branch);
                },
              ),
            ),
            const SizedBox(height: AppSpace.md),
          ],
          SectionCard(
            title: 'Xác thực voucher',
            subtitle: 'Quét mã QR hoặc nhập mã voucher hợp lệ. Chọn quà tại bàn để ghi nhận phương thức POS.',
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                if (_scannerOpen) ...[
                  ClipRRect(
                    borderRadius: BorderRadius.circular(12),
                    child: SizedBox(
                      height: 280,
                      child: MobileScanner(onDetect: _onScan),
                    ),
                  ),
                  const SizedBox(height: AppSpace.md),
                  OutlinedButton.icon(
                    onPressed: _isSubmitting
                        ? null
                        : () => setState(() => _scannerOpen = false),
                    icon: const Icon(Icons.close),
                    label: const Text('Đóng camera'),
                  ),
                  const SizedBox(height: AppSpace.md),
                ],
                const FormLabel('Mã voucher'),
                const SizedBox(height: AppSpace.xs),
                TextField(
                  key: const Key('voucher-code-field'),
                  controller: _voucherCodeController,
                  enabled: !_isSubmitting,
                  textCapitalization: TextCapitalization.characters,
                  textInputAction: TextInputAction.done,
                  onSubmitted: (_) => _redeemVoucher(),
                  decoration: const InputDecoration(
                    hintText: 'Ví dụ: CX-ABC123',
                    prefixIcon: Icon(Icons.confirmation_number_outlined),
                  ),
                ),
                CheckboxListTile(
                  key: const Key('table-gift-checkbox'),
                  value: _tableGiftSelected,
                  onChanged: _isSubmitting
                      ? null
                      : (selected) => setState(
                          () => _tableGiftSelected = selected ?? false,
                        ),
                  title: const Text('Đã gửi quà tại bàn'),
                  subtitle: const Text(
                    'Mã voucher vẫn bắt buộc; phương thức ghi nhận là POS.',
                  ),
                  contentPadding: EdgeInsets.zero,
                  controlAffinity: ListTileControlAffinity.leading,
                ),
                const SizedBox(height: AppSpace.md),
                Wrap(
                  spacing: AppSpace.md,
                  runSpacing: AppSpace.md,
                  children: [
                    FilledButton.icon(
                      key: const Key('redeem-voucher-button'),
                      onPressed: _isSubmitting ? null : () => _redeemVoucher(),
                      icon: _isSubmitting
                          ? const SizedBox.square(
                              dimension: 18,
                              child: CircularProgressIndicator(strokeWidth: 2),
                            )
                          : const Icon(Icons.check_circle_outline),
                      label: const Text('Đổi voucher'),
                    ),
                    OutlinedButton.icon(
                      onPressed: _isSubmitting
                          ? null
                          : () => setState(() {
                              _scannerOpen = true;
                              _error = null;
                              _success = null;
                            }),
                      icon: const Icon(Icons.qr_code_scanner),
                      label: const Text('Quét mã QR'),
                    ),
                  ],
                ),
              ],
            ),
          ),
          if (_error != null) ...[
            const SizedBox(height: AppSpace.md),
            _StatusMessage(message: _error!, isError: true),
          ],
          if (_success != null) ...[
            const SizedBox(height: AppSpace.md),
            _StatusMessage(message: _success!, isError: false),
          ],
        ],
      ],
    );
  }
}

class _StatusMessage extends StatelessWidget {
  const _StatusMessage({required this.message, required this.isError});

  final String message;
  final bool isError;

  @override
  Widget build(BuildContext context) {
    final colors = Theme.of(context).colorScheme;
    return Semantics(
      liveRegion: true,
      child: Card(
        color: isError ? colors.errorContainer : colors.secondaryContainer,
        child: Padding(
          padding: const EdgeInsets.all(AppSpace.lg),
          child: Row(
            children: [
              Icon(isError ? Icons.error_outline : Icons.check_circle_outline),
              const SizedBox(width: AppSpace.md),
              Expanded(child: Text(message)),
            ],
          ),
        ),
      ),
    );
  }
}
