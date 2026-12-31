import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

import '../../core/session/session_controller.dart';
import 'review_platforms_api.dart';
import 'review_platforms_models.dart';

class ReviewPlatformsPage extends StatefulWidget {
  const ReviewPlatformsPage({super.key, required this.session});

  final SessionController session;

  @override
  State<ReviewPlatformsPage> createState() => _ReviewPlatformsPageState();
}

class _ReviewPlatformsPageState extends State<ReviewPlatformsPage> {
  bool _loading = true;
  bool _saving = false;
  String? _error;
  String? _success;
  String? _branchId;

  final Map<String, bool> _activeMap = {};
  final Map<String, TextEditingController> _urlControllers = {};
  final Map<String, TextEditingController> _weightControllers = {};
  final Map<String, ReviewPlatformItem> _existingItems = {};
  PlatformDistributionSummary? _distribution;

  static const Map<String, Color> _platformColors = {
    'Google Maps': Color(0xFF2563EB),
    'TripAdvisor': Color(0xFF16A34A),
    'Fanpage': Color(0xFF7C3AED),
    'Bing Maps': Color(0xFFD97706),
    'Apple Maps': Color(0xFF0F766E),
  };

  @override
  void initState() {
    super.initState();
    for (final name in supportedReviewPlatforms) {
      _activeMap[name] = name == 'Google Maps';
      _urlControllers[name] = TextEditingController();
      _weightControllers[name] = TextEditingController(text: name == 'Google Maps' ? '100' : '0');
    }
    widget.session.addListener(_onSessionChanged);
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (mounted) _onSessionChanged();
    });
  }

  @override
  void dispose() {
    widget.session.removeListener(_onSessionChanged);
    for (final c in _urlControllers.values) {
      c.dispose();
    }
    for (final c in _weightControllers.values) {
      c.dispose();
    }
    super.dispose();
  }

  void _onSessionChanged() {
    final branches = widget.session.branches;
    final nextBranchId =
        widget.session.selectedBranch?.id ?? (branches.isNotEmpty ? branches.first.id : null);
    if (nextBranchId == null) {
      setState(() {
        _loading = false;
        _error = 'Chưa có chi nhánh nào được cấu hình.';
      });
      return;
    }
    if (nextBranchId != _branchId || (_existingItems.isEmpty && _loading)) {
      _branchId = nextBranchId;
      _loadData();
    }
  }

  Future<void> _loadData() async {
    final branchId = _branchId;
    if (branchId == null) {
      setState(() {
        _loading = false;
        _error = 'Chưa có chi nhánh nào được cấu hình.';
      });
      return;
    }

    setState(() {
      _loading = true;
      _error = null;
      _success = null;
    });

    try {
      final api = ReviewPlatformsApi(widget.session.api);
      final items = await api.load(branchId);
      PlatformDistributionSummary? distribution;
      try {
        distribution = await api.loadDistribution(branchId);
      } catch (_) {
        distribution = null;
      }
      if (!mounted || branchId != _branchId) return;

      setState(() {
        _existingItems.clear();
        _distribution = distribution;
        for (final name in supportedReviewPlatforms) {
          _activeMap[name] = false;
          _urlControllers[name]!.text = '';
          _weightControllers[name]!.text = '0';
        }
        for (final item in items) {
          final key = _matchSupportedName(item.platformName);
          if (key != null) {
            _existingItems[key] = item;
            _activeMap[key] = item.isActive;
            _urlControllers[key]!.text = item.reviewDirectUrl ?? '';
            _weightControllers[key]!.text = item.routingWeightPercent.toStringAsFixed(0);
          }
        }
        if (items.isEmpty) {
          _activeMap['Google Maps'] = true;
          _weightControllers['Google Maps']!.text = '100';
        }
        _loading = false;
      });
    } catch (e) {
      if (!mounted) return;
      setState(() {
        _loading = false;
        _error = 'Không thể tải cấu hình kênh đánh giá: $e';
      });
    }
  }

  String? _matchSupportedName(String name) {
    if (name.toUpperCase() == 'GOOGLE') return 'Google Maps';
    for (final supported in supportedReviewPlatforms) {
      if (supported.toLowerCase() == name.toLowerCase()) {
        return supported;
      }
    }
    return null;
  }

  double _totalActiveWeight() {
    double sum = 0;
    for (final name in supportedReviewPlatforms) {
      if (_activeMap[name] == true) {
        sum += double.tryParse(_weightControllers[name]?.text.trim() ?? '0') ?? 0;
      }
    }
    return sum;
  }

  /// SCRUM-302 (E21.2): chia đều 100% cho toàn bộ kênh đang bật (phần dư dồn vào kênh bật đầu tiên).
  void _applyEqualSplit() {
    final activeNames = supportedReviewPlatforms.where((n) => _activeMap[n] == true).toList();
    if (activeNames.isEmpty) return;
    final base = 100 ~/ activeNames.length;
    final remainder = 100 - (base * activeNames.length);
    setState(() {
      for (final name in supportedReviewPlatforms) {
        if (_activeMap[name] != true) {
          _weightControllers[name]!.text = '0';
        }
      }
      for (var i = 0; i < activeNames.length; i++) {
        final share = base + (i == 0 ? remainder : 0);
        _weightControllers[activeNames[i]]!.text = share.toString();
      }
      _error = null;
    });
  }

  /// SCRUM-302 (E21.2): mẫu chiến dịch 60/40 (ví dụ 60% Google Maps, 40% TripAdvisor).
  void _applyCampaign6040() {
    setState(() {
      final activeNames = supportedReviewPlatforms.where((n) => _activeMap[n] == true).toList();
      final List<String> targets;
      if (activeNames.length >= 2) {
        targets = activeNames.take(2).toList();
      } else {
        _activeMap['Google Maps'] = true;
        _activeMap['TripAdvisor'] = true;
        targets = const ['Google Maps', 'TripAdvisor'];
      }
      for (final name in supportedReviewPlatforms) {
        if (name == targets[0]) {
          _weightControllers[name]!.text = '60';
        } else if (name == targets[1]) {
          _weightControllers[name]!.text = '40';
        } else {
          _weightControllers[name]!.text = '0';
        }
      }
      _error = null;
    });
  }

  Future<void> _save() async {
    final branchId = _branchId;
    if (branchId == null) return;

    final total = _totalActiveWeight();
    final hasActive = _activeMap.values.any((v) => v);
    if (hasActive && (total - 100.0).abs() > 0.01) {
      setState(() {
        _error = 'Tổng tỷ lệ điều hướng của các kênh đang bật phải bằng 100% (hiện tại: ${total.toStringAsFixed(0)}%).';
        _success = null;
      });
      return;
    }

    final payload = <ReviewPlatformItem>[];
    for (final name in supportedReviewPlatforms) {
      final isActive = _activeMap[name] == true;
      final url = _urlControllers[name]!.text.trim();
      final weight = double.tryParse(_weightControllers[name]!.text.trim()) ?? 0;
      final existing = _existingItems[name];

      if (isActive && !_isValidHttpUrl(url)) {
        setState(() {
          _error = 'Kênh "$name" đang bật phải có URL đánh giá hợp lệ (bắt đầu bằng http:// hoặc https:// và có tên miền).';
          _success = null;
        });
        return;
      }

      if (existing != null || isActive || url.isNotEmpty) {
        payload.add(ReviewPlatformItem(
          id: existing?.id,
          platformName: name,
          googlePlaceId: existing?.googlePlaceId,
          reviewDirectUrl: url,
          placeName: existing?.placeName,
          placeAddress: existing?.placeAddress,
          routingWeightPercent: weight,
          isActive: isActive,
        ));
      }
    }

    setState(() {
      _saving = true;
      _error = null;
      _success = null;
    });

    try {
      final api = ReviewPlatformsApi(widget.session.api);
      final saved = await api.save(branchId, payload);
      PlatformDistributionSummary? distribution;
      try {
        distribution = await api.loadDistribution(branchId);
      } catch (_) {
        distribution = _distribution;
      }
      if (!mounted) return;
      setState(() {
        _saving = false;
        _distribution = distribution;
        _success = 'Đã lưu cấu hình kênh đánh giá đa nền tảng.';
        for (final item in saved) {
          final key = _matchSupportedName(item.platformName);
          if (key != null) {
            _existingItems[key] = item;
          }
        }
      });
    } catch (e) {
      if (!mounted) return;
      setState(() {
        _saving = false;
        _error = 'Lưu cấu hình thất bại: $e';
      });
    }
  }

  @override
  Widget build(BuildContext context) {
    final totalWeight = _totalActiveWeight();
    final isWeightValid = !_activeMap.values.any((v) => v) || (totalWeight - 100.0).abs() <= 0.01;

    return Scaffold(
      body: _loading
          ? const Center(child: CircularProgressIndicator())
          : SingleChildScrollView(
              padding: const EdgeInsets.all(24),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text('Kênh đánh giá đa nền tảng (D3-08)', style: Theme.of(context).textTheme.headlineSmall),
                  const SizedBox(height: 4),
                  Text(
                    'Chi nhánh đang cấu hình: ${widget.session.selectedBranch?.name ?? 'Mặc định'} · '
                    'Cấu hình các kênh điều hướng khách hàng đánh giá 4–5 sao và tỷ lệ phân bổ.',
                  ),
                  const SizedBox(height: 16),
                  if (_error != null)
                    Card(
                      color: Colors.red.shade50,
                      child: Padding(
                        padding: const EdgeInsets.all(12),
                        child: Text(_error!, style: TextStyle(color: Colors.red.shade800)),
                      ),
                    ),
                  if (_success != null)
                    Card(
                      color: Colors.green.shade50,
                      child: Padding(
                        padding: const EdgeInsets.all(12),
                        child: Text(_success!, style: TextStyle(color: Colors.green.shade800)),
                      ),
                    ),
                  const SizedBox(height: 12),
                  _buildRatioSummaryCard(context, totalWeight, isWeightValid),
                  const SizedBox(height: 12),
                  ...supportedReviewPlatforms.map((name) {
                    final active = _activeMap[name] == true;
                    final currentWeight = (double.tryParse(_weightControllers[name]?.text.trim() ?? '0') ?? 0)
                        .clamp(0.0, 100.0);
                    return Card(
                      margin: const EdgeInsets.only(bottom: 12),
                      child: Padding(
                        padding: const EdgeInsets.all(16),
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            Row(
                              children: [
                                Container(
                                  width: 10,
                                  height: 10,
                                  margin: const EdgeInsets.only(right: 8),
                                  decoration: BoxDecoration(
                                    color: _platformColors[name] ?? Colors.blueGrey,
                                    shape: BoxShape.circle,
                                  ),
                                ),
                                Expanded(
                                  child: Text(name, style: Theme.of(context).textTheme.titleMedium),
                                ),
                                Switch(
                                  value: active,
                                  onChanged: (val) => setState(() {
                                    _activeMap[name] = val;
                                    if (!val) {
                                      _weightControllers[name]!.text = '0';
                                    }
                                  }),
                                ),
                              ],
                            ),
                            const SizedBox(height: 8),
                            Row(
                              children: [
                                Expanded(
                                  flex: 3,
                                  child: TextField(
                                    controller: _urlControllers[name],
                                    enabled: active,
                                    decoration: InputDecoration(
                                      labelText: 'Đường dẫn đánh giá trực tiếp ($name)',
                                      hintText: 'https://...',
                                      border: const OutlineInputBorder(),
                                    ),
                                  ),
                                ),
                                const SizedBox(width: 12),
                                Expanded(
                                  flex: 1,
                                  child: TextField(
                                    controller: _weightControllers[name],
                                    enabled: active,
                                    keyboardType: TextInputType.number,
                                    inputFormatters: [FilteringTextInputFormatter.digitsOnly],
                                    onChanged: (_) => setState(() {}),
                                    decoration: const InputDecoration(
                                      labelText: 'Tỷ lệ (%)',
                                      border: OutlineInputBorder(),
                                    ),
                                  ),
                                ),
                              ],
                            ),
                            if (active) ...[
                              const SizedBox(height: 6),
                              Row(
                                children: [
                                  Text(
                                    'Phân bổ:',
                                    style: Theme.of(context).textTheme.bodySmall,
                                  ),
                                  Expanded(
                                    child: Slider(
                                      key: Key('platform-slider-$name'),
                                      value: currentWeight,
                                      min: 0,
                                      max: 100,
                                      divisions: 20,
                                      label: '${currentWeight.round()}%',
                                      onChanged: (val) => setState(() {
                                        _weightControllers[name]!.text = val.round().toString();
                                      }),
                                    ),
                                  ),
                                  SizedBox(
                                    width: 44,
                                    child: Text(
                                      '${currentWeight.round()}%',
                                      textAlign: TextAlign.right,
                                      style: const TextStyle(fontWeight: FontWeight.w600),
                                    ),
                                  ),
                                ],
                              ),
                            ],
                          ],
                        ),
                      ),
                    );
                  }),
                  const SizedBox(height: 8),
                  SizedBox(
                    width: double.infinity,
                    child: Wrap(
                      alignment: WrapAlignment.spaceBetween,
                      crossAxisAlignment: WrapCrossAlignment.center,
                      spacing: 12,
                      runSpacing: 8,
                      children: [
                        Text(
                          'Tổng tỷ lệ đang bật: ${totalWeight.toStringAsFixed(0)}% / 100%',
                          style: TextStyle(
                            fontWeight: FontWeight.bold,
                            color: isWeightValid ? Colors.green.shade700 : Colors.red.shade700,
                          ),
                        ),
                        FilledButton.icon(
                          onPressed: _saving ? null : _save,
                          icon: _saving
                              ? const SizedBox(width: 16, height: 16, child: CircularProgressIndicator(strokeWidth: 2))
                              : const Icon(Icons.save),
                          label: const Text('Lưu cấu hình'),
                        ),
                      ],
                    ),
                  ),
                  if (_distribution != null && _distribution!.items.isNotEmpty) ...[
                    const SizedBox(height: 20),
                    _buildDistributionCard(context, _distribution!),
                  ],
                ],
              ),
            ),
    );
  }

  Widget _buildRatioSummaryCard(BuildContext context, double totalWeight, bool isWeightValid) {
    final activeEntries = <MapEntry<String, int>>[];
    for (final name in supportedReviewPlatforms) {
      if (_activeMap[name] == true) {
        final w = (double.tryParse(_weightControllers[name]?.text.trim() ?? '0') ?? 0).round();
        if (w > 0) {
          activeEntries.add(MapEntry(name, w));
        }
      }
    }

    return Card(
      key: const Key('platform-ratio-summary-card'),
      child: Padding(
        padding: const EdgeInsets.all(16),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Wrap(
              spacing: 8,
              runSpacing: 8,
              crossAxisAlignment: WrapCrossAlignment.center,
              alignment: WrapAlignment.spaceBetween,
              children: [
                Text(
                  'Phân bổ lưu lượng đánh giá 4–5 sao',
                  style: Theme.of(context).textTheme.titleSmall,
                ),
                Wrap(
                  spacing: 8,
                  children: [
                    OutlinedButton.icon(
                      key: const Key('platform-preset-equal'),
                      onPressed: _applyEqualSplit,
                      icon: const Icon(Icons.balance_rounded, size: 16),
                      label: const Text('Chia đều %'),
                    ),
                    OutlinedButton.icon(
                      key: const Key('platform-preset-60-40'),
                      onPressed: _applyCampaign6040,
                      icon: const Icon(Icons.campaign_outlined, size: 16),
                      label: const Text('Mẫu 60/40'),
                    ),
                  ],
                ),
              ],
            ),
            const SizedBox(height: 12),
            ClipRRect(
              key: const Key('platform-ratio-bar'),
              borderRadius: BorderRadius.circular(8),
              child: SizedBox(
                height: 16,
                child: activeEntries.isEmpty
                    ? Container(color: Colors.grey.shade200)
                    : Row(
                        children: [
                          for (final entry in activeEntries)
                            Expanded(
                              flex: entry.value,
                              child: Container(
                                color: _platformColors[entry.key] ?? Colors.blueGrey,
                              ),
                            ),
                        ],
                      ),
              ),
            ),
            const SizedBox(height: 8),
            Wrap(
              spacing: 12,
              runSpacing: 6,
              children: [
                for (final entry in activeEntries)
                  Row(
                    mainAxisSize: MainAxisSize.min,
                    children: [
                      Container(
                        width: 10,
                        height: 10,
                        decoration: BoxDecoration(
                          color: _platformColors[entry.key] ?? Colors.blueGrey,
                          shape: BoxShape.circle,
                        ),
                      ),
                      const SizedBox(width: 4),
                      Text('${entry.key}: ${entry.value}%'),
                    ],
                  ),
                if (!isWeightValid)
                  Text(
                    '(Cần điều chỉnh về đúng 100%, hiện tại ${totalWeight.toStringAsFixed(0)}%)',
                    style: TextStyle(color: Colors.red.shade700, fontWeight: FontWeight.w600),
                  ),
              ],
            ),
          ],
        ),
      ),
    );
  }

  Widget _buildDistributionCard(BuildContext context, PlatformDistributionSummary summary) {
    return Card(
      key: const Key('platform-distribution-card'),
      child: Padding(
        padding: const EdgeInsets.all(16),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text(
              'Phân bổ thực tế vs cấu hình',
              style: Theme.of(context).textTheme.titleMedium,
            ),
            const SizedBox(height: 4),
            Text(
              'Tổng lượt phân luồng: ${summary.totalAssigned} · Lượt bấm chuyển hướng: ${summary.totalRedirectClicks}',
              style: Theme.of(context).textTheme.bodySmall,
            ),
            const SizedBox(height: 12),
            for (final item in summary.items)
              Padding(
                padding: const EdgeInsets.only(bottom: 8),
                child: Row(
                  children: [
                    Expanded(
                      flex: 2,
                      child: Text(
                        item.platformName,
                        style: const TextStyle(fontWeight: FontWeight.w600),
                      ),
                    ),
                    Expanded(
                      child: Text('Mục tiêu: ${item.configuredWeightPercent.toStringAsFixed(0)}%'),
                    ),
                    Expanded(
                      child: Text('Thực tế: ${item.actualSharePercent.toStringAsFixed(1)}%'),
                    ),
                    Expanded(
                      child: Text(
                        '${item.assignedCount} lượt (${item.redirectClickedCount} click)',
                        textAlign: TextAlign.right,
                      ),
                    ),
                  ],
                ),
              ),
          ],
        ),
      ),
    );
  }

  static bool _isValidHttpUrl(String raw) {
    final uri = Uri.tryParse(raw.trim());
    return uri != null &&
        (uri.scheme == 'http' || uri.scheme == 'https') &&
        uri.host.trim().isNotEmpty;
  }
}
