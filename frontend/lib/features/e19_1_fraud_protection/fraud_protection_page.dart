import 'package:flutter/material.dart';

import '../../core/api/api_client.dart';
import '../../core/session/session_controller.dart';
import '../../core/widgets/admin_page.dart';
import '../../core/widgets/notice_banner.dart';
import 'fraud_protection_api.dart';

/// SCRUM-166 (E19.1) · /fraud — cấu hình giới hạn rate-limit cho endpoint công
/// khai và quản lý danh sách IP bị chặn. Chỉ Chủ cơ sở (OWNER) hoặc Quản trị
/// viên (ADMIN) được thay đổi; backend kiểm tra quyền lần nữa ở tầng service.
class FraudProtectionPage extends StatefulWidget {
  const FraudProtectionPage({super.key, required this.session, this.api});

  final SessionController session;
  final FraudProtectionApi? api;

  @override
  State<FraudProtectionPage> createState() => _FraudProtectionPageState();
}

class _FraudProtectionPageState extends State<FraudProtectionPage> {
  late final _api = widget.api ?? FraudProtectionApi(widget.session.api);
  final _formKey = GlobalKey<FormState>();
  final _publicLimitController = TextEditingController();
  final _feedbackLimitController = TextEditingController();
  final _ipController = TextEditingController();
  final _reasonController = TextEditingController();

  String? _loadedBusinessId;
  RateLimitSettings? _settings;
  List<BlockedIp> _blocked = const [];
  String _durationKey = '24';
  bool _loading = false;
  bool _saving = false;
  bool _blocking = false;
  String? _unblockingId;
  String? _loadError;
  String? _rewardLoadError;
  ({String text, NoticeType type})? _notice;

  // SCRUM-167 (E19.2): cấu hình giới hạn tần suất voucher theo SĐT.
  RewardFrequencyConfig? _rewardFrequency;
  bool _loadingFrequency = false;
  bool _savingFrequency = false;
  final _maxClaimsController = TextEditingController();
  final _windowDaysController = TextEditingController();

  bool get _canEdit {
    final role = widget.session.membership?.role;
    return role == 'OWNER' || role == 'ADMIN';
  }

  @override
  void initState() {
    super.initState();
    widget.session.addListener(_onSessionChanged);
    _onSessionChanged();
  }

  @override
  void dispose() {
    widget.session.removeListener(_onSessionChanged);
    _publicLimitController.dispose();
    _feedbackLimitController.dispose();
    _ipController.dispose();
    _reasonController.dispose();
    _maxClaimsController.dispose();
    _windowDaysController.dispose();
    super.dispose();
  }

  void _onSessionChanged() {
    final businessId = widget.session.business?.id;
    if (businessId == null) {
      if (_loadedBusinessId != null || _settings != null || _rewardFrequency != null) {
        setState(() {
          _loadedBusinessId = null;
          _settings = null;
          _rewardFrequency = null;
          _blocked = const [];
          _loading = false;
          _loadingFrequency = false;
          _loadError = null;
          _rewardLoadError = null;
        });
      }
      return;
    }
    if (businessId != _loadedBusinessId) {
      _loadedBusinessId = businessId;
      _rewardFrequency = null;
      _rewardLoadError = null;
      if (_canEdit) {
        _load();
      }
    } else if (mounted) {
      setState(() {});
    }
  }

  Future<void> _load() async {
    final businessId = _loadedBusinessId;
    if (businessId == null) return;
    setState(() {
      _loading = true;
      _loadingFrequency = true;
      _loadError = null;
      _rewardLoadError = null;
      _notice = null;
    });
    // E19.1: giới hạn tốc độ + danh sách IP bị chặn — không được làm mất do lỗi E19.2.
    try {
      final settings = await _api.getSettings(businessId);
      final blocked = await _api.listBlocked(businessId);
      if (!mounted || businessId != _loadedBusinessId) return;
      setState(() {
        _settings = settings;
        _blocked = blocked;
        _publicLimitController.text = settings.publicRequestsPerMinute.toString();
        _feedbackLimitController.text = settings.feedbackRequestsPerMinute.toString();
      });
    } on ApiException catch (e) {
      if (!mounted || businessId != _loadedBusinessId) return;
      setState(() => _loadError = e.message);
    } catch (e) {
      if (!mounted || businessId != _loadedBusinessId) return;
      setState(() => _loadError = 'Không thể tải cấu hình chống gian lận: $e');
    }
    // E19.2: giới hạn voucher theo SĐT — lỗi ở đây chỉ hiện thông báo trong section của nó,
    // không làm ảnh hưởng đến E19.1.
    try {
      final frequency = await _api.getRewardFrequency(businessId);
      if (!mounted || businessId != _loadedBusinessId) return;
      setState(() {
        _rewardFrequency = frequency;
        _rewardLoadError = null;
        _maxClaimsController.text = frequency.maxClaimsPerPhone.toString();
        _windowDaysController.text = frequency.claimWindowDays.toString();
      });
    } catch (e) {
      if (!mounted || businessId != _loadedBusinessId) return;
      setState(() {
        _rewardFrequency = null;
        _rewardLoadError = e.toString();
      });
    } finally {
      if (mounted && businessId == _loadedBusinessId) {
        setState(() {
          _loading = false;
          _loadingFrequency = false;
        });
      }
    }
  }

  Future<void> _saveSettings() async {
    final businessId = _loadedBusinessId;
    if (businessId == null || _saving || !_formKey.currentState!.validate()) return;
    setState(() {
      _saving = true;
      _notice = null;
    });
    try {
      final saved = await _api.updateSettings(
        businessId,
        publicRequestsPerMinute: int.parse(_publicLimitController.text.trim()),
        feedbackRequestsPerMinute: int.parse(_feedbackLimitController.text.trim()),
      );
      if (!mounted) return;
      setState(() {
        _settings = saved;
        _notice = (text: 'Đã lưu cấu hình giới hạn rate limit.', type: NoticeType.success);
      });
    } on ApiException catch (e) {
      if (mounted) setState(() => _notice = (text: e.message, type: NoticeType.error));
    } catch (e) {
      if (mounted) setState(() => _notice = (text: 'Không thể lưu cấu hình: $e', type: NoticeType.error));
    } finally {
      if (mounted) setState(() => _saving = false);
    }
  }

  Future<void> _saveRewardFrequency() async {
    final businessId = _loadedBusinessId;
    final reward = _rewardFrequency;
    if (businessId == null || reward == null || _savingFrequency) return;
    final maxClaims = int.tryParse(_maxClaimsController.text.trim());
    final windowDays = int.tryParse(_windowDaysController.text.trim());
    if (maxClaims == null || maxClaims < 1) {
      setState(() => _notice = (text: 'Số lần nhận tối đa phải là số nguyên lớn hơn 0.', type: NoticeType.error));
      return;
    }
    if (windowDays == null || windowDays < 1) {
      setState(() => _notice = (text: 'Cửa sổ thời gian phải là số nguyên lớn hơn 0.', type: NoticeType.error));
      return;
    }
    setState(() {
      _savingFrequency = true;
      _notice = null;
    });
    try {
      await _api.updateRewardFrequency(
        businessId,
        reward.rewardId,
        maxClaimsPerPhone: maxClaims,
        claimWindowDays: windowDays,
      );
      if (!mounted) return;
      setState(() {
        _rewardFrequency = RewardFrequencyConfig(
          businessId: businessId,
          rewardId: reward.rewardId,
          maxClaimsPerPhone: maxClaims,
          claimWindowDays: windowDays,
        );
        _notice = (text: 'Đã lưu cấu hình giới hạn voucher theo SĐT.', type: NoticeType.success);
      });
    } on ApiException catch (e) {
      if (mounted) setState(() => _notice = (text: e.message, type: NoticeType.error));
    } catch (e) {
      if (mounted) setState(() => _notice = (text: 'Không thể lưu cấu hình voucher: $e', type: NoticeType.error));
    } finally {
      if (mounted) setState(() => _savingFrequency = false);
    }
  }

  Future<void> _blockIp() async {
    final businessId = _loadedBusinessId;
    final ip = _ipController.text.trim();
    if (businessId == null || _blocking) return;
    if (ip.isEmpty) {
      setState(() => _notice = (text: 'Vui lòng nhập địa chỉ IP cần chặn.', type: NoticeType.error));
      return;
    }
    // Audit: chặn IP rác ("not-an-ip") tạo bản ghi chặn vô dụng kèm báo thành công giả.
    if (!_isValidIp(ip)) {
      setState(() => _notice = (text: 'Địa chỉ IP không hợp lệ (IPv4 hoặc IPv6).', type: NoticeType.error));
      return;
    }
    setState(() {
      _blocking = true;
      _notice = null;
    });
    try {
      final created = await _api.blockIp(
        businessId,
        ipAddress: ip,
        reason: _reasonController.text.trim().isEmpty ? null : _reasonController.text.trim(),
        blockedForHours: _blockedForHours,
      );
      if (!mounted) return;
      setState(() {
        _blocked = [created, ..._blocked];
        _ipController.clear();
        _reasonController.clear();
        _notice = (text: 'Đã chặn IP $ip.', type: NoticeType.success);
      });
    } on ApiException catch (e) {
      if (mounted) setState(() => _notice = (text: e.message, type: NoticeType.error));
    } catch (e) {
      if (mounted) setState(() => _notice = (text: 'Không thể chặn IP: $e', type: NoticeType.error));
    } finally {
      if (mounted) setState(() => _blocking = false);
    }
  }

  Future<void> _unblock(BlockedIp blocked) async {
    final businessId = _loadedBusinessId;
    // Audit: chặn double-tap gửi 2 DELETE — lần 2 nhận 404 ghi đè thông báo thành công.
    if (businessId == null || _unblockingId != null) return;
    setState(() {
      _unblockingId = blocked.id;
      _notice = null;
    });
    try {
      await _api.unblockIp(businessId, blocked.id);
      if (!mounted) return;
      setState(() {
        _blocked = _blocked.where((item) => item.id != blocked.id).toList();
        _notice = (text: 'Đã mở chặn IP ${blocked.ipAddress}.', type: NoticeType.success);
      });
    } on ApiException catch (e) {
      if (mounted) setState(() => _notice = (text: e.message, type: NoticeType.error));
    } catch (e) {
      if (mounted) setState(() => _notice = (text: 'Không thể mở chặn IP: $e', type: NoticeType.error));
    } finally {
      if (mounted) setState(() => _unblockingId = null);
    }
  }

  static bool _isValidIp(String value) {
    final ipv4 = RegExp(r'^(\d{1,3})\.(\d{1,3})\.(\d{1,3})\.(\d{1,3})$').firstMatch(value);
    if (ipv4 != null) {
      return [for (var i = 1; i <= 4; i++) int.parse(ipv4.group(i)!)].every((o) => o <= 255);
    }
    return value.contains(':') && RegExp(r'^[0-9a-fA-F:]+$').hasMatch(value) && !value.contains(':::');
  }

  int? get _blockedForHours => switch (_durationKey) {
        '1' => 1,
        '168' => 168,
        'perm' => null,
        _ => 24,
      };

  @override
  Widget build(BuildContext context) {
    final business = widget.session.business;
    return AdminPage(
      title: 'Chống gian lận & Spam',
      subtitle: 'E19.1 · Giới hạn tốc độ cho endpoint công khai và chặn IP lạm dụng.',
      actions: OutlinedButton.icon(
        onPressed: _loading || business == null || !_canEdit ? null : _load,
        icon: const Icon(Icons.refresh, size: 18),
        label: const Text('Làm mới'),
      ),
      children: [
        if (business == null)
          const NoticeBanner(message: 'Chưa có thông tin cơ sở để cấu hình chống gian lận.', type: NoticeType.warning)
        else if (!_canEdit)
          const NoticeBanner(
            message: 'Chỉ Chủ cơ sở (OWNER) hoặc Quản trị viên (ADMIN) mới được cấu hình giới hạn rate limit và chặn IP.',
            type: NoticeType.warning,
          )
        else if (_loading)
          const Padding(padding: EdgeInsets.all(40), child: Center(child: CircularProgressIndicator()))
        else if (_loadError != null)
          NoticeBanner(
            message: _loadError!,
            type: NoticeType.error,
            action: TextButton(onPressed: _load, child: const Text('Tải lại')),
          )
        else ...[
          if (_notice != null) ...[
            NoticeBanner(message: _notice!.text, type: _notice!.type),
            const SizedBox(height: AppSpace.lg),
          ],
          SectionCard(
            title: 'Giới hạn tốc độ (Rate limit)',
            subtitle: 'Số request tối đa mỗi phút từ một IP. Vượt giới hạn sẽ nhận HTTP 429 RATE_LIMIT_EXCEEDED.',
            child: Form(
              key: _formKey,
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [
                  TextFormField(
                    key: const Key('fraud-public-limit-field'),
                    controller: _publicLimitController,
                    decoration: const InputDecoration(
                      labelText: 'Request/phút — endpoint công khai (/api/v1/public/**)',
                    ),
                    keyboardType: TextInputType.number,
                    validator: _positiveIntValidator('Hạn mức phải là số nguyên lớn hơn 0.'),
                  ),
                  const SizedBox(height: AppSpace.md),
                  TextFormField(
                    key: const Key('fraud-feedbacks-limit-field'),
                    controller: _feedbackLimitController,
                    decoration: const InputDecoration(
                      labelText: 'Request/phút — endpoint góp ý (/api/v1/feedbacks/**)',
                    ),
                    keyboardType: TextInputType.number,
                    validator: _positiveIntValidator('Hạn mức phải là số nguyên lớn hơn 0.'),
                  ),
                  const SizedBox(height: AppSpace.md),
                  Align(
                    alignment: Alignment.centerRight,
                    child: FilledButton.icon(
                      onPressed: _saving ? null : _saveSettings,
                      icon: _saving
                          ? const SizedBox.square(dimension: 18, child: CircularProgressIndicator(strokeWidth: 2))
                          : const Icon(Icons.save_outlined, size: 18),
                      label: const Text('Lưu cấu hình giới hạn'),
                    ),
                  ),
                ],
              ),
            ),
          ),
          const SizedBox(height: AppSpace.lg),
          SectionCard(
            title: 'Chặn IP lạm dụng',
            subtitle: 'IP bị chặn nhận HTTP 403 IP_BLOCKED trên các endpoint công khai.',
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                TextFormField(
                  key: const Key('fraud-block-ip-field'),
                  controller: _ipController,
                  decoration: const InputDecoration(labelText: 'Địa chỉ IP cần chặn'),
                ),
                const SizedBox(height: AppSpace.md),
                TextFormField(
                  key: const Key('fraud-block-reason-field'),
                  controller: _reasonController,
                  decoration: const InputDecoration(labelText: 'Lý do chặn (không bắt buộc)'),
                  maxLength: 500,
                ),
                const SizedBox(height: AppSpace.md),
                DropdownButtonFormField<String>(
                  key: const Key('fraud-block-duration-field'),
                  initialValue: _durationKey,
                  decoration: const InputDecoration(labelText: 'Thời gian chặn'),
                  items: const [
                    DropdownMenuItem(value: '1', child: Text('1 giờ')),
                    DropdownMenuItem(value: '24', child: Text('24 giờ')),
                    DropdownMenuItem(value: '168', child: Text('7 ngày')),
                    DropdownMenuItem(value: 'perm', child: Text('Vĩnh viễn (đến khi mở chặn)')),
                  ],
                  onChanged: _blocking ? null : (value) => setState(() => _durationKey = value ?? '24'),
                ),
                const SizedBox(height: AppSpace.md),
                Align(
                  alignment: Alignment.centerRight,
                  child: FilledButton.icon(
                    key: const Key('fraud-block-button'),
                    onPressed: _blocking ? null : _blockIp,
                    icon: _blocking
                        ? const SizedBox.square(dimension: 18, child: CircularProgressIndicator(strokeWidth: 2))
                        : const Icon(Icons.block_outlined, size: 18),
                    label: const Text('Chặn IP'),
                  ),
                ),
              ],
            ),
          ),
          const SizedBox(height: AppSpace.lg),
          SectionCard(
            title: 'Danh sách IP đang bị chặn',
            subtitle: 'Bấm nút thùng rác để mở chặn một IP.',
            child: _blocked.isEmpty
                ? const Padding(
                    padding: EdgeInsets.symmetric(vertical: AppSpace.lg),
                    child: Center(child: Text('Chưa có IP nào bị chặn.')),
                  )
                : Column(
                    children: [
                      for (var i = 0; i < _blocked.length; i++) ...[
                        if (i > 0) const Divider(height: AppSpace.xl),
                        _BlockedIpTile(
                          blocked: _blocked[i],
                          onUnblock: _unblockingId != null ? null : () => _unblock(_blocked[i]),
                        ),
                      ],
                    ],
                  ),
          ),
          const SizedBox(height: AppSpace.lg),
          SectionCard(
            title: 'Giới hạn voucher theo SĐT',
            subtitle: 'Số lần nhận tối đa mỗi SĐT trong cửa sổ thời gian (mặc định 1 lần / 30 ngày).',
            child: _loadingFrequency
                ? const Padding(padding: EdgeInsets.all(40), child: Center(child: CircularProgressIndicator()))
                : _rewardLoadError != null
                    ? Padding(
                        padding: const EdgeInsets.symmetric(vertical: AppSpace.lg),
                        child: Center(child: Text(_rewardLoadError!)),
                      )
                    : Column(
                    crossAxisAlignment: CrossAxisAlignment.stretch,
                    children: [
                      if (_rewardFrequency == null)
                        const Padding(
                          padding: EdgeInsets.symmetric(vertical: AppSpace.lg),
                          child: Center(child: Text('Chưa có phần thưởng nào để cấu hình giới hạn tần suất.')),
                        )
                      else ...[
                        TextFormField(
                          key: const Key('fraud-voucher-max-claims-field'),
                          controller: _maxClaimsController,
                          decoration: const InputDecoration(
                            labelText: 'Số lần nhận tối đa mỗi SĐT',
                            helperText: 'Mặc định 1 lần',
                          ),
                          keyboardType: TextInputType.number,
                        ),
                        const SizedBox(height: AppSpace.md),
                        TextFormField(
                          key: const Key('fraud-voucher-window-days-field'),
                          controller: _windowDaysController,
                          decoration: const InputDecoration(
                            labelText: 'Cửa sổ tính tần suất (ngày)',
                            helperText: 'Mặc định 30 ngày',
                          ),
                          keyboardType: TextInputType.number,
                        ),
                        const SizedBox(height: AppSpace.md),
                        Align(
                          alignment: Alignment.centerRight,
                          child: FilledButton.icon(
                            onPressed: _savingFrequency ? null : _saveRewardFrequency,
                            icon: _savingFrequency
                                ? const SizedBox.square(dimension: 18, child: CircularProgressIndicator(strokeWidth: 2))
                                : const Icon(Icons.save_outlined, size: 18),
                            label: const Text('Lưu cấu hình giới hạn voucher'),
                          ),
                        ),
                      ],
                    ],
                  ),
          ),
        ],
      ],
    );
  }

  static String? Function(String?) _positiveIntValidator(String message) => (value) {
        final parsed = int.tryParse(value?.trim() ?? '');
        return parsed == null || parsed < 1 ? message : null;
      };
}

class _BlockedIpTile extends StatelessWidget {
  const _BlockedIpTile({required this.blocked, required this.onUnblock});

  final BlockedIp blocked;
  final VoidCallback? onUnblock;

  @override
  Widget build(BuildContext context) {
    final details = <String>[
      if (blocked.reason?.trim().isNotEmpty == true) blocked.reason!.trim(),
      blocked.blockedUntil == null
          ? 'Chặn vĩnh viễn'
          : 'Đến ${_formatDateTime(blocked.blockedUntil!)}',
      if (blocked.createdAt != null) 'Chặn lúc ${_formatDateTime(blocked.createdAt!)}',
    ];
    return ListTile(
      contentPadding: EdgeInsets.zero,
      leading: const Icon(Icons.block_outlined),
      title: Text(blocked.ipAddress),
      subtitle: Text(details.join(' · ')),
      trailing: IconButton(
        tooltip: 'Mở chặn IP',
        onPressed: onUnblock,
        icon: const Icon(Icons.delete_outline),
      ),
    );
  }

  static String _formatDateTime(DateTime value) =>
      '${value.day.toString().padLeft(2, '0')}/${value.month.toString().padLeft(2, '0')}/${value.year} '
      '${value.hour.toString().padLeft(2, '0')}:${value.minute.toString().padLeft(2, '0')}';
}
