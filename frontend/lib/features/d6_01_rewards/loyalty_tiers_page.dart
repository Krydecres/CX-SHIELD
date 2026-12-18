import 'package:flutter/material.dart';

import '../../core/session/session_controller.dart';
import '../../core/widgets/admin_page.dart';

class LoyaltyTiersPage extends StatefulWidget {
  const LoyaltyTiersPage({super.key, required this.session});
  final SessionController session;

  @override
  State<LoyaltyTiersPage> createState() => _LoyaltyTiersPageState();
}

class _LoyaltyTiersPageState extends State<LoyaltyTiersPage> {
  List<Map<String, dynamic>> _tiers = const [];
  bool _loading = true;
  String? _error;

  String get _businessId => widget.session.business?.id ?? '';
  bool get _canEdit => widget.session.membership?.isOwner ?? false;

  @override
  void initState() {
    super.initState();
    _load();
  }

  Future<void> _load() async {
    if (_businessId.isEmpty) return;
    setState(() {
      _loading = true;
      _error = null;
    });
    try {
      final data = await widget.session.api.get(
        '/businesses/$_businessId/loyalty/tiers',
      ) as List<dynamic>;
      if (mounted) setState(() => _tiers = data.cast<Map<String, dynamic>>());
    } catch (e) {
      if (mounted) setState(() => _error = e.toString());
    } finally {
      if (mounted) setState(() => _loading = false);
    }
  }

  Future<void> _edit({Map<String, dynamic>? tier}) async {
    if (!_canEdit) return;
    final form = await showDialog<_TierForm>(
      context: context,
      builder: (_) => _TierDialog(tier: tier),
    );
    if (form == null || !mounted) return;
    try {
      final body = {
        'name': form.name,
        'minPoints': form.minPoints,
        'privileges': form.privileges,
        'status': form.active ? 'ACTIVE' : 'INACTIVE',
      };
      if (tier == null) {
        await widget.session.api.post(
          '/businesses/$_businessId/loyalty/tiers',
          body,
        );
      } else {
        await widget.session.api.put(
          '/businesses/$_businessId/loyalty/tiers/${tier['id']}',
          body,
        );
      }
      await _load();
    } catch (e) {
      if (mounted) setState(() => _error = e.toString());
    }
  }

  Future<void> _delete(Map<String, dynamic> tier) async {
    if (!_canEdit) return;
    final confirm = await showDialog<bool>(
      context: context,
      builder: (context) => AlertDialog(
        title: const Text('Xóa hạng thành viên?'),
        content: Text(
          'Xóa “${tier['name']}”? Thành viên đang ở hạng này sẽ được tính lại.',
        ),
        actions: [
          TextButton(
            onPressed: () => Navigator.pop(context, false),
            child: const Text('Hủy'),
          ),
          FilledButton(
            onPressed: () => Navigator.pop(context, true),
            child: const Text('Xóa'),
          ),
        ],
      ),
    );
    if (confirm != true) return;
    try {
      await widget.session.api.delete(
        '/businesses/$_businessId/loyalty/tiers/${tier['id']}',
      );
      await _load();
    } catch (e) {
      if (mounted) setState(() => _error = e.toString());
    }
  }

  @override
  Widget build(BuildContext context) => AdminPage(
    title: 'Hạng thành viên',
    subtitle: 'Thiết lập ngưỡng điểm, quyền lợi và trạng thái từng hạng.',
    actions: FilledButton.icon(
      onPressed: _canEdit ? () => _edit() : null,
      icon: const Icon(Icons.add),
      label: const Text('Thêm hạng'),
    ),
    children: [
      if (_error != null)
        Card(
          color: Theme.of(context).colorScheme.errorContainer,
          child: Padding(
            padding: const EdgeInsets.all(16),
            child: Text(_error!),
          ),
        ),
      if (!_canEdit)
        const Card(
          child: Padding(
            padding: EdgeInsets.all(16),
            child: Text('Chỉ Chủ cơ sở được quản lý hạng thành viên.'),
          ),
        ),
      if (_loading) const Center(child: CircularProgressIndicator()),
      if (!_loading && _tiers.isEmpty)
        const Card(
          child: Padding(
            padding: EdgeInsets.all(20),
            child: Text(
              'Chưa có hạng thành viên. Thêm hạng đầu tiên để bắt đầu.',
            ),
          ),
        ),
      ..._tiers.map(
        (tier) => Card(
          child: ListTile(
            leading: const Icon(Icons.workspace_premium_outlined),
            title: Text('${tier['name']} · ${tier['min_points']} điểm'),
            subtitle: Text(
              '${tier['privileges'] ?? 'Chưa cấu hình quyền lợi'} · ${tier['status'] == 'ACTIVE' ? 'Đang hoạt động' : 'Tạm dừng'}',
            ),
            trailing: _canEdit
                ? Wrap(
                    children: [
                      IconButton(
                        tooltip: 'Sửa',
                        onPressed: () => _edit(tier: tier),
                        icon: const Icon(Icons.edit_outlined),
                      ),
                      IconButton(
                        tooltip: 'Xóa',
                        onPressed: () => _delete(tier),
                        icon: const Icon(Icons.delete_outline),
                      ),
                    ],
                  )
                : null,
          ),
        ),
      ),
    ],
  );
}

class _TierForm {
  const _TierForm(this.name, this.minPoints, this.privileges, this.active);
  final String name;
  final int minPoints;
  final String privileges;
  final bool active;
}

class _TierDialog extends StatefulWidget {
  const _TierDialog({this.tier});
  final Map<String, dynamic>? tier;
  @override
  State<_TierDialog> createState() => _TierDialogState();
}

class _TierDialogState extends State<_TierDialog> {
  late final _name = TextEditingController(
    text: widget.tier?['name'] as String? ?? '',
  );
  late final _points = TextEditingController(
    text: '${widget.tier?['min_points'] ?? 0}',
  );
  late final _privileges = TextEditingController(
    text: widget.tier?['privileges'] as String? ?? '',
  );
  late bool _active = widget.tier?['status'] != 'INACTIVE';

  @override
  void dispose() {
    _name.dispose();
    _points.dispose();
    _privileges.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) => AlertDialog(
    title: Text(
      widget.tier == null ? 'Thêm hạng thành viên' : 'Sửa hạng thành viên',
    ),
    content: SingleChildScrollView(
      child: Column(
        mainAxisSize: MainAxisSize.min,
        children: [
          TextField(
            controller: _name,
            decoration: const InputDecoration(labelText: 'Tên hạng'),
          ),
          TextField(
            controller: _points,
            keyboardType: TextInputType.number,
            decoration: const InputDecoration(labelText: 'Điểm tối thiểu'),
          ),
          TextField(
            controller: _privileges,
            maxLines: 3,
            decoration: const InputDecoration(labelText: 'Quyền lợi'),
          ),
          SwitchListTile(
            title: const Text('Đang hoạt động'),
            value: _active,
            onChanged: (value) => setState(() => _active = value),
          ),
        ],
      ),
    ),
    actions: [
      TextButton(
        onPressed: () => Navigator.pop(context),
        child: const Text('Hủy'),
      ),
      FilledButton(
        onPressed: () {
          final points = int.tryParse(_points.text.trim());
          if (_name.text.trim().isEmpty || points == null || points < 0) return;
          Navigator.pop(
            context,
            _TierForm(
              _name.text.trim(),
              points,
              _privileges.text.trim(),
              _active,
            ),
          );
        },
        child: const Text('Lưu'),
      ),
    ],
  );
}
