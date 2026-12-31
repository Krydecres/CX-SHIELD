import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

import '../../core/session/session_controller.dart';
import '../../core/widgets/admin_page.dart';
import '../../core/widgets/notice_banner.dart';
import 'reward_api.dart';
import 'reward_models.dart';

class RewardsPage extends StatefulWidget {
  const RewardsPage({super.key, required this.session});

  final SessionController session;

  @override
  State<RewardsPage> createState() => _RewardsPageState();
}

class _RewardsPageState extends State<RewardsPage> {
  late final _api = RewardApi(widget.session.api);

  String? _loadedBusinessId;
  List<Reward> _rewards = const [];
  bool _loading = false;
  String? _loadError;
  ({String text, NoticeType type})? _notice;

  final _delayCtrl = TextEditingController(text: '0');
  bool _savingDelay = false;

  bool get _canEdit => widget.session.membership?.canManageFunnel ?? false;
  bool get _isOwner => widget.session.membership?.isOwner ?? false;

  @override
  void initState() {
    super.initState();
    widget.session.addListener(_onSessionChanged);
    _onSessionChanged();
  }

  @override
  void dispose() {
    widget.session.removeListener(_onSessionChanged);
    _delayCtrl.dispose();
    super.dispose();
  }

  void _onSessionChanged() {
    final businessId = widget.session.business?.id;
    if (businessId == null) {
      if (_loadedBusinessId != null || _rewards.isNotEmpty) {
        setState(() {
          _loadedBusinessId = null;
          _rewards = const [];
          _loading = false;
          _loadError = null;
        });
      }
      return;
    }
    if (businessId != _loadedBusinessId) {
      _loadedBusinessId = businessId;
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
      _loadError = null;
      _notice = null;
    });
    try {
      final rewards = await _api.list(businessId);
      var delayMinutes = 0;
      try {
        delayMinutes = await _api.getThankYouDelay(businessId);
      } catch (_) {
        // Bỏ qua nếu backend chưa cấu hình reward-settings để không chặn tải danh sách quà.
      }
      if (!mounted || businessId != _loadedBusinessId) return;
      setState(() {
        _rewards = rewards;
        _delayCtrl.text = '$delayMinutes';
      });
    } catch (e) {
      if (mounted) setState(() => _loadError = e.toString());
    } finally {
      if (mounted && businessId == _loadedBusinessId) setState(() => _loading = false);
    }
  }

  Future<void> _openForm({Reward? reward}) async {
    final businessId = _loadedBusinessId;
    if (businessId == null || !_canEdit) return;

    final saved = await showDialog<Reward>(
      context: context,
      barrierDismissible: false,
      builder: (context) => _RewardFormDialog(api: _api, businessId: businessId, reward: reward),
    );
    if (saved == null || !mounted) return;
    setState(() {
      if (reward == null) {
        _rewards = [..._rewards, saved];
      } else {
        _rewards = _rewards.map((item) => item.id == saved.id ? saved : item).toList();
      }
      _notice = (
        text: reward == null ? 'Đã thêm quà tri ân "${saved.name}".' : 'Đã cập nhật quà tri ân "${saved.name}".',
        type: NoticeType.success,
      );
    });
  }

  Future<void> _saveDelay() async {
    final businessId = _loadedBusinessId;
    if (businessId == null || !_isOwner || _savingDelay) return;
    final parsed = int.tryParse(_delayCtrl.text.trim());
    if (parsed == null || parsed < 0 || parsed > 1440) {
      setState(() {
        _notice = (
          text: 'Thời gian gửi tin cảm ơn phải là số nguyên từ 0 đến 1440 phút.',
          type: NoticeType.error,
        );
      });
      return;
    }
    setState(() {
      _savingDelay = true;
      _notice = null;
    });
    try {
      final savedMinutes = await _api.updateThankYouDelay(businessId, parsed);
      if (!mounted) return;
      setState(() {
        _delayCtrl.text = '$savedMinutes';
        _notice = (
          text: savedMinutes == 0
              ? 'Đã lưu: gửi tin cảm ơn ngay sau khi khách nhận ưu đãi.'
              : 'Đã lưu: tự động gửi tin cảm ơn sau $savedMinutes phút.',
          type: NoticeType.success,
        );
      });
    } catch (e) {
      if (mounted) {
        setState(() {
          _notice = (text: 'Không lưu được thời gian gửi tin cảm ơn: $e', type: NoticeType.error);
        });
      }
    } finally {
      if (mounted) setState(() => _savingDelay = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final business = widget.session.business;
    return AdminPage(
      title: 'Khuyến mãi & quà',
      subtitle: business == null
          ? 'Cấu hình quà tri ân dành cho khách hàng.'
          : 'Cấu hình quà tri ân cho ${business.brandName}.',
      actions: Wrap(
        spacing: AppSpace.sm,
        runSpacing: AppSpace.sm,
        children: [
          OutlinedButton.icon(
            onPressed: _loading || business == null || !_canEdit ? null : _load,
            icon: const Icon(Icons.refresh, size: 18),
            label: const Text('Làm mới'),
          ),
          if (business != null && _canEdit)
            FilledButton.icon(
              onPressed: _loading
                  ? null
                  : () => _openForm(reward: _rewards.isEmpty ? null : _rewards.first),
              icon: Icon(_rewards.isEmpty ? Icons.add : Icons.edit_outlined, size: 18),
              label: Text(_rewards.isEmpty ? 'Cấu hình quà' : 'Chỉnh sửa quà'),
            ),
        ],
      ),
      children: [
        if (business == null)
          const NoticeBanner(message: 'Chưa có thông tin cơ sở để quản lý quà tri ân.', type: NoticeType.warning)
        else if (!_canEdit)
          const NoticeBanner(
            message: 'Chỉ Chủ cơ sở hoặc Quản lý chi nhánh mới được xem và cấu hình quà tri ân.',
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
          if (_rewards.length > 1) ...[
            const NoticeBanner(
              message: 'Cơ sở đang có nhiều cấu hình quà. Hãy giữ lại một cấu hình trước khi chạy migration E6.1.',
              type: NoticeType.warning,
            ),
            const SizedBox(height: AppSpace.lg),
          ],
          if (_notice != null) ...[
            NoticeBanner(message: _notice!.text, type: _notice!.type),
            const SizedBox(height: AppSpace.lg),
          ],
          SectionCard(
            title: 'Danh sách quà tri ân',
            subtitle: 'Mỗi cơ sở có một cấu hình. Quà được cấp khi khảo sát hoàn tất, không phụ thuộc số sao.',
            child: _rewards.isEmpty
                ? const Padding(
                    padding: EdgeInsets.symmetric(vertical: AppSpace.xl),
                    child: Center(child: Text('Chưa có quà tri ân. Hãy thêm quà để bắt đầu cấu hình.')),
                  )
                : Column(
                    children: [
                      for (var index = 0; index < _rewards.length; index++) ...[
                        if (index > 0) const Divider(height: AppSpace.xl),
                        _RewardListTile(reward: _rewards[index], onEdit: () => _openForm(reward: _rewards[index])),
                      ],
                    ],
                  ),
          ),
          const SizedBox(height: AppSpace.lg),
          SectionCard(
            title: 'Thời gian gửi tin cảm ơn (Zalo / SMS)',
            subtitle:
                'Cài đặt số phút chờ trước khi tự động gửi tin cảm ơn sau khi khách nhập SĐT (0 = gửi ngay, tối đa 1440 phút).',
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                if (!_isOwner)
                  const Padding(
                    padding: EdgeInsets.only(bottom: AppSpace.md),
                    child: NoticeBanner(
                      message: 'Chỉ Chủ cơ sở mới được thay đổi thời gian gửi tin cảm ơn.',
                      type: NoticeType.info,
                    ),
                  ),
                Wrap(
                  spacing: AppSpace.sm,
                  runSpacing: AppSpace.sm,
                  children: [
                    for (final preset in [(0, 'Ngay (0 phút)'), (15, 'Sau 15 phút'), (60, 'Sau 60 phút')])
                      ChoiceChip(
                        label: Text(preset.$2),
                        selected: int.tryParse(_delayCtrl.text.trim()) == preset.$1,
                        onSelected: !_isOwner || _savingDelay
                            ? null
                            : (_) => setState(() => _delayCtrl.text = '${preset.$1}'),
                      ),
                  ],
                ),
                const SizedBox(height: AppSpace.md),
                Wrap(
                  spacing: AppSpace.md,
                  runSpacing: AppSpace.sm,
                  children: [
                    SizedBox(
                      width: 220,
                      child: TextField(
                        key: const Key('thank-you-delay-input'),
                        controller: _delayCtrl,
                        enabled: _isOwner && !_savingDelay,
                        keyboardType: TextInputType.number,
                        inputFormatters: [FilteringTextInputFormatter.digitsOnly],
                        decoration: const InputDecoration(
                          labelText: 'Thời gian chờ (phút)',
                          helperText: 'Từ 0 đến 1440 phút',
                        ),
                      ),
                    ),
                    if (_isOwner)
                      FilledButton.icon(
                        key: const Key('save-thank-you-delay-button'),
                        onPressed: _savingDelay ? null : _saveDelay,
                        icon: _savingDelay
                            ? const SizedBox(width: 16, height: 16, child: CircularProgressIndicator(strokeWidth: 2))
                            : const Icon(Icons.schedule_send_outlined, size: 18),
                        label: const Text('Lưu thời gian gửi'),
                      ),
                  ],
                ),
              ],
            ),
          ),
        ],
      ],
    );
  }
}

class _RewardListTile extends StatelessWidget {
  const _RewardListTile({required this.reward, required this.onEdit});

  final Reward reward;
  final VoidCallback onEdit;

  @override
  Widget build(BuildContext context) {
    final details = <String>[
      'Loại quà: ${rewardTypeLabel(reward.type)}',
      'Giá trị: ${rewardValueLabel(reward)}',
      if (reward.quantityLimit != null) 'Số lượng: ${reward.quantityLimit}',
      if (reward.expiresAt != null) 'Hạn dùng: ${_formatDate(reward.expiresAt!)}',
      if (reward.conditions != null && reward.conditions!.trim().isNotEmpty)
        'Điều kiện: ${reward.conditions!.trim()}',
      // SCRUM-167 (E19.2): hiển thị giới hạn tần suất nhận voucher theo SĐT.
      'Giới hạn nhận: tối đa ${reward.maxClaimsPerPhone} lần/SĐT trong ${reward.claimWindowDays} ngày',
    ];
    return ListTile(
      contentPadding: EdgeInsets.zero,
      title: Text(reward.name),
      subtitle: Text(details.join(' · ')),
      trailing: IconButton(
        tooltip: 'Chỉnh sửa quà',
        onPressed: onEdit,
        icon: const Icon(Icons.edit_outlined),
      ),
    );
  }

  static String _formatDate(String value) {
    final date = DateTime.tryParse(value)?.toLocal();
    if (date == null) return value;
    return '${date.day.toString().padLeft(2, '0')}/${date.month.toString().padLeft(2, '0')}/${date.year}';
  }
}

class _RewardFormDialog extends StatefulWidget {
  const _RewardFormDialog({required this.api, required this.businessId, this.reward});

  final RewardApi api;
  final String businessId;
  final Reward? reward;

  @override
  State<_RewardFormDialog> createState() => _RewardFormDialogState();
}

class _RewardFormDialogState extends State<_RewardFormDialog> {
  final _formKey = GlobalKey<FormState>();
  late final _nameController = TextEditingController(text: widget.reward?.name ?? '');
  String? _selectedType;
  late final _valueController = TextEditingController(text: widget.reward?.value.toString() ?? '');
  late final _quantityController = TextEditingController(text: widget.reward?.quantityLimit?.toString() ?? '');
  late final _conditionsController = TextEditingController(text: widget.reward?.conditions ?? '');
  // SCRUM-167 (E19.2): giới hạn tần suất nhận voucher theo SĐT.
  late final _maxClaimsController =
      TextEditingController(text: (widget.reward?.maxClaimsPerPhone ?? 1).toString());
  late final _claimWindowController =
      TextEditingController(text: (widget.reward?.claimWindowDays ?? 30).toString());
  DateTime? _expiresAt;
  bool _saving = false;
  String? _error;

  @override
  void initState() {
    super.initState();
    final existingType = widget.reward?.type;
    _selectedType = existingType == null
        ? 'DISCOUNT_PERCENT'
        : rewardTypeOptions.any((option) => option.$1 == existingType)
            ? existingType
            : null;
    final value = widget.reward?.expiresAt;
    if (value != null) _expiresAt = DateTime.tryParse(value)?.toLocal();
  }

  @override
  void dispose() {
    _nameController.dispose();
    _valueController.dispose();
    _quantityController.dispose();
    _conditionsController.dispose();
    _maxClaimsController.dispose();
    _claimWindowController.dispose();
    super.dispose();
  }

  Future<void> _pickExpiryDate() async {
    final now = DateTime.now();
    final today = DateTime(now.year, now.month, now.day);
    final selected = await showDatePicker(
      context: context,
      initialDate: _expiresAt != null && !_expiresAt!.isBefore(today) ? _expiresAt! : today,
      firstDate: today,
      lastDate: DateTime(2100),
    );
    if (selected != null && mounted) {
      setState(() => _expiresAt = DateTime(selected.year, selected.month, selected.day, 23, 59, 59));
    }
  }

  Future<void> _save() async {
    if (!_formKey.currentState!.validate()) return;
    final quantityText = _quantityController.text.trim();
    final input = RewardInput(
      name: _nameController.text.trim(),
      type: _selectedType!,
      value: int.parse(_valueController.text.trim()),
      quantityLimit: quantityText.isEmpty ? null : int.parse(quantityText),
      expiresAt: _expiresAt?.toUtc().toIso8601String(),
      conditions: _conditionsController.text.trim().isEmpty ? null : _conditionsController.text.trim(),
      pointsCost: 0,
      maxClaimsPerPhone: int.parse(_maxClaimsController.text.trim()),
      claimWindowDays: int.parse(_claimWindowController.text.trim()),
    );
    setState(() {
      _saving = true;
      _error = null;
    });
    try {
      final reward = widget.reward == null
          ? await widget.api.create(widget.businessId, input)
          : await widget.api.update(widget.businessId, widget.reward!.id, input);
      if (mounted) Navigator.of(context).pop(reward);
    } catch (_) {
      if (mounted) setState(() => _error = 'Không thể lưu quà tri ân. Vui lòng kiểm tra lại thông tin và thử lại.');
    } finally {
      if (mounted) setState(() => _saving = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final editing = widget.reward != null;
    return AlertDialog(
      title: Text(editing ? 'Chỉnh sửa quà tri ân' : 'Thêm quà tri ân'),
      content: SizedBox(
        width: 440,
        child: SingleChildScrollView(
          child: Form(
            key: _formKey,
            child: Column(
              mainAxisSize: MainAxisSize.min,
              children: [
                if (_error != null) ...[
                  NoticeBanner(message: _error!, type: NoticeType.error),
                  const SizedBox(height: AppSpace.lg),
                ],
                TextFormField(
                  controller: _nameController,
                  decoration: const InputDecoration(labelText: 'Tên quà'),
                  maxLength: 255,
                  textCapitalization: TextCapitalization.sentences,
                  validator: (value) => value == null || value.trim().isEmpty ? 'Vui lòng nhập tên quà.' : null,
                ),
                const SizedBox(height: AppSpace.md),
                DropdownButtonFormField<String>(
                  initialValue: _selectedType,
                  isExpanded: true,
                  decoration: const InputDecoration(labelText: 'Loại quà'),
                  items: [
                    for (final (value, label) in rewardTypeOptions)
                      DropdownMenuItem(value: value, child: Text(label)),
                  ],
                  onChanged: _saving ? null : (value) => setState(() => _selectedType = value),
                  validator: (value) => value == null ? 'Vui lòng chọn loại quà.' : null,
                ),
                const SizedBox(height: AppSpace.md),
                TextFormField(
                  controller: _valueController,
                  decoration: InputDecoration(labelText: _valueFieldLabel),
                  keyboardType: TextInputType.number,
                  validator: (value) {
                    final parsed = int.tryParse(value?.trim() ?? '');
                    if (parsed == null || parsed <= 0) return 'Giá trị phải là số nguyên lớn hơn 0.';
                    if (_selectedType == 'DISCOUNT_PERCENT' && parsed > 100) {
                      return 'Phần trăm giảm phải từ 1 đến 100.';
                    }
                    return null;
                  },
                ),
                const SizedBox(height: AppSpace.md),
                TextFormField(
                  controller: _quantityController,
                  decoration: const InputDecoration(labelText: 'Số lượng quà tối đa (không bắt buộc)'),
                  keyboardType: TextInputType.number,
                  validator: (value) {
                    final text = value?.trim() ?? '';
                    if (text.isEmpty) return null;
                    final parsed = int.tryParse(text);
                    return parsed == null || parsed < 1 ? 'Số lượng phải là số nguyên lớn hơn 0.' : null;
                  },
                ),
                const SizedBox(height: AppSpace.md),
                // SCRUM-167 (E19.2): giới hạn tần suất — mỗi SĐT nhận tối đa N voucher trong cửa sổ M ngày.
                TextFormField(
                  key: const Key('reward-max-claims-field'),
                  controller: _maxClaimsController,
                  decoration: const InputDecoration(
                    labelText: 'Số lần nhận tối đa / SĐT',
                    helperText: 'Một số điện thoại nhận tối đa số voucher này trong cửa sổ tính tần suất.',
                  ),
                  keyboardType: TextInputType.number,
                  validator: (value) {
                    final parsed = int.tryParse(value?.trim() ?? '');
                    return parsed == null || parsed < 1
                        ? 'Số lần nhận tối đa phải là số nguyên lớn hơn 0.'
                        : null;
                  },
                ),
                const SizedBox(height: AppSpace.md),
                TextFormField(
                  key: const Key('reward-claim-window-field'),
                  controller: _claimWindowController,
                  decoration: const InputDecoration(
                    labelText: 'Cửa sổ tính tần suất (ngày)',
                    helperText: 'Giới hạn được tính lại sau số ngày này kể từ lần nhận gần nhất trong cửa sổ.',
                  ),
                  keyboardType: TextInputType.number,
                  validator: (value) {
                    final parsed = int.tryParse(value?.trim() ?? '');
                    return parsed == null || parsed < 1
                        ? 'Cửa sổ tần suất phải là số nguyên lớn hơn 0 ngày.'
                        : null;
                  },
                ),
                const SizedBox(height: AppSpace.md),
                Align(
                  alignment: Alignment.centerLeft,
                  child: Wrap(
                    crossAxisAlignment: WrapCrossAlignment.center,
                    spacing: AppSpace.sm,
                    children: [
                      OutlinedButton.icon(
                        onPressed: _saving ? null : _pickExpiryDate,
                        icon: const Icon(Icons.calendar_today_outlined, size: 18),
                        label: Text(_expiresAt == null ? 'Chọn ngày hết hạn' : _formatDate(_expiresAt!)),
                      ),
                      if (_expiresAt != null)
                        IconButton(
                          tooltip: 'Bỏ ngày hết hạn',
                          onPressed: _saving ? null : () => setState(() => _expiresAt = null),
                          icon: const Icon(Icons.close),
                        ),
                    ],
                  ),
                ),
                const SizedBox(height: AppSpace.md),
                TextFormField(
                  controller: _conditionsController,
                  decoration: const InputDecoration(labelText: 'Điều kiện áp dụng (không bắt buộc)'),
                  maxLength: 2000,
                  minLines: 2,
                  maxLines: 4,
                ),
                const SizedBox(height: AppSpace.md),
                const Align(
                  alignment: Alignment.centerLeft,
                  child: Text('Ngày hết hạn được tính đến cuối ngày đã chọn.'),
                ),
              ],
            ),
          ),
        ),
      ),
      actions: [
        TextButton(onPressed: _saving ? null : () => Navigator.of(context).pop(), child: const Text('Hủy')),
        FilledButton(
          onPressed: _saving ? null : _save,
          child: _saving
              ? const SizedBox(width: 18, height: 18, child: CircularProgressIndicator(strokeWidth: 2))
              : Text(editing ? 'Lưu thay đổi' : 'Thêm quà'),
        ),
      ],
    );
  }

  static String _formatDate(DateTime date) =>
      '${date.day.toString().padLeft(2, '0')}/${date.month.toString().padLeft(2, '0')}/${date.year}';

  String get _valueFieldLabel => switch (_selectedType) {
        'DISCOUNT_PERCENT' => 'Phần trăm giảm (%)',
        'FREE_ITEM' || 'GIFT' => 'Số phần quà',
        'DISCOUNT_AMOUNT' => 'Số tiền giảm (đồng)',
        _ => 'Giá trị',
      };
}
