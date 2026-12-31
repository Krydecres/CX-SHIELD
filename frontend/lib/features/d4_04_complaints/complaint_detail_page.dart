import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';
import 'package:url_launcher/url_launcher.dart';

import '../../core/api/api_client.dart';
import '../../core/session/session_controller.dart';
import '../../core/widgets/admin_page.dart';
import '../../core/widgets/notice_banner.dart';
import '../../core/widgets/voice_audio_player.dart';
import '../../core/widgets/voice_file_picker.dart';
import '../d6_01_rewards/reward_api.dart';
import '../d6_01_rewards/reward_models.dart';
import 'complaint_api.dart';
import 'complaint_models.dart';

/// D4-05 · Chi tiết, phân công và cập nhật tiến độ xử lý phản ánh.
class ComplaintDetailPage extends StatefulWidget {
  const ComplaintDetailPage({
    super.key,
    required this.session,
    required this.feedbackId,
    this.api,
    this.rewardApi,
    this.pickVoiceFile,
    this.openVoiceUrl,
  });

  final SessionController session;
  final String feedbackId;
  final ComplaintApi? api;
  final RewardApi? rewardApi;
  final Future<PickedVoiceFile?> Function()? pickVoiceFile;
  final Future<bool> Function(Uri uri)? openVoiceUrl;

  @override
  State<ComplaintDetailPage> createState() => _ComplaintDetailPageState();
}

class _ComplaintDetailPageState extends State<ComplaintDetailPage> {
  late final _api = widget.api ?? ComplaintApi(widget.session.api);
  late final _rewardApi = widget.rewardApi ?? RewardApi(widget.session.api);
  final _formKey = GlobalKey<FormState>();
  final _noteController = TextEditingController();
  String? _branchId;
  ComplaintItem? _item;
  List<ComplaintStaff> _staff = const [];
  // SCRUM-607: toàn bộ danh sách nhân sự (kể cả không đủ điều kiện phân công hiện tại)
  // để vẫn hiển thị đúng tên người phụ trách đang được giao.
  List<ComplaintStaff> _allStaff = const [];
  bool _staffLoadFailed = false;
  // SCRUM-606 (retest): gói voucher đền bù chọn từ danh sách rewards của doanh
  // nghiệp thay vì nhập tay UUID. null = không đền bù.
  List<Reward> _rewards = const [];
  bool _rewardsLoadFailed = false;
  String? _compensationRewardId;
  List<ComplaintLog> _logs = const [];
  String _status = 'NEW';

  /// Trạng thái đã lưu ở máy chủ, khác [_status] khi người dùng vừa chọn mà chưa bấm lưu.
  String? get _savedStatus => _item?.ticket?.status ?? _item?.status;
  String _priority = 'NORMAL';
  String? _assignedToUserId;
  bool _loading = true;
  bool _saving = false;
  bool _escalating = false;
  bool _voiceBusy = false;
  String? _error;
  String? _notice;
  // Audit: phân loại thông báo tường minh thay vì đoán tiền tố "Đã" (lỗi gateway
  // "Đã có lỗi xảy ra..." từng hiển thị thành banner thành công xanh).
  bool _noticeIsSuccess = false;
  bool _logsLoadFailed = false;

  bool get _canEdit => widget.session.membership?.canManageFunnel ?? false;

  /// SCRUM-606: Chủ cơ sở / Quản lý chi nhánh được duyệt hoàn tất khiếu nại.
  bool get _isManager {
    final role = widget.session.membership?.role;
    return role == 'OWNER' || role == 'BRANCH_MANAGER';
  }

  /// SCRUM-607: businessId suy từ membership; dự phòng theo chi nhánh đang chọn
  /// (selectedBranch luôn mang businessId) để dropdown nhân sự không bị trống
  /// khi membership chưa kịp tải.
  String? get _businessId =>
      widget.session.business?.id ?? widget.session.selectedBranch?.businessId;

  @override
  void initState() {
    super.initState();
    widget.session.addListener(_onSessionChanged);
    _branchId = widget.session.selectedBranch?.id;
    _load();
  }

  @override
  void dispose() {
    widget.session.removeListener(_onSessionChanged);
    _noteController.dispose();
    super.dispose();
  }

  void _onSessionChanged() {
    final branchId = widget.session.selectedBranch?.id;
    if (branchId != _branchId) {
      _branchId = branchId;
      _load();
    }
  }

  Future<void> _load() async {
    final branchId = _branchId;
    setState(() {
      _loading = true;
      _error = null;
    });
    if (branchId == null) {
      setState(() {
        _loading = false;
        _error = 'Chi nhánh chưa được chọn.';
      });
      return;
    }
    try {
      final item = await _api.get(branchId, widget.feedbackId);
      // Audit: danh sách nhân viên là dữ liệu bổ trợ — lỗi tải không được chặn nội dung chính.
      // SCRUM-607: nhưng phải báo rõ (cờ _staffLoadFailed + nút tải lại) thay vì
      // im lặng để ô "Người phụ trách" trống trơn.
      List<ComplaintStaff> staff = const [];
      var staffFailed = false;
      final businessId = _businessId;
      if (businessId != null) {
        try {
          staff = await _api.listStaff(businessId);
        } catch (_) {
          staff = const [];
          staffFailed = true;
        }
      } else {
        staffFailed = true;
      }
      // SCRUM-606 (retest): danh sách gói voucher đền bù — dữ liệu bổ trợ,
      // lỗi tải không chặn nội dung chính nhưng phải báo rõ + nút tải lại.
      List<Reward> rewards = const [];
      var rewardsFailed = false;
      if (businessId != null) {
        try {
          rewards = await _rewardApi.list(businessId);
        } catch (_) {
          rewards = const [];
          rewardsFailed = true;
        }
      } else {
        rewardsFailed = true;
      }
      // SCRUM-165 (E18.2): nhật ký tiến độ là phần bổ trợ — lỗi tải không được làm hỏng trang,
      // nhưng phải phân biệt với "chưa có hoạt động" (audit).
      List<ComplaintLog> logs = const [];
      var logsFailed = false;
      try {
        logs = await _api.logs(branchId, widget.feedbackId);
      } catch (_) {
        logs = const [];
        logsFailed = true;
      }
      if (!mounted || branchId != _branchId) return;
      final ticket = item.ticket;
      final eligibleStaff = _eligibleStaff(staff, branchId);
      setState(() {
        _item = item;
        _staff = eligibleStaff;
        _allStaff = staff;
        _staffLoadFailed = staffFailed;
        _rewards = rewards;
        _rewardsLoadFailed = rewardsFailed;
        _logs = logs;
        _logsLoadFailed = logsFailed;
        _status = ticket?.status ?? item.status;
        _priority = ticket?.priority ?? 'NORMAL';
        // SCRUM-607: giữ nguyên người phụ trách backend đã giao kể cả khi họ không
        // còn trong danh sách đủ điều kiện — dropdown sẽ hiển thị tên của họ
        // (xem mục nhân sự dự phòng trong build) thay vì trống về "Chưa phân công".
        _assignedToUserId = ticket?.assignedToUserId;
        _noteController.text = ticket?.resolutionNote ?? '';
        _compensationRewardId =
            ticket?.compensationRewardId ?? ticket?.compensationVoucherId;
        _loading = false;
      });
    } on ApiException catch (e) {
      // Audit: bỏ qua lỗi của lần tải cũ khi người dùng đã chuyển chi nhánh.
      if (!mounted || branchId != _branchId) return;
      setState(() {
        _error = e.message;
        _loading = false;
      });
    } catch (e) {
      if (!mounted || branchId != _branchId) return;
      setState(() {
        _error = 'Không thể tải chi tiết phản ánh: $e';
        _loading = false;
      });
    }
  }

  /// SCRUM-607: nhân sự đủ điều kiện phân công tại chi nhánh — đang hoạt động và
  /// là Chủ cơ sở (mọi chi nhánh) hoặc được phân quyền vào chi nhánh này.
  /// (Khớp điều kiện validateAssignee phía backend.)
  List<ComplaintStaff> _eligibleStaff(
    List<ComplaintStaff> all,
    String branchId,
  ) => all
      .where(
        (member) =>
            member.active &&
            (member.role == 'OWNER' || member.branchIds.contains(branchId)),
      )
      .toList();

  /// SCRUM-607: tải lại danh sách nhân sự khi lần tải đầu thất bại.
  Future<void> _reloadStaff() async {
    final businessId = _businessId;
    final branchId = _branchId;
    if (businessId == null || branchId == null) return;
    try {
      final staff = await _api.listStaff(businessId);
      if (!mounted) return;
      setState(() {
        _allStaff = staff;
        _staff = _eligibleStaff(staff, branchId);
        _staffLoadFailed = false;
      });
    } catch (_) {
      if (mounted) setState(() => _staffLoadFailed = true);
    }
  }

  /// SCRUM-606 (retest): tải lại danh sách voucher đền bù khi lần tải đầu thất bại.
  Future<void> _reloadRewards() async {
    final businessId = _businessId;
    if (businessId == null) return;
    try {
      final rewards = await _rewardApi.list(businessId);
      if (!mounted) return;
      setState(() {
        _rewards = rewards;
        _rewardsLoadFailed = false;
      });
    } catch (_) {
      if (mounted) setState(() => _rewardsLoadFailed = true);
    }
  }

  Future<void> _save({String? statusOverride}) async {
    // Audit HIGH: loại trừ lẫn nhau với Escalate — PUT dùng snapshot trước khi escalate
    // chạy sau POST sẽ âm thầm hoàn nguyên mức ưu tiên vừa tăng.
    if (_saving || _escalating) return;
    if (!_formKey.currentState!.validate() || _branchId == null) return;
    setState(() {
      _saving = true;
      _notice = null;
      _noticeIsSuccess = false;
    });
    try {
      final updated = await _api.updateTicket(
        _branchId!,
        widget.feedbackId,
        status: statusOverride ?? _status,
        priority: _priority,
        assignedToUserId: _assignedToUserId,
        resolutionNote: _noteController.text.trim().isEmpty
            ? null
            : _noteController.text.trim(),
        compensationVoucherId: _compensationRewardId,
      );
      if (mounted) {
        setState(() {
          _item = updated;
          final ticket = updated.ticket;
          if (ticket != null) {
            _status = ticket.status;
            _priority = ticket.priority;
            _compensationRewardId =
                ticket.compensationRewardId ?? _compensationRewardId;
          }
          _notice = 'Đã cập nhật tiến độ xử lý.';
          _noticeIsSuccess = true;
        });
      }
      await _refreshLogs();
    } on ApiException catch (e) {
      if (mounted) {
        setState(() {
          _notice = e.message;
          _noticeIsSuccess = false;
        });
      }
    } catch (e) {
      if (mounted) {
        setState(() {
          _notice = 'Không thể cập nhật phản ánh: $e';
          _noticeIsSuccess = false;
        });
      }
    } finally {
      if (mounted) setState(() => _saving = false);
    }
  }

  Future<void> _refreshLogs() async {
    final branchId = _branchId;
    if (branchId == null) return;
    try {
      final logs = await _api.logs(branchId, widget.feedbackId);
      if (mounted) {
        setState(() {
          _logs = logs;
          _logsLoadFailed = false;
        });
      }
    } catch (_) {
      if (mounted) setState(() => _logsLoadFailed = true);
    }
  }

  /// SCRUM-165 (E18.2): leo thang xử lý — backend tăng ưu tiên, ghi nhật ký và thông báo người phụ trách.
  Future<void> _escalate() async {
    final branchId = _branchId;
    if (branchId == null || _escalating || _saving) return;
    setState(() {
      _escalating = true;
      _notice = null;
      _noticeIsSuccess = false;
    });
    try {
      final updated = await _api.escalate(branchId, widget.feedbackId);
      if (!mounted) return;
      setState(() {
        _item = updated;
        final ticket = updated.ticket;
        if (ticket != null) {
          _status = ticket.status;
          _priority = ticket.priority;
        }
        _notice =
            'Đã leo thang xử lý. Mức ưu tiên mới: ${_priorityLabel(_priority)}.';
        _noticeIsSuccess = true;
      });
      await _refreshLogs();
    } on ApiException catch (e) {
      if (mounted) {
        setState(() {
          _notice = e.message;
          _noticeIsSuccess = false;
        });
      }
    } catch (e) {
      if (mounted) {
        setState(() {
          _notice = 'Không thể leo thang xử lý: $e';
          _noticeIsSuccess = false;
        });
      }
    } finally {
      if (mounted) setState(() => _escalating = false);
    }
  }

  /// SCRUM-301 (E20.3): Đính kèm / thay thế tệp âm thanh bằng chứng trong hồ sơ khiếu nại CRM.
  Future<void> _uploadVoiceAttachment() async {
    final branchId = _branchId;
    if (branchId == null || _voiceBusy || !_isManager) return;
    final picker = widget.pickVoiceFile ?? pickVoiceAudioFile;
    final picked = await picker();
    if (picked == null || !mounted) return;
    setState(() {
      _voiceBusy = true;
      _notice = null;
      _noticeIsSuccess = false;
    });
    try {
      final updated = await _api.attachVoice(
        branchId,
        widget.feedbackId,
        bytes: picked.bytes,
        fileName: picked.fileName,
        contentType: picked.contentType,
      );
      if (!mounted) return;
      setState(() {
        _item = updated;
        _notice = 'Đã lưu tệp âm thanh đính kèm vào hồ sơ khiếu nại.';
        _noticeIsSuccess = true;
      });
      await _refreshLogs();
    } on ApiException catch (e) {
      if (mounted) {
        setState(() {
          _notice = e.message;
          _noticeIsSuccess = false;
        });
      }
    } catch (e) {
      if (mounted) {
        setState(() {
          _notice = 'Không thể lưu tệp âm thanh: $e';
          _noticeIsSuccess = false;
        });
      }
    } finally {
      if (mounted) setState(() => _voiceBusy = false);
    }
  }

  /// SCRUM-301 (E20.3): Gỡ tệp âm thanh đính kèm khỏi hồ sơ khiếu nại CRM.
  Future<void> _removeVoiceAttachment() async {
    final branchId = _branchId;
    if (branchId == null || _voiceBusy || !_isManager) return;
    final confirmed = await showDialog<bool>(
      context: context,
      builder: (dialogContext) => AlertDialog(
        title: const Text('Gỡ tệp âm thanh?'),
        content: const Text(
          'Tệp âm thanh sẽ được gỡ khỏi hồ sơ khiếu nại này. Bạn có chắc chắn muốn tiếp tục?',
        ),
        actions: [
          TextButton(
            onPressed: () => Navigator.of(dialogContext).pop(false),
            child: const Text('Hủy'),
          ),
          FilledButton(
            key: const Key('complaint-voice-delete-confirm-button'),
            onPressed: () => Navigator.of(dialogContext).pop(true),
            child: const Text('Gỡ tệp'),
          ),
        ],
      ),
    );
    if (confirmed != true || !mounted) return;
    setState(() {
      _voiceBusy = true;
      _notice = null;
      _noticeIsSuccess = false;
    });
    try {
      final updated = await _api.removeVoice(branchId, widget.feedbackId);
      if (!mounted) return;
      setState(() {
        _item = updated;
        _notice = 'Đã gỡ tệp âm thanh khỏi hồ sơ khiếu nại.';
        _noticeIsSuccess = true;
      });
      await _refreshLogs();
    } on ApiException catch (e) {
      if (mounted) {
        setState(() {
          _notice = e.message;
          _noticeIsSuccess = false;
        });
      }
    } catch (e) {
      if (mounted) {
        setState(() {
          _notice = 'Không thể gỡ tệp âm thanh: $e';
          _noticeIsSuccess = false;
        });
      }
    } finally {
      if (mounted) setState(() => _voiceBusy = false);
    }
  }

  Future<void> _downloadVoiceAttachment(String voiceUrl) async {
    final resolved = resolveVoiceRecordUrl(voiceUrl);
    if (resolved.isEmpty) return;
    final uri = Uri.tryParse(resolved);
    if (uri == null) return;
    final launcher = widget.openVoiceUrl ??
        (u) => launchUrl(u, webOnlyWindowName: '_blank');
    await launcher(uri);
  }

  @override
  Widget build(BuildContext context) => AdminPage(
    title: 'Chi tiết khiếu nại',
    subtitle: 'D4-05 · Phân công, ghi chú xử lý và gắn voucher đền bù.',
    actions: TextButton.icon(
      // Audit: mở trực tiếp bằng deep-link (không có stack) thì về danh sách
      // thay vì maybePop() vô hiệu.
      onPressed: () {
        if (Navigator.of(context).canPop()) {
          Navigator.of(context).pop();
        } else {
          context.go('/complaints');
        }
      },
      icon: const Icon(Icons.arrow_back),
      label: const Text('Quay lại danh sách'),
    ),
    children: [
      if (!_canEdit)
        const NoticeBanner(
          message: 'Bạn chỉ có quyền xem. Chủ cơ sở hoặc Quản lý chi nhánh mới được cập nhật xử lý.',
          type: NoticeType.warning,
        ),
      if (_loading)
        const Padding(
          padding: EdgeInsets.all(40),
          child: Center(child: CircularProgressIndicator()),
        )
      else if (_error != null)
        NoticeBanner(
          message: _error!,
          type: NoticeType.error,
          action: TextButton(onPressed: _load, child: const Text('Tải lại')),
        )
      else if (_item != null) ...[
        _ComplaintSummary(
          item: _item!,
          canManageVoice: _isManager,
          voiceBusy: _voiceBusy,
          onUploadVoice: _uploadVoiceAttachment,
          onRemoveVoice: _removeVoiceAttachment,
          onDownloadVoice: _item!.hasVoiceRecording
              ? () => _downloadVoiceAttachment(_item!.voiceRecordUrl!)
              : null,
        ),
        const SizedBox(height: 16),
        Form(
          key: _formKey,
          child: Column(
            children: [
              DropdownButtonFormField<String>(
                key: ValueKey('status-$_branchId'),
                initialValue: _status,
                decoration: const InputDecoration(
                  labelText: 'Trạng thái xử lý',
                ),
                items: [
                  const DropdownMenuItem(value: 'NEW', child: Text('Mới')),
                  const DropdownMenuItem(
                    value: 'IN_PROGRESS',
                    child: Text('Đang xử lý'),
                  ),
                  // SCRUM-606: bước Quản lý duyệt trước khi hoàn tất/đóng.
                  const DropdownMenuItem(
                    value: 'PENDING_APPROVAL',
                    child: Text('Chờ quản lý duyệt'),
                  ),
                  // SCRUM-606: trạng thái hoàn tất chỉ quản lý (OWNER/BRANCH_MANAGER)
                  // mới chọn được — backend cũng chặn bằng MANAGER_APPROVAL_REQUIRED.
                  DropdownMenuItem(
                    value: 'RESOLVED',
                    enabled: _isManager,
                    child: Text(
                      'Đã giải quyết${_isManager ? '' : ' (chỉ quản lý duyệt)'}',
                    ),
                  ),
                  DropdownMenuItem(
                    value: 'CLOSED_WITH_NOTE',
                    enabled: _isManager,
                    child: Text(
                      'Đóng kèm ghi chú${_isManager ? '' : ' (chỉ quản lý duyệt)'}',
                    ),
                  ),
                ],
                onChanged: _canEdit
                    ? (value) => setState(() => _status = value ?? 'NEW')
                    : null,
              ),
              const SizedBox(height: 12),
              DropdownButtonFormField<String>(
                key: ValueKey('priority-$_branchId'),
                initialValue: _priority,
                decoration: const InputDecoration(labelText: 'Mức độ ưu tiên'),
                items: const [
                  DropdownMenuItem(value: 'LOW', child: Text('Thấp')),
                  DropdownMenuItem(value: 'NORMAL', child: Text('Bình thường')),
                  DropdownMenuItem(value: 'HIGH', child: Text('Cao')),
                  DropdownMenuItem(value: 'URGENT', child: Text('Khẩn cấp')),
                ],
                onChanged: _canEdit
                    ? (value) => setState(() => _priority = value ?? 'NORMAL')
                    : null,
              ),
              const SizedBox(height: 12),
              DropdownButtonFormField<String>(
                key: ValueKey('assignee-$_branchId'),
                initialValue: _assignedToUserId ?? '',
                decoration: InputDecoration(
                  labelText: 'Người phụ trách',
                  // SCRUM-607: phân biệt rõ "tải lỗi" / "thật sự chưa có nhân sự" /
                  // "chưa phân công" thay vì cùng một ô trống.
                  helperText: _staffLoadFailed
                      ? 'Không tải được danh sách nhân sự phụ trách.'
                      : (_staff.isEmpty && _assignedToUserId == null
                            ? 'Chưa có nhân sự phụ trách chi nhánh này.'
                            : null),
                ),
                items: [
                  const DropdownMenuItem(
                    value: '',
                    child: Text('Chưa phân công'),
                  ),
                  for (final member in _staff)
                    DropdownMenuItem(
                      value: member.userId,
                      child: Text(member.name),
                    ),
                  // SCRUM-607: người đang được giao nhưng không còn trong danh sách
                  // đủ điều kiện — vẫn hiển thị tên để không mất thông tin phụ trách.
                  if (_assignedToUserId != null &&
                      !_staff.any((m) => m.userId == _assignedToUserId))
                    DropdownMenuItem(
                      value: _assignedToUserId,
                      child: Text(
                        _allStaff
                                .where((m) => m.userId == _assignedToUserId)
                                .firstOrNull
                                ?.name ??
                            'Người phụ trách trước đây (không còn trong danh sách)',
                      ),
                    ),
                ],
                onChanged: _canEdit
                    ? (value) => setState(
                        () => _assignedToUserId = value == null || value.isEmpty
                            ? null
                            : value,
                      )
                    : null,
              ),
              if (_staffLoadFailed)
                Align(
                  alignment: Alignment.centerLeft,
                  child: TextButton.icon(
                    onPressed: _reloadStaff,
                    icon: const Icon(Icons.refresh, size: 18),
                    label: const Text('Tải lại danh sách nhân sự'),
                  ),
                ),
              const SizedBox(height: 12),
              TextFormField(
                controller: _noteController,
                enabled: _canEdit,
                maxLines: 4,
                maxLength: 2000,
                decoration: const InputDecoration(
                  labelText: 'Ghi chú / hướng xử lý',
                  alignLabelWithHint: true,
                ),
              ),
              const SizedBox(height: 12),
              DropdownButtonFormField<String>(
                key: ValueKey(
                  'compensation-voucher-$_branchId-$_compensationRewardId',
                ),
                initialValue: _compensationRewardId ?? '',
                decoration: InputDecoration(
                  labelText: 'Voucher đền bù (nếu có)',
                  helperText: _rewardsLoadFailed
                      ? 'Không tải được danh sách voucher đền bù.'
                      : (_rewards.isEmpty && _compensationRewardId == null
                            ? 'Doanh nghiệp chưa có gói voucher nào.'
                            : 'Voucher được phát hành và gửi khi quản lý duyệt hoàn tất.'),
                ),
                items: [
                  const DropdownMenuItem(
                    value: '',
                    child: Text('Không đền bù'),
                  ),
                  for (final reward in _rewards)
                    DropdownMenuItem(
                      value: reward.id,
                      child: Text(
                        '${reward.name} · ${rewardTypeLabel(reward.type)} · ${rewardValueLabel(reward)}',
                        overflow: TextOverflow.ellipsis,
                      ),
                    ),
                  // SCRUM-606 (retest): voucher đã gắn từ trước nhưng không còn
                  // trong danh sách rewards (đã xóa/đổi gói) — vẫn hiển thị để
                  // không mất lựa chọn cũ khi lưu.
                  if (_compensationRewardId != null &&
                      !_rewards.any((r) => r.id == _compensationRewardId))
                    DropdownMenuItem(
                      value: _compensationRewardId,
                      child: Text(
                        'Voucher đã lưu trước đây ($_compensationRewardId)',
                        overflow: TextOverflow.ellipsis,
                      ),
                    ),
                ],
                onChanged:
                    _canEdit && _item?.ticket?.compensationVoucherId == null
                    ? (value) => setState(
                        () => _compensationRewardId =
                            value == null || value.isEmpty ? null : value,
                      )
                    : null,
              ),
              if (_item?.ticket?.compensationVoucherCode case final code?) ...[
                const SizedBox(height: 8),
                SelectableText('Mã voucher đã phát hành: $code'),
              ],
              if (_item?.ticket?.compensationDeliveryStatus
                  case final delivery?) ...[
                const SizedBox(height: 4),
                Text('Gửi voucher: ${_compensationStatusLabel(delivery)}'),
                if (_item?.ticket?.compensationDeliveryError case final error?)
                  Text(
                    error,
                    style: TextStyle(
                      color: Theme.of(context).colorScheme.error,
                    ),
                  ),
              ],
              if (_rewardsLoadFailed)
                Align(
                  alignment: Alignment.centerLeft,
                  child: TextButton.icon(
                    key: const Key('complaint-compensation-reload-button'),
                    onPressed: _reloadRewards,
                    icon: const Icon(Icons.refresh, size: 18),
                    label: const Text('Tải lại danh sách voucher'),
                  ),
                ),
              if (_notice != null) ...[
                const SizedBox(height: 12),
                NoticeBanner(
                  message: _notice!,
                  type: _noticeIsSuccess
                      ? NoticeType.success
                      : NoticeType.error,
                ),
              ],
              const SizedBox(height: 16),
              Align(
                alignment: Alignment.centerRight,
                child: Wrap(
                  spacing: 12,
                  runSpacing: 12,
                  children: [
                    if (_isManager &&
                        (_item?.ticket?.compensationDeliveryStatus ==
                                'FAILED' ||
                            _item?.ticket?.compensationDeliveryStatus ==
                                'BLOCKED_CONSENT' ||
                            _item?.ticket?.compensationDeliveryStatus ==
                                'BLOCKED_CONTACT'))
                      OutlinedButton.icon(
                        onPressed: _saving || _escalating
                            ? null
                            : () => _save(statusOverride: _status),
                        icon: const Icon(Icons.refresh),
                        label: const Text('Thử gửi lại voucher'),
                      ),
                    // SCRUM-606: gửi quản lý duyệt khi đang xử lý.
                    if (_canEdit && _status == 'IN_PROGRESS' && _savedStatus == 'IN_PROGRESS')
                      FilledButton.tonalIcon(
                        key: const Key('complaint-submit-approval-button'),
                        onPressed: _saving || _escalating
                            ? null
                            : () => _save(statusOverride: 'PENDING_APPROVAL'),
                        icon: const Icon(Icons.fact_check_outlined),
                        label: const Text('Gửi quản lý duyệt'),
                      ),
                    // SCRUM-606: quản lý duyệt hoàn tất / trả lại xử lý.
                    if (_isManager && _status == 'PENDING_APPROVAL') ...[
                      FilledButton.icon(
                        key: const Key('complaint-approve-button'),
                        onPressed: _saving || _escalating
                            ? null
                            : () => _save(statusOverride: 'RESOLVED'),
                        icon: const Icon(Icons.check_circle_outline),
                        label: const Text('Duyệt hoàn tất'),
                      ),
                      OutlinedButton.icon(
                        key: const Key('complaint-reject-approval-button'),
                        onPressed: _saving || _escalating
                            ? null
                            : () => _save(statusOverride: 'IN_PROGRESS'),
                        icon: const Icon(Icons.undo_outlined),
                        label: const Text('Trả lại xử lý'),
                      ),
                    ],
                    FilledButton.tonalIcon(
                      key: const Key('complaint-escalate-button'),
                      onPressed: !_canEdit || _saving || _escalating
                          ? null
                          : _escalate,
                      icon: _escalating
                          ? const SizedBox.square(
                              dimension: 18,
                              child: CircularProgressIndicator(strokeWidth: 2),
                            )
                          : const Icon(Icons.trending_up_outlined),
                      label: const Text('Leo thang xử lý (Escalate)'),
                    ),
                    FilledButton.icon(
                      onPressed: !_canEdit || _saving || _escalating
                          ? null
                          : _save,
                      icon: _saving
                          ? const SizedBox.square(
                              dimension: 18,
                              child: CircularProgressIndicator(strokeWidth: 2),
                            )
                          : const Icon(Icons.save_outlined),
                      label: const Text('Lưu xử lý'),
                    ),
                  ],
                ),
              ),
            ],
          ),
        ),
        const SizedBox(height: 16),
        _ComplaintLogsSection(logs: _logs, loadFailed: _logsLoadFailed),
      ],
    ],
  );
}

String _compensationStatusLabel(String status) => switch (status) {
  'PENDING_APPROVAL' => 'Chờ quản lý duyệt',
  'QUEUED' => 'Đang chờ gửi',
  'SENT' => 'Đã gửi',
  'FAILED' => 'Gửi thất bại',
  'BLOCKED_CONSENT' => 'Chưa có đồng ý nhận tin',
  'BLOCKED_CONTACT' => 'Thiếu thông tin liên hệ',
  'CANCELLED' => 'Đã hủy',
  _ => status,
};

class _ComplaintSummary extends StatelessWidget {
  const _ComplaintSummary({
    required this.item,
    this.canManageVoice = false,
    this.voiceBusy = false,
    this.onUploadVoice,
    this.onRemoveVoice,
    this.onDownloadVoice,
  });

  final ComplaintItem item;
  final bool canManageVoice;
  final bool voiceBusy;
  final VoidCallback? onUploadVoice;
  final VoidCallback? onRemoveVoice;
  final VoidCallback? onDownloadVoice;

  @override
  Widget build(BuildContext context) => Card(
    child: Padding(
      padding: const EdgeInsets.all(20),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(
            '${item.starRating} sao${item.urgentCallback ? ' · Gọi lại khẩn cấp' : ''}',
            style: Theme.of(context).textTheme.titleMedium,
          ),
          const SizedBox(height: 8),
          // SCRUM-165 (E18.2): badge quá SLA khi backend đánh dấu overdue.
          if (item.overdue) ...[
            Row(
              children: [
                Icon(
                  Icons.warning_amber_rounded,
                  size: 18,
                  color: Theme.of(context).colorScheme.error,
                ),
                const SizedBox(width: 6),
                Expanded(
                  child: Text(
                    'Quá SLA${item.slaDueAt == null ? '' : ' · hạn xử lý ${_formatDateTime(item.slaDueAt!)}'}',
                    style: TextStyle(
                      color: Theme.of(context).colorScheme.error,
                      fontWeight: FontWeight.w600,
                    ),
                  ),
                ),
              ],
            ),
            const SizedBox(height: 8),
          ],
          Text(
            // SCRUM-608: định dạng dd/MM/yyyy HH:mm thay vì chuỗi DateTime thô.
            'Thời gian: ${item.submittedAt == null ? 'Không rõ' : _formatDateTime(item.submittedAt!)}',
          ),
          Text('Vị trí: ${item.tableCode ?? 'Chưa ghi nhận'}'),
          Text('Số điện thoại: ${item.customerPhone ?? 'Chưa cung cấp'}'),
          const SizedBox(height: 12),
          Text('Nội dung', style: Theme.of(context).textTheme.titleSmall),
          Text(
            item.commentText?.isNotEmpty == true
                ? item.commentText!
                : 'Khách chưa nhập nội dung.',
          ),
          if (item.sttStatus?.isNotEmpty == true) ...[
            const SizedBox(height: 10),
            Wrap(
              spacing: 8,
              crossAxisAlignment: WrapCrossAlignment.center,
              children: [
                Text(
                  'Trạng thái STT:',
                  style: Theme.of(context).textTheme.bodySmall,
                ),
                // SCRUM-608: nhãn STT tiếng Việt thay vì enum thô.
                Chip(label: Text(_sttLabel(item.sttStatus!))),
              ],
            ),
          ],
          const SizedBox(height: 12),
          Container(
            key: const Key('complaint-voice-crm-section'),
            width: double.infinity,
            padding: const EdgeInsets.all(14),
            decoration: BoxDecoration(
              color: const Color(0xFFF8FAFC),
              borderRadius: BorderRadius.circular(12),
              border: Border.all(color: const Color(0xFFE2E8F0)),
            ),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Wrap(
                  spacing: 8,
                  runSpacing: 6,
                  crossAxisAlignment: WrapCrossAlignment.center,
                  children: [
                    const Icon(Icons.mic_rounded, size: 18, color: Color(0xFF2563EB)),
                    Text(
                      'Tệp âm thanh bằng chứng (CRM)',
                      style: Theme.of(context).textTheme.titleSmall,
                    ),
                    if (item.voiceDurationSeconds != null)
                      Chip(
                        key: const Key('complaint-voice-duration-chip'),
                        visualDensity: VisualDensity.compact,
                        label: Text(
                          'Thời lượng: ${_formatVoiceDuration(item.voiceDurationSeconds!)}',
                        ),
                      ),
                  ],
                ),
                const SizedBox(height: 8),
                if (item.hasVoiceRecording) ...[
                  Text(
                    'Ghi âm của khách',
                    style: Theme.of(context).textTheme.bodySmall,
                  ),
                  const SizedBox(height: 6),
                  VoiceAudioPlayer(
                    key: const Key('complaint-voice-player'),
                    url: resolveVoiceRecordUrl(item.voiceRecordUrl),
                  ),
                  const SizedBox(height: 10),
                  Wrap(
                    spacing: 8,
                    runSpacing: 8,
                    children: [
                      OutlinedButton.icon(
                        key: const Key('complaint-voice-download-button'),
                        onPressed: voiceBusy ? null : onDownloadVoice,
                        icon: const Icon(Icons.download_rounded, size: 18),
                        label: const Text('Tải tệp ghi âm'),
                      ),
                      if (canManageVoice) ...[
                        FilledButton.tonalIcon(
                          key: const Key('complaint-voice-upload-button'),
                          onPressed: voiceBusy ? null : onUploadVoice,
                          icon: voiceBusy
                              ? const SizedBox.square(
                                  dimension: 16,
                                  child: CircularProgressIndicator(strokeWidth: 2),
                                )
                              : const Icon(Icons.upload_file_rounded, size: 18),
                          label: const Text('Thay tệp ghi âm'),
                        ),
                        OutlinedButton.icon(
                          key: const Key('complaint-voice-delete-button'),
                          onPressed: voiceBusy ? null : onRemoveVoice,
                          icon: const Icon(Icons.delete_outline_rounded, size: 18),
                          label: const Text('Gỡ tệp ghi âm'),
                        ),
                      ],
                    ],
                  ),
                ] else ...[
                  Text(
                    'Chưa có tệp âm thanh đính kèm trong hồ sơ khiếu nại này.',
                    style: Theme.of(context).textTheme.bodySmall,
                  ),
                  if (canManageVoice) ...[
                    const SizedBox(height: 8),
                    FilledButton.tonalIcon(
                      key: const Key('complaint-voice-upload-button'),
                      onPressed: voiceBusy ? null : onUploadVoice,
                      icon: voiceBusy
                          ? const SizedBox.square(
                              dimension: 16,
                              child: CircularProgressIndicator(strokeWidth: 2),
                            )
                          : const Icon(Icons.attach_file_rounded, size: 18),
                      label: const Text('Đính kèm tệp ghi âm'),
                    ),
                  ],
                ],
              ],
            ),
          ),
          if (item.transcriptText?.isNotEmpty == true) ...[
            const SizedBox(height: 12),
            Text(
              'Bản chuyển giọng nói thành chữ',
              style: Theme.of(context).textTheme.titleSmall,
            ),
            Text(item.transcriptText!),
          ],
        ],
      ),
    ),
  );
}

String _priorityLabel(String priority) => switch (priority) {
  'LOW' => 'Thấp',
  'HIGH' => 'Cao',
  'URGENT' => 'Khẩn cấp',
  _ => 'Bình thường',
};

/// SCRUM-608: nhãn tiếng Việt cho trạng thái xử lý (khớp dropdown ở trên).
String _statusLabel(String status) => switch (status) {
  'IN_PROGRESS' => 'Đang xử lý',
  'PENDING_APPROVAL' => 'Chờ quản lý duyệt',
  'RESOLVED' => 'Đã giải quyết',
  'CLOSED_WITH_NOTE' => 'Đóng kèm ghi chú',
  _ => 'Mới',
};

/// SCRUM-608: nhãn tiếng Việt cho trạng thái chuyển giọng nói (STT).
String _sttLabel(String status) => switch (status) {
  'PENDING' => 'Đang chờ chuyển giọng nói',
  'COMPLETED' => 'Đã chuyển giọng nói',
  'FAILED' => 'Lỗi chuyển giọng nói',
  'SKIPPED' => 'Đã bỏ qua chuyển giọng nói',
  'NONE' => 'Không có ghi âm',
  _ => status,
};

/// SCRUM-608: Việt hóa các dòng nhật ký cũ tiếng Anh đã lưu trong DB
/// (backend nay ghi tiếng Việt ngay từ nguồn). Chuỗi không khớp mẫu quen
/// thuộc được giữ nguyên để không mất thông tin.
String _localizeLogAction(String action) {
  final update = RegExp(
    r'^Ticket updated: status=([A-Z_]+), assignment=(set|cleared), '
    r'note=(updated|unchanged), compensation=(attached|cleared)$',
  ).firstMatch(action);
  if (update != null) {
    return 'Cập nhật xử lý: trạng thái ${_statusLabel(update.group(1)!)}'
        ', phân công ${update.group(2) == 'set' ? 'đã đặt' : 'đã gỡ'}'
        ', ghi chú ${update.group(3) == 'updated' ? 'đã cập nhật' : 'giữ nguyên'}'
        ', voucher đền bù ${update.group(4) == 'attached' ? 'đã gắn' : 'đã gỡ'}.';
  }
  final escalate = RegExp(
    r'^Escalated by .+: priority ([A-Z]+) -> ([A-Z]+), status ([A-Z_]+) -> ([A-Z_]+)$',
  ).firstMatch(action);
  if (escalate != null) {
    return 'Leo thang xử lý: mức ưu tiên '
        '${_priorityLabel(escalate.group(1)!)} -> ${_priorityLabel(escalate.group(2)!)}'
        ', trạng thái ${_statusLabel(escalate.group(3)!)} -> ${_statusLabel(escalate.group(4)!)}.';
  }
  return action;
}

String _formatDateTime(DateTime value) =>
    '${value.day.toString().padLeft(2, '0')}/${value.month.toString().padLeft(2, '0')}/${value.year} '
    '${value.hour.toString().padLeft(2, '0')}:${value.minute.toString().padLeft(2, '0')}';

String _formatVoiceDuration(int totalSeconds) {
  final safe = totalSeconds < 0 ? 0 : totalSeconds;
  final minutes = safe ~/ 60;
  final seconds = safe % 60;
  return '${minutes.toString().padLeft(2, '0')}:${seconds.toString().padLeft(2, '0')}';
}

/// SCRUM-165 (E18.2): dòng thời gian nhật ký tiến độ xử lý (ticket_logs) trên D4-05.
class _ComplaintLogsSection extends StatelessWidget {
  const _ComplaintLogsSection({required this.logs, required this.loadFailed});

  final List<ComplaintLog> logs;
  final bool loadFailed;

  @override
  Widget build(BuildContext context) => Card(
    child: Padding(
      padding: const EdgeInsets.all(20),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(
            'Nhật ký tiến độ xử lý',
            style: Theme.of(context).textTheme.titleSmall,
          ),
          const SizedBox(height: 12),
          if (logs.isEmpty)
            Text(
              loadFailed
                  ? 'Không tải được nhật ký tiến độ. Vui lòng tải lại trang.'
                  : 'Chưa có hoạt động xử lý nào được ghi lại.',
            )
          else ...[
            for (final entry in logs)
              Padding(
                padding: const EdgeInsets.only(bottom: 12),
                child: Row(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    const Padding(
                      padding: EdgeInsets.only(top: 6),
                      child: Icon(Icons.circle, size: 8),
                    ),
                    const SizedBox(width: 10),
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Text(
                            entry.actorLabel,
                            style: const TextStyle(fontWeight: FontWeight.w600),
                          ),
                          // SCRUM-608: Việt hóa nhật ký cũ (tiếng Anh) lưu trong DB.
                          Text(_localizeLogAction(entry.action)),
                          Text(
                            entry.createdAt == null
                                ? ''
                                : _formatDateTime(entry.createdAt!),
                            style: Theme.of(context).textTheme.bodySmall,
                          ),
                        ],
                      ),
                    ),
                  ],
                ),
              ),
          ],
        ],
      ),
    ),
  );
}
