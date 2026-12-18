import 'package:flutter/material.dart';

import '../../core/api/api_client.dart';
import '../../core/session/session_controller.dart';
import '../../core/widgets/admin_page.dart';
import '../../core/widgets/notice_banner.dart';
import 'ai_digest_api.dart';
import 'ai_digest_models.dart';

/// D5-04 · Bản tin AI định kỳ (E11.3): cấu hình tần suất / kênh / mục, tạo thử, gửi và xem các bản tin đã tạo.
class AiDigestPage extends StatefulWidget {
  const AiDigestPage({super.key, required this.session});

  final SessionController session;

  @override
  State<AiDigestPage> createState() => _AiDigestPageState();
}

class _AiDigestPageState extends State<AiDigestPage> {
  late final _api = AiDigestApi(widget.session.api);
  DigestSettings? _settings;
  List<Digest> _digests = const [];
  bool _enabled = false;
  String _frequency = 'WEEKLY';
  String _day = 'MON';
  final _time = TextEditingController(text: '08:00');
  final _emails = TextEditingController();
  Set<String> _channels = {'EMAIL'};
  Set<String> _sections = digestSections.keys.toSet();
  String? _error;
  String? _info;
  bool _busy = false;
  String? _loadedBusinessId;

  bool get _isOwner => widget.session.membership?.role == 'OWNER';

  @override
  void initState() {
    super.initState();
    widget.session.addListener(_onSessionChanged);
    _onSessionChanged();
  }

  @override
  void dispose() {
    _time.dispose();
    _emails.dispose();
    widget.session.removeListener(_onSessionChanged);
    super.dispose();
  }

  void _onSessionChanged() {
    final id = widget.session.business?.id;
    if (id != null && id != _loadedBusinessId && _isOwner) {
      _loadedBusinessId = id;
      _load();
    }
  }

  void _apply(DigestSettings s) {
    _settings = s;
    _enabled = s.enabled;
    _frequency = s.frequency;
    final (day, time) = s.dayAndTime;
    _day = day;
    _time.text = time;
    _channels = s.channels.toSet();
    _sections = s.sections.toSet();
    _emails.text = s.extraRecipients.join(', ');
  }

  Future<void> _load() async {
    final b = widget.session.business?.id;
    if (b == null) return;
    try {
      final results = await Future.wait([_api.settings(b), _api.list(b)]);
      if (!mounted) return;
      setState(() {
        _apply(results[0] as DigestSettings);
        _digests = results[1] as List<Digest>;
        _error = null;
      });
    } on ApiException catch (e) {
      if (mounted) setState(() => _error = e.message);
    }
  }

  Future<void> _run(Future<String> Function(String businessId) action) async {
    final b = widget.session.business?.id;
    if (b == null) return;
    setState(() {
      _busy = true;
      _error = null;
      _info = null;
    });
    try {
      final info = await action(b);
      if (mounted) setState(() => _info = info);
      final digests = await _api.list(b);
      if (mounted) setState(() => _digests = digests);
    } on ApiException catch (e) {
      if (mounted) setState(() => _error = e.message);
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  Future<void> _save() => _run((b) async {
        final saved = await _api.saveSettings(
          b,
          DigestSettings(
            enabled: _enabled,
            frequency: _frequency,
            sendDayTime: '$_day ${_time.text.trim()}',
            channels: digestChannels.keys.where(_channels.contains).toList(),
            sections: digestSections.keys.where(_sections.contains).toList(),
            extraRecipients:
                _emails.text.split(RegExp(r'[,;\s]+')).map((e) => e.trim()).where((e) => e.isNotEmpty).toList(),
          ),
        );
        if (mounted) setState(() => _apply(saved));
        return 'Đã lưu cấu hình bản tin.';
      });

  Future<void> _generate({required bool send}) => _run((b) async {
        final (digest, deliveries) = await _api.generate(b, send: send);
        return 'Đã tạo bản tin ${digest.period}.${send ? ' ${describeDeliveries(deliveries)}' : ''}';
      });

  Future<void> _send(Digest d) => _run((b) async {
        final (_, deliveries) = await _api.send(b, d.id);
        return 'Bản tin ${d.period}: ${describeDeliveries(deliveries)}';
      });

  @override
  Widget build(BuildContext context) {
    final s = _settings;
    return AdminPage(
      title: 'Bản tin AI định kỳ',
      subtitle: 'Tóm tắt điều hành hằng tuần / tháng gửi qua email, Telegram, Zalo',
      children: [
        if (!_isOwner)
          const NoticeBanner(type: NoticeType.warning, message: 'Chỉ Chủ cơ sở được cấu hình và xem bản tin AI.')
        else ...[
          if (_error != null) ...[
            NoticeBanner(type: NoticeType.error, message: _error!),
            const SizedBox(height: AppSpace.lg),
          ],
          if (_info != null) ...[
            NoticeBanner(type: NoticeType.success, message: _info!),
            const SizedBox(height: AppSpace.lg),
          ],
          if (_busy) const LinearProgressIndicator(minHeight: 2),
          if (s == null && _error == null)
            const Padding(padding: EdgeInsets.all(32), child: Center(child: CircularProgressIndicator()))
          else if (s != null) ...[
            if (!s.aiConfigured || !s.emailConfigured) ...[
              NoticeBanner(
                type: NoticeType.warning,
                message: [
                  if (!s.aiConfigured) 'Máy chủ chưa có khoá AI (ANTHROPIC_API_KEY) nên chưa tạo được bản tin.',
                  if (!s.emailConfigured) 'Chưa cấu hình máy chủ email (MAIL_HOST / MAIL_FROM) nên kênh Email sẽ báo lỗi.',
                ].join(' '),
              ),
              const SizedBox(height: AppSpace.lg),
            ],
            if (s.lastError != null) ...[
              NoticeBanner(type: NoticeType.error, message: 'Lần gửi tự động gần nhất lỗi: ${s.lastError}'),
              const SizedBox(height: AppSpace.lg),
            ],
            SectionCard(
              title: 'Cấu hình gửi',
              subtitle: s.lastSentPeriod == null ? 'Chưa gửi tự động lần nào' : 'Đã gửi tự động kỳ ${s.lastSentPeriod}',
              child: _buildForm(),
            ),
            const SizedBox(height: AppSpace.xl),
            Wrap(
              spacing: AppSpace.md,
              children: [
                OutlinedButton.icon(
                  key: const Key('digest-preview'),
                  onPressed: _busy ? null : () => _generate(send: false),
                  icon: const Icon(Icons.preview_outlined),
                  label: const Text('Tạo bản tin kỳ trước (xem trước)'),
                ),
                FilledButton.icon(
                  key: const Key('digest-send-now'),
                  onPressed: _busy ? null : () => _generate(send: true),
                  icon: const Icon(Icons.send_outlined),
                  label: const Text('Tạo và gửi ngay'),
                ),
              ],
            ),
            const SizedBox(height: AppSpace.xl),
            SectionCard(
              title: 'Bản tin đã tạo',
              child: _digests.isEmpty
                  ? const Text('Chưa có bản tin nào.')
                  : Column(
                      children: [
                        for (final d in _digests)
                          ExpansionTile(
                            tilePadding: EdgeInsets.zero,
                            title: Text('${d.period} · ${d.summary}'),
                            subtitle: Text(d.sentAt == null ? 'Chưa gửi' : 'Đã gửi'),
                            trailing: TextButton(
                              onPressed: _busy ? null : () => _send(d),
                              child: Text(d.sentAt == null ? 'Gửi' : 'Gửi lại'),
                            ),
                            children: [
                              Container(
                                width: double.infinity,
                                padding: const EdgeInsets.all(12),
                                color: Theme.of(context).colorScheme.surfaceContainerHighest,
                                child: SelectableText(d.text),
                              ),
                            ],
                          ),
                      ],
                    ),
            ),
          ],
        ],
      ],
    );
  }

  Widget _buildForm() {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        SwitchListTile(
          contentPadding: EdgeInsets.zero,
          value: _enabled,
          onChanged: (v) => setState(() => _enabled = v),
          title: const Text('Tự động gửi bản tin'),
        ),
        Wrap(
          spacing: AppSpace.lg,
          runSpacing: AppSpace.md,
          crossAxisAlignment: WrapCrossAlignment.center,
          children: [
            SegmentedButton<String>(
              segments: const [
                ButtonSegment(value: 'WEEKLY', label: Text('Hằng tuần')),
                ButtonSegment(value: 'MONTHLY', label: Text('Hằng tháng')),
              ],
              selected: {_frequency},
              onSelectionChanged: (v) => setState(() {
                _frequency = v.first;
                _day = _frequency == 'WEEKLY' ? 'MON' : '1';
              }),
            ),
            SizedBox(
              width: 170,
              child: DropdownButtonFormField<String>(
                key: ValueKey('day-$_frequency'),
                initialValue: _day,
                isExpanded: true,
                decoration: InputDecoration(labelText: _frequency == 'WEEKLY' ? 'Ngày trong tuần' : 'Ngày trong tháng'),
                items: _frequency == 'WEEKLY'
                    ? [for (final e in weekDays.entries) DropdownMenuItem(value: e.key, child: Text(e.value))]
                    : [for (var i = 1; i <= 28; i++) DropdownMenuItem(value: '$i', child: Text('Ngày $i'))],
                onChanged: (v) => setState(() => _day = v ?? _day),
              ),
            ),
            SizedBox(
              width: 110,
              child: TextField(
                key: const Key('digest-time'),
                controller: _time,
                decoration: const InputDecoration(labelText: 'Giờ gửi'),
              ),
            ),
          ],
        ),
        const SizedBox(height: AppSpace.lg),
        Text('Kênh gửi', style: Theme.of(context).textTheme.titleSmall),
        Wrap(
          spacing: AppSpace.md,
          children: [
            for (final e in digestChannels.entries)
              FilterChip(
                label: Text(e.value),
                selected: _channels.contains(e.key),
                onSelected: (v) => setState(() => v ? _channels.add(e.key) : _channels.remove(e.key)),
              ),
          ],
        ),
        const Text('Email gửi tới Chủ cơ sở và các email thêm; Telegram / Zalo gửi vào kênh đã bật ở màn Kênh cảnh báo.'),
        const SizedBox(height: AppSpace.md),
        TextField(
          key: const Key('digest-emails'),
          controller: _emails,
          decoration: const InputDecoration(labelText: 'Email nhận thêm (cách nhau dấu phẩy)'),
        ),
        const SizedBox(height: AppSpace.lg),
        Text('Mục trong bản tin', style: Theme.of(context).textTheme.titleSmall),
        Wrap(
          spacing: AppSpace.md,
          children: [
            for (final e in digestSections.entries)
              FilterChip(
                label: Text(e.value),
                selected: _sections.contains(e.key),
                onSelected: (v) => setState(() => v ? _sections.add(e.key) : _sections.remove(e.key)),
              ),
          ],
        ),
        const SizedBox(height: AppSpace.lg),
        Align(
          alignment: Alignment.centerLeft,
          child: FilledButton(
            key: const Key('digest-save'),
            onPressed: _busy ? null : _save,
            child: const Text('Lưu cấu hình'),
          ),
        ),
      ],
    );
  }
}
