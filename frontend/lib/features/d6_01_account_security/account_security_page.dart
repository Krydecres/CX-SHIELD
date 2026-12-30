import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:qr_flutter/qr_flutter.dart';
import 'package:supabase_flutter/supabase_flutter.dart';

import '../../core/api/api_client.dart';
import '../../core/session/session_controller.dart';
import '../../core/theme/app_colors.dart';
import '../../core/validators/password_policy.dart';
import '../../core/widgets/admin_page.dart';
import '../../core/widgets/form_label.dart';
import '../../core/widgets/notice_banner.dart';
import '../d3_01_auth/auth_error_messages.dart';
import 'security_api.dart';
import 'security_models.dart';

String _formatDateTime(DateTime? dt) {
  if (dt == null) return '—';
  final local = dt.toLocal();
  final d = local.day.toString().padLeft(2, '0');
  final m = local.month.toString().padLeft(2, '0');
  final y = local.year.toString();
  final hh = local.hour.toString().padLeft(2, '0');
  final mm = local.minute.toString().padLeft(2, '0');
  return '$d/$m/$y $hh:$mm';
}

/// D6-01 / D6-02 / D6-03 · Bảo mật tài khoản, Đăng nhập doanh nghiệp & Phiên đăng nhập (EPIC 32).
class AccountSecurityPage extends StatefulWidget {
  const AccountSecurityPage({super.key, required this.session, this.api, this.auth, this.initialTab = 0});

  final SessionController session;
  final SecurityApi? api;
  final GoTrueClient? auth;
  final int initialTab;

  @override
  State<AccountSecurityPage> createState() => _AccountSecurityPageState();
}

class _AccountSecurityPageState extends State<AccountSecurityPage> with SingleTickerProviderStateMixin {
  late final TabController _tabs;
  late final SecurityApi _api = widget.api ?? SecurityApi(widget.session.api);
  GoTrueClient? get _auth {
    if (widget.auth != null) return widget.auth;
    try {
      return Supabase.instance.client.auth;
    } catch (_) {
      return null;
    }
  }

  bool _loading = true;
  bool _busy = false;
  String? _error;
  String? _info;

  /// Lỗi của riêng form đổi mật khẩu, hiển thị ngay trong thẻ thay vì đầu trang.
  String? _passwordError;

  TwoFactorStatus? _twoFactor;
  /// `factorId` chỉ có ở phiên Supabase cũ; phiên backend cấp thì không cần.
  ({String? factorId, String uri, String secret})? _pendingEnroll;
  List<String>? _freshRecoveryCodes;
  SsoDomainList? _ssoList;
  LoginSessionsData? _sessions;
  PasswordPolicy? _passwordPolicy;

  final _totpVerifyController = TextEditingController();
  final _currentPasswordController = TextEditingController();
  final _newPasswordController = TextEditingController();
  final _confirmPasswordController = TextEditingController();
  final _passwordFormKey = GlobalKey<FormState>();
  final _recoveryEmailController = TextEditingController();
  final _domainController = TextEditingController();

  bool get _isOwner => (widget.session.membership?.role ?? '').toUpperCase() == 'OWNER';
  String? get _businessId => widget.session.business?.id;

  @override
  void initState() {
    super.initState();
    _tabs = TabController(length: 3, vsync: this, initialIndex: widget.initialTab.clamp(0, 2));
    _recoveryEmailController.text = widget.session.me?.email ?? '';
    _loadAll();
  }

  @override
  void dispose() {
    _tabs.dispose();
    _totpVerifyController.dispose();
    _currentPasswordController.dispose();
    _newPasswordController.dispose();
    _confirmPasswordController.dispose();
    _recoveryEmailController.dispose();
    _domainController.dispose();
    super.dispose();
  }

  Future<void> _loadAll() async {
    setState(() {
      _loading = true;
      _error = null;
    });
    try {
      final twoFactorFuture = _api.getTwoFactorStatus();
      final sessionsFuture = _api.listSessions();
      final bizId = _businessId;
      final ssoFuture = bizId != null ? _api.listSsoDomains(bizId) : Future<SsoDomainList?>.value(null);
      final policyFuture = _api.getPasswordPolicy().then<PasswordPolicy?>((p) => p).catchError((_) => null);
      final results = await Future.wait<Object?>([
        twoFactorFuture,
        sessionsFuture,
        ssoFuture,
        policyFuture,
      ]);
      if (!mounted) return;
      setState(() {
        _twoFactor = results[0] as TwoFactorStatus;
        _sessions = results[1] as LoginSessionsData;
        _ssoList = results[2] as SsoDomainList?;
        _passwordPolicy = results[3] as PasswordPolicy?;
        _loading = false;
      });
    } catch (e) {
      if (!mounted) return;
      setState(() {
        _error = e.toString();
        _loading = false;
      });
    }
  }

  Future<void> _runAction(Future<void> Function() action) async {
    setState(() {
      _busy = true;
      _error = null;
      _info = null;
      _passwordError = null;
    });
    try {
      await action();
    } catch (e) {
      if (mounted) {
        setState(() => _error = e is AuthException ? authErrorMessage(e) : e.toString());
      }
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  // ---- D6-01: 2FA & Password & Recovery Email ----

  Future<void> _startEnroll2fa() async {
    final auth = _auth;
    if (widget.session.backendSession) {
      await _runAction(() async {
        final enrolled = await widget.session.backendAuth.enrollMfa();
        _showEnroll((factorId: null, uri: enrolled.uri, secret: enrolled.secret));
      });
      return;
    }
    if (auth == null) return;
    await _runAction(() async {
      final existing = await auth.mfa.listFactors();
      for (final f in existing.all.where((f) => f.factorType == FactorType.totp && f.status == FactorStatus.unverified)) {
        try {
          await auth.mfa.unenroll(f.id);
        } catch (_) {}
      }
      final enrolled = await auth.mfa.enroll(
        factorType: FactorType.totp,
        issuer: 'Review Funnel',
        friendlyName: 'Review Funnel Authenticator',
      );
      final totp = enrolled.totp;
      if (totp == null) return;
      _showEnroll((factorId: enrolled.id, uri: totp.uri, secret: totp.secret));
    });
  }

  void _showEnroll(({String? factorId, String uri, String secret}) enrolled) {
    if (!mounted) return;
    setState(() {
      _pendingEnroll = enrolled;
      _freshRecoveryCodes = null;
      _totpVerifyController.clear();
      _info = 'Quét mã QR bằng ứng dụng Authenticator rồi nhập mã 6 số để xác nhận bật.';
    });
  }

  Future<void> _confirmEnroll2fa() async {
    final auth = _auth;
    final enrolled = _pendingEnroll;
    final code = _totpVerifyController.text.trim();
    if (enrolled == null) return;
    if (code.length != 6) {
      setState(() => _error = 'Vui lòng nhập đủ 6 chữ số từ ứng dụng Authenticator.');
      return;
    }
    await _runAction(() async {
      final factorId = enrolled.factorId;
      if (factorId == null) {
        await widget.session.backendAuth.verifyMfa(code: code);
      } else {
        await auth!.mfa.challengeAndVerify(factorId: factorId, code: code);
      }
      final codes = await _api.enableTwoFactor();
      final status = await _api.getTwoFactorStatus();
      if (!mounted) return;
      setState(() {
        _pendingEnroll = null;
        _freshRecoveryCodes = codes;
        _twoFactor = status;
        _totpVerifyController.clear();
        _info = 'Đã bật xác thực hai lớp (2FA). Hãy lưu lại 8 mã dự phòng bên dưới (chỉ hiển thị một lần).';
      });
    });
  }

  /// Huỷ bước bật 2FA: gỡ luôn factor chưa xác minh để lần sau không bị trùng
  /// (Supabase giữ factor unverified nếu chỉ đóng hộp thoại) và xoá banner lỗi cũ.
  Future<void> _cancelEnroll2fa() async {
    final enrolled = _pendingEnroll;
    _totpVerifyController.clear();
    setState(() {
      _pendingEnroll = null;
      _error = null;
      _info = null;
    });
    final auth = _auth;
    final factorId = enrolled?.factorId;
    if (auth == null || factorId == null) return;
    try {
      await auth.mfa.unenroll(factorId);
    } catch (_) {
      // Factor có thể đã bị gỡ ở nơi khác; không chặn người dùng quay lại.
    }
  }

  Future<void> _regenerateRecoveryCodes() async {
    await _runAction(() async {
      final codes = await _api.regenerateRecoveryCodes();
      final status = await _api.getTwoFactorStatus();
      if (!mounted) return;
      setState(() {
        _freshRecoveryCodes = codes;
        _twoFactor = status;
        _info = 'Đã tạo lại bộ mã dự phòng mới. Các mã cũ không còn hiệu lực.';
      });
    });
  }

  Future<void> _disable2fa() async {
    final auth = _auth;
    await _runAction(() async {
      if (auth != null && !widget.session.backendSession) {
        final factors = await auth.mfa.listFactors();
        for (final f in factors.totp) {
          await auth.mfa.unenroll(f.id);
        }
      }
      final status = await _api.disableTwoFactor();
      if (!mounted) return;
      setState(() {
        _twoFactor = status;
        _pendingEnroll = null;
        _freshRecoveryCodes = null;
        _info = 'Đã tắt xác thực hai lớp.';
      });
    });
  }

  Future<void> _changePassword() async {
    if (!_passwordFormKey.currentState!.validate()) return;
    final auth = _auth;
    if (auth == null) return;
    final email = widget.session.me?.email ?? auth.currentUser?.email ?? '';
    if (email.isEmpty) {
      setState(() => _passwordError = 'Không xác định được email tài khoản để xác nhận mật khẩu hiện tại.');
      return;
    }
    // D6-01 / SCRUM-586: lỗi hiển thị ngay trong thẻ đổi mật khẩu, không đẩy lên đầu trang.
    setState(() {
      _busy = true;
      _passwordError = null;
      _error = null;
      _info = null;
    });
    try {
      // SCRUM-587: backend xác thực mật khẩu hiện tại, tự đặt mật khẩu mới rồi mới ghi
      // mốc chính sách — không còn gọi thẳng endpoint "đã đổi" để gia hạn chu kỳ.
      final policy = await _api.changePassword(
        currentPassword: _currentPasswordController.text,
        newPassword: _newPasswordController.text,
      );
      // Mật khẩu đổi thì cắt các phiên cũ; phiên hiện tại vẫn giữ nguyên.
      try {
        await _api.revokeOtherSessions();
      } catch (_) {
        // Không chặn đổi mật khẩu nếu bước thu hồi phiên lỗi.
      }
      await _api.registerCurrentSession();
      if (!mounted) return;
      _currentPasswordController.clear();
      _newPasswordController.clear();
      _confirmPasswordController.clear();
      setState(() {
        _passwordPolicy = policy;
        _info = 'Đã cập nhật mật khẩu mới và đăng xuất các thiết bị khác.';
      });
    } catch (e) {
      if (!mounted) return;
      setState(() => _passwordError = _message(e));
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  /// Câu lỗi thân thiện: ưu tiên thông báo backend, sau đó tới lỗi Supabase Auth.
  String _message(Object error) {
    if (error is ApiException) return error.message;
    if (error is AuthException) return authErrorMessage(error);
    return error.toString();
  }

  Future<void> _updateRecoveryEmail() async {
    final auth = _auth;
    final newEmail = _recoveryEmailController.text.trim();
    final err = validateEmail(newEmail);
    if (err != null) {
      setState(() => _error = err);
      return;
    }
    if (auth == null) return;
    await _runAction(() async {
      await auth.updateUser(UserAttributes(email: newEmail));
      if (!mounted) return;
      setState(() => _info = 'Đã gửi liên kết xác nhận thay đổi email tới $newEmail.');
    });
  }

  // ---- D6-02: Enterprise SSO Domain ----

  Future<void> _addDomain() async {
    final bizId = _businessId;
    final domain = _domainController.text.trim();
    if (bizId == null || domain.isEmpty) {
      setState(() => _error = 'Vui lòng nhập tên miền công ty (ví dụ: nhakhoa.vn).');
      return;
    }
    await _runAction(() async {
      await _api.addSsoDomain(bizId, domain);
      final updated = await _api.listSsoDomains(bizId);
      if (!mounted) return;
      _domainController.clear();
      setState(() {
        _ssoList = updated;
        _info = 'Đã thêm domain. Hãy thêm bản ghi DNS TXT rồi bấm "Xác minh DNS".';
      });
    });
  }

  Future<void> _verifyDomain(String policyId) async {
    final bizId = _businessId;
    if (bizId == null) return;
    await _runAction(() async {
      await _api.verifySsoDomain(bizId, policyId);
      final updated = await _api.listSsoDomains(bizId);
      if (!mounted) return;
      setState(() {
        _ssoList = updated;
        _info = 'Xác minh DNS domain thành công.';
      });
    });
  }

  Future<void> _deleteDomain(String policyId) async {
    final bizId = _businessId;
    if (bizId == null) return;
    await _runAction(() async {
      await _api.deleteSsoDomain(bizId, policyId);
      final updated = await _api.listSsoDomains(bizId);
      if (!mounted) return;
      setState(() {
        _ssoList = updated;
        _info = 'Đã xoá domain khỏi danh sách.';
      });
    });
  }

  Future<void> _toggleEnforceSso(bool value) async {
    final bizId = _businessId;
    if (bizId == null) return;
    await _runAction(() async {
      final updated = await _api.updateSsoEnforce(bizId, value);
      if (!mounted) return;
      setState(() {
        _ssoList = updated;
        _info = value
            ? 'Đã bật bắt buộc đăng nhập Google Workspace theo domain.'
            : 'Đã tắt chế độ bắt buộc Google SSO.';
      });
    });
  }

  // ---- D6-03: Sessions & Devices ----

  Future<void> _revokeSession(String sessionId) async {
    await _runAction(() async {
      await _api.revokeSession(sessionId);
      final sessions = await _api.listSessions();
      if (!mounted) return;
      setState(() {
        _sessions = sessions;
        _info = 'Đã thu hồi phiên đăng nhập từ xa.';
      });
    });
  }

  Future<void> _revokeOtherSessions() async {
    await _runAction(() async {
      try {
        await _auth?.signOut(scope: SignOutScope.others);
      } catch (_) {}
      try {
        await _api.revokeOtherSessions();
      } on ApiException catch (e) {
        // SCRUM-590: JWT thiếu claim session_id thì backend từ chối để không thu hồi nhầm
        // phiên đang dùng. Supabase đã đăng xuất các phiên khác ở trên nên vẫn coi là xong.
        if (e.code != 'MISSING_SESSION_ID') rethrow;
      }
      final sessions = await _api.listSessions();
      if (!mounted) return;
      setState(() {
        _sessions = sessions;
        _info = 'Đã đăng xuất khỏi tất cả các thiết bị khác.';
      });
    });
  }

  @override
  Widget build(BuildContext context) {
    final colors = context.colors;
    return AdminPage(
      title: 'Bảo mật & cài đặt tài khoản',
      subtitle: 'Quản lý xác thực hai lớp (2FA), đăng nhập doanh nghiệp Google OAuth và phiên thiết bị.',
      actions: OutlinedButton.icon(
        onPressed: _busy ? null : _loadAll,
        icon: const Icon(Icons.refresh_outlined, size: 18),
        label: const Text('Tải lại'),
      ),
      children: [
        if (_error != null) ...[
          NoticeBanner(message: _error!, type: NoticeType.error),
          const SizedBox(height: AppSpace.lg),
        ],
        if (_info != null) ...[
          NoticeBanner(message: _info!),
          const SizedBox(height: AppSpace.lg),
        ],
        TabBar(
          controller: _tabs,
          isScrollable: true,
          tabAlignment: TabAlignment.start,
          tabs: const [
            Tab(text: 'Bảo mật tài khoản (D6-01)'),
            Tab(text: 'Đăng nhập doanh nghiệp (D6-02)'),
            Tab(text: 'Phiên & thiết bị (D6-03)'),
          ],
        ),
        const SizedBox(height: AppSpace.xl),
        if (_loading)
          const Center(
            child: Padding(
              padding: EdgeInsets.all(AppSpace.xxl),
              child: CircularProgressIndicator(),
            ),
          )
        else
          AnimatedBuilder(
            animation: _tabs,
            builder: (context, _) => switch (_tabs.index) {
              0 => _buildSecurityTab(colors),
              1 => _buildSsoTab(colors),
              _ => _buildSessionsTab(colors),
            },
          ),
      ],
    );
  }

  Widget _buildSecurityTab(AppColors colors) {
    final enabled = _twoFactor?.enabled ?? false;
    final remaining = _twoFactor?.remainingRecoveryCodes ?? 0;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        SectionCard(
          title: 'Xác thực hai lớp (2FA)',
          subtitle: 'Dùng ứng dụng OTP (Google Authenticator, Microsoft Authenticator).',
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              Row(
                children: [
                  Chip(
                    label: Text(enabled ? '2FA đang bật' : 'Chưa bật 2FA'),
                    backgroundColor: enabled ? colors.successSoft : null,
                  ),
                  const SizedBox(width: AppSpace.md),
                  if (enabled)
                    Text('Còn $remaining mã dự phòng chưa dùng', style: Theme.of(context).textTheme.bodySmall),
                ],
              ),
              const SizedBox(height: AppSpace.lg),
              if (!enabled && _pendingEnroll == null) ...[
                const Text(
                  'Lưu ý: Sau khi xác nhận bật 2FA, các thiết bị khác có thể cần đăng nhập lại với mã OTP.',
                ),
                const SizedBox(height: AppSpace.lg),
                Align(
                  alignment: Alignment.centerLeft,
                  child: FilledButton.icon(
                    onPressed: _busy ? null : _startEnroll2fa,
                    icon: const Icon(Icons.security_outlined, size: 18),
                    label: const Text('Bật 2FA'),
                  ),
                ),
              ],
              if (_pendingEnroll != null) ...[
                Wrap(
                  spacing: AppSpace.xl,
                  runSpacing: AppSpace.lg,
                  crossAxisAlignment: WrapCrossAlignment.center,
                  children: [
                    Container(
                      padding: const EdgeInsets.all(AppSpace.md),
                      decoration: BoxDecoration(
                        color: Colors.white,
                        borderRadius: BorderRadius.circular(8),
                        border: Border.all(color: colors.border),
                      ),
                      child: QrImageView(data: _pendingEnroll!.uri, size: 170),
                    ),
                    ConstrainedBox(
                      constraints: const BoxConstraints(maxWidth: 360),
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.stretch,
                        children: [
                          const FormLabel('Khoá bí mật (nhập tay nếu không quét được QR)'),
                          SelectableText(
                            _pendingEnroll!.secret,
                            style: const TextStyle(fontFamily: 'monospace', fontWeight: FontWeight.w600),
                          ),
                          const SizedBox(height: AppSpace.md),
                          const FormLabel('Nhập mã 6 số'),
                          TextField(
                            controller: _totpVerifyController,
                            keyboardType: TextInputType.number,
                            maxLength: 6,
                            decoration: const InputDecoration(hintText: '123456', counterText: ''),
                          ),
                          const SizedBox(height: AppSpace.md),
                          Wrap(
                            spacing: AppSpace.md,
                            children: [
                              FilledButton(
                                onPressed: _busy ? null : _confirmEnroll2fa,
                                child: const Text('Xác nhận bật'),
                              ),
                              OutlinedButton(
                                onPressed: _busy ? null : _cancelEnroll2fa,
                                child: const Text('Huỷ'),
                              ),
                            ],
                          ),
                        ],
                      ),
                    ),
                  ],
                ),
              ],
              if (enabled) ...[
                Wrap(
                  spacing: AppSpace.md,
                  runSpacing: AppSpace.md,
                  children: [
                    OutlinedButton.icon(
                      onPressed: _busy ? null : _regenerateRecoveryCodes,
                      icon: const Icon(Icons.key_outlined, size: 18),
                      label: const Text('Tạo mã dự phòng mới'),
                    ),
                    OutlinedButton.icon(
                      onPressed: _busy ? null : _disable2fa,
                      icon: Icon(Icons.gpp_bad_outlined, size: 18, color: colors.error),
                      label: Text('Tắt 2FA', style: TextStyle(color: colors.error)),
                    ),
                  ],
                ),
              ],
              if (_freshRecoveryCodes != null) ...[
                const SizedBox(height: AppSpace.lg),
                Container(
                  padding: const EdgeInsets.all(AppSpace.lg),
                  decoration: BoxDecoration(
                    color: colors.secondarySoft,
                    borderRadius: BorderRadius.circular(8),
                    border: Border.all(color: colors.border),
                  ),
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.stretch,
                    children: [
                      const Text(
                        'Mã dự phòng một lần (hãy lưu lại ngay, mỗi mã chỉ dùng 1 lần):',
                        style: TextStyle(fontWeight: FontWeight.w600),
                      ),
                      const SizedBox(height: AppSpace.md),
                      Wrap(
                        spacing: AppSpace.md,
                        runSpacing: AppSpace.sm,
                        children: [
                          for (final code in _freshRecoveryCodes!)
                            Chip(
                              label: SelectableText(code, style: const TextStyle(fontFamily: 'monospace')),
                            ),
                        ],
                      ),
                      const SizedBox(height: AppSpace.md),
                      Align(
                        alignment: Alignment.centerLeft,
                        child: OutlinedButton.icon(
                          onPressed: () {
                            Clipboard.setData(ClipboardData(text: _freshRecoveryCodes!.join('\n')));
                            setState(() => _info = 'Đã sao chép toàn bộ mã dự phòng.');
                          },
                          icon: const Icon(Icons.copy_outlined, size: 16),
                          label: const Text('Sao chép mã dự phòng'),
                        ),
                      ),
                    ],
                  ),
                ),
              ],
            ],
          ),
        ),
        const SizedBox(height: AppSpace.xl),
        _passwordPolicyCard(colors),
        const SizedBox(height: AppSpace.xl),
        ResponsiveGrid(
          maxColumns: 2,
          minItemWidth: 340,
          children: [
            SectionCard(
              title: 'Đổi mật khẩu',
              subtitle: 'Tối thiểu 10 ký tự, có chữ hoa và chữ số.',
              child: Form(
                key: _passwordFormKey,
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.stretch,
                  children: [
                    if (_passwordError != null) ...[
                      NoticeBanner(message: _passwordError!, type: NoticeType.error),
                      const SizedBox(height: AppSpace.md),
                    ],
                    const FormLabel('Mật khẩu hiện tại'),
                    TextFormField(
                      controller: _currentPasswordController,
                      obscureText: true,
                      validator: (v) =>
                          (v == null || v.isEmpty) ? 'Nhập mật khẩu hiện tại để xác nhận.' : null,
                      decoration: const InputDecoration(hintText: '••••••••'),
                    ),
                    const SizedBox(height: AppSpace.md),
                    const FormLabel('Mật khẩu mới'),
                    TextFormField(
                      controller: _newPasswordController,
                      obscureText: true,
                      validator: validateNewPasswordStrong,
                      decoration: const InputDecoration(hintText: 'Tối thiểu 10 ký tự, có chữ hoa & số'),
                    ),
                    const SizedBox(height: AppSpace.md),
                    const FormLabel('Nhập lại mật khẩu mới'),
                    TextFormField(
                      controller: _confirmPasswordController,
                      obscureText: true,
                      validator: (v) => v != _newPasswordController.text ? 'Mật khẩu nhập lại không khớp.' : null,
                      decoration: const InputDecoration(hintText: '••••••••'),
                    ),
                    const SizedBox(height: AppSpace.lg),
                    Align(
                      alignment: Alignment.centerLeft,
                      child: FilledButton(
                        onPressed: _busy ? null : _changePassword,
                        child: const Text('Cập nhật mật khẩu'),
                      ),
                    ),
                  ],
                ),
              ),
            ),
            SectionCard(
              title: 'Email khôi phục',
              subtitle: 'Dùng để khôi phục tài khoản khi quên mật khẩu hoặc mất thiết bị 2FA.',
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [
                  const FormLabel('Email tài khoản'),
                  TextField(
                    controller: _recoveryEmailController,
                    keyboardType: TextInputType.emailAddress,
                    decoration: const InputDecoration(hintText: 'owner@nhakhoa.vn'),
                  ),
                  const SizedBox(height: AppSpace.lg),
                  Align(
                    alignment: Alignment.centerLeft,
                    child: OutlinedButton.icon(
                      onPressed: _busy ? null : _updateRecoveryEmail,
                      icon: const Icon(Icons.mark_email_read_outlined, size: 18),
                      label: const Text('Đổi email khôi phục'),
                    ),
                  ),
                ],
              ),
            ),
          ],
        ),
      ],
    );
  }

  Widget _passwordPolicyCard(AppColors colors) {
    final policy = _passwordPolicy;
    if (policy == null) {
      return const SizedBox.shrink();
    }
    final statusLabel = policy.expired
        ? 'Đã hết hạn đổi mật khẩu'
        : policy.warning
            ? 'Sắp đến hạn đổi mật khẩu'
            : 'Còn ${policy.daysRemaining} ngày';
    return SectionCard(
      title: 'Chu kỳ đổi mật khẩu',
      subtitle: 'Bắt buộc đổi mật khẩu định kỳ ${policy.maxAgeDays} ngày để bảo vệ trang quản trị.',
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Row(
            children: [
              Chip(
                label: Text(statusLabel),
                backgroundColor: policy.expired
                    ? colors.errorSoft
                    : policy.warning
                        ? colors.warningSoft
                        : colors.successSoft,
              ),
            ],
          ),
          const SizedBox(height: AppSpace.md),
          Text('Đổi gần nhất: ${_formatDateTime(policy.changedAt)}'),
          const SizedBox(height: AppSpace.xs),
          Text('Hạn tiếp theo: ${_formatDateTime(policy.expiresAt)}'),
          if (policy.expired) ...[
            const SizedBox(height: AppSpace.md),
            Text(
              'Mật khẩu đã quá hạn. Vui lòng đổi mật khẩu ngay bên dưới để tiếp tục bảo vệ tài khoản.',
              style: TextStyle(color: colors.error),
            ),
          ],
        ],
      ),
    );
  }

  Widget _buildSsoTab(AppColors colors) {
    final sso = _ssoList;
    final domains = sso?.domains ?? const <SsoDomainPolicy>[];
    final enforce = sso?.enforceSso ?? false;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        SectionCard(
          title: 'Google Workspace · Domain được phép đăng nhập',
          subtitle: 'Chỉ tài khoản Google có email thuộc các domain đã xác minh mới đăng nhập được khi bật bắt buộc.',
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              if (!_isOwner)
                const NoticeBanner(
                  message: 'Chỉ Chủ cơ sở (OWNER) mới có quyền thêm hoặc thay đổi chính sách domain.',
                ),
              if (_isOwner) ...[
                Row(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Expanded(
                      child: TextField(
                        controller: _domainController,
                        decoration: const InputDecoration(hintText: 'nhakhoa.vn'),
                      ),
                    ),
                    const SizedBox(width: AppSpace.md),
                    FilledButton.icon(
                      onPressed: _busy ? null : _addDomain,
                      icon: const Icon(Icons.add_outlined, size: 18),
                      label: const Text('Thêm domain'),
                    ),
                  ],
                ),
                const SizedBox(height: AppSpace.lg),
              ],
              if (domains.isEmpty)
                Text('Chưa cấu hình domain doanh nghiệp nào.', style: TextStyle(color: colors.textSecondary))
              else
                for (final item in domains) ...[
                  Container(
                    margin: const EdgeInsets.only(bottom: AppSpace.md),
                    padding: const EdgeInsets.all(AppSpace.lg),
                    decoration: BoxDecoration(
                      border: Border.all(color: colors.border),
                      borderRadius: BorderRadius.circular(8),
                    ),
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.stretch,
                      children: [
                        Row(
                          children: [
                            Expanded(
                              child: Text(item.allowedDomain, style: const TextStyle(fontWeight: FontWeight.w600)),
                            ),
                            Chip(
                              label: Text(item.isVerified ? 'Đã xác minh' : 'Chờ xác minh'),
                              backgroundColor: item.isVerified ? colors.successSoft : null,
                            ),
                            if (_isOwner) ...[
                              const SizedBox(width: AppSpace.sm),
                              if (!item.isVerified)
                                OutlinedButton(
                                  onPressed: _busy ? null : () => _verifyDomain(item.id),
                                  child: const Text('Xác minh DNS'),
                                ),
                              const SizedBox(width: AppSpace.sm),
                              TextButton(
                                onPressed: _busy ? null : () => _deleteDomain(item.id),
                                child: Text('Xoá', style: TextStyle(color: colors.error)),
                              ),
                            ],
                          ],
                        ),
                        if (!item.isVerified && item.verificationToken != null) ...[
                          const SizedBox(height: AppSpace.sm),
                          Text(
                            'Thêm bản ghi DNS TXT cho ${item.allowedDomain} với giá trị:',
                            style: Theme.of(context).textTheme.bodySmall,
                          ),
                          const SizedBox(height: AppSpace.xs),
                          SelectableText(
                            item.verificationToken!,
                            style: const TextStyle(fontFamily: 'monospace', fontSize: 13),
                          ),
                        ],
                      ],
                    ),
                  ),
                ],
              const Divider(height: AppSpace.xxl),
              SwitchListTile(
                contentPadding: EdgeInsets.zero,
                title: const Text('Bắt buộc dùng Google (chặn mật khẩu thường)'),
                subtitle: const Text(
                  'Bật chế độ này sẽ yêu cầu nhân sự dùng tài khoản Google thuộc domain công ty để đăng nhập.',
                ),
                value: enforce,
                onChanged: (_busy || !_isOwner) ? null : _toggleEnforceSso,
              ),
            ],
          ),
        ),
      ],
    );
  }

  Widget _buildSessionsTab(AppColors colors) {
    final data = _sessions;
    final active = data?.activeSessions ?? const <LoginSessionItem>[];
    final history = data?.recentHistory ?? const <LoginSessionItem>[];
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        if (data?.anomalyWarning != null) ...[
          NoticeBanner(message: data!.anomalyWarning!, type: NoticeType.error),
          const SizedBox(height: AppSpace.lg),
        ],
        SectionCard(
          title: 'Đang đăng nhập (${active.length})',
          subtitle: 'Thu hồi ngay quyền truy cập trên thiết bị lạ hoặc máy cũ của nhân viên đã nghỉ việc.',
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              Align(
                alignment: Alignment.centerRight,
                child: OutlinedButton.icon(
                  onPressed: (_busy || active.where((s) => !s.current).isEmpty) ? null : _revokeOtherSessions,
                  icon: const Icon(Icons.logout_outlined, size: 18),
                  label: const Text('Đăng xuất tất cả thiết bị khác'),
                ),
              ),
              const SizedBox(height: AppSpace.lg),
              if (active.isEmpty)
                Text('Chưa có phiên đăng nhập nào được ghi nhận.', style: TextStyle(color: colors.textSecondary))
              else
                for (final s in active)
                  ListTile(
                    contentPadding: EdgeInsets.zero,
                    leading: Icon(s.current ? Icons.computer_outlined : Icons.devices_outlined),
                    title: Row(
                      children: [
                        Text(s.deviceName, style: const TextStyle(fontWeight: FontWeight.w600)),
                        if (s.current) ...[
                          const SizedBox(width: AppSpace.sm),
                          const Chip(label: Text('Thiết bị này')),
                        ],
                      ],
                    ),
                    subtitle: Text(
                      'IP: ${s.ipAddress} · ${s.methodLabel} · Hoạt động: ${_formatDateTime(s.lastSeenAt)}',
                    ),
                    trailing: s.current
                        ? null
                        : OutlinedButton(
                            onPressed: _busy ? null : () => _revokeSession(s.id),
                            child: Text('Thu hồi', style: TextStyle(color: colors.error)),
                          ),
                  ),
            ],
          ),
        ),
        const SizedBox(height: AppSpace.xl),
        SectionCard(
          title: 'Lịch sử đăng nhập thành công (7 ngày)',
          child: history.isEmpty
              ? Text('Chưa có lịch sử đăng nhập trong 7 ngày qua.', style: TextStyle(color: colors.textSecondary))
              : Column(
                  children: [
                    for (final item in history)
                      ListTile(
                        contentPadding: EdgeInsets.zero,
                        title: Text('${item.deviceName} · ${item.methodLabel}'),
                        subtitle: Text('IP: ${item.ipAddress} · Lúc ${_formatDateTime(item.createdAt)}'),
                        trailing: item.isRevoked
                            ? const Chip(label: Text('Đã thu hồi'))
                            : const Chip(label: Text('Hoạt động')),
                      ),
                  ],
                ),
        ),
      ],
    );
  }
}
