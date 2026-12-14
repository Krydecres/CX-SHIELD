import 'package:flutter/foundation.dart';
import 'package:flutter/material.dart';
import 'package:google_sign_in/google_sign_in.dart';
import 'package:supabase_flutter/supabase_flutter.dart';

import '../../core/auth/backend_auth.dart';
import '../../core/session/session_controller.dart';
import '../../core/theme/app_colors.dart';
import '../../core/validators/password_policy.dart';
import '../../core/widgets/theme_mode_button.dart';
import '../../core/widgets/form_label.dart';
import '../../core/widgets/notice_banner.dart';
import '../d6_01_account_security/security_api.dart';
import 'auth_error_messages.dart';

/// D3-01 · Đăng ký / đăng nhập (E7.1).
class AuthPage extends StatefulWidget {
  const AuthPage({super.key, this.session, this.securityApi, this.backendAuth});

  final SessionController? session;
  final SecurityApi? securityApi;

  /// Đăng nhập email/mật khẩu qua backend; mặc định [BackendAuth.instance], test truyền bản giả.
  final BackendAuth? backendAuth;

  @override
  State<AuthPage> createState() => _AuthPageState();
}

class _AuthPageState extends State<AuthPage> {
  final _formKey = GlobalKey<FormState>();
  final _email = TextEditingController();
  final _password = TextEditingController();
  final _confirmPassword = TextEditingController();

  bool _isRegister = false;
  bool _obscure = true;
  bool _busy = false;
  String? _error;
  String? _info;

  /// Email vừa yêu cầu khôi phục, dùng cho hộp thoại nhập mã SMS.
  String? _recoveryEmail;

  GoTrueClient get _auth => Supabase.instance.client.auth;

  BackendAuth get _backend => widget.backendAuth ?? BackendAuth.instance;

  // Trên web quay lại đúng origin đang chạy (ví dụ http://localhost:3000) sau khi xác thực.
  //
  // Trên Android/iOS không có origin nào để quay về: nếu để null thì Supabase bỏ hẳn
  // tham số `redirect_to` và rơi về Site URL của project — mà Site URL đang là
  // http://localhost:3000, nên điện thoại mở trình duyệt tới localhost và báo
  // "từ chối kết nối". Phải dùng scheme riêng của app; scheme này cũng phải được
  // khai báo trong Authentication → URL Configuration → Redirect URLs của Supabase.
  //
  // KHÔNG dùng applicationId (com.cxshield.cx_shield) làm scheme: dấu gạch dưới
  // không hợp lệ trong scheme theo RFC 3986 nên Supabase từ chối với lỗi
  // "Please provide a valid URL". Android vẫn nhận nhưng dashboard thì không.
  static const mobileRedirectUrl = 'com.cxshield.app://login-callback';

  String? get _redirectUrl => kIsWeb ? Uri.base.origin : mobileRedirectUrl;

  @override
  void initState() {
    super.initState();
    _error = widget.session?.authBlockMessage;
    widget.session?.addListener(_onSessionChanged);
  }

  void _onSessionChanged() {
    final message = widget.session?.authBlockMessage;
    if (mounted && message != null && _error != message) {
      setState(() => _error = message);
    }
  }

  @override
  void dispose() {
    widget.session?.removeListener(_onSessionChanged);
    _email.dispose();
    _password.dispose();
    _confirmPassword.dispose();
    super.dispose();
  }

  Future<void> _run(Future<void> Function() action) async {
    setState(() {
      _busy = true;
      _error = null;
      _info = null;
    });
    try {
      await action();
    } catch (e) {
      if (mounted) setState(() => _error = authErrorMessage(e));
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  Future<void> _submit() async {
    if (!_formKey.currentState!.validate()) return;
    final email = _email.text.trim();
    if (!_isRegister && widget.securityApi != null) {
      try {
        final policy = await widget.securityApi!.checkDomainPolicy(email);
        if (policy.googleRequired && mounted) {
          setState(() => _error =
              'Cơ sở của bạn yêu cầu đăng nhập bằng Google Workspace. Vui lòng dùng nút "Tiếp tục với Google".');
          return;
        }
      } catch (_) {
        // Không chặn đăng nhập nếu endpoint chính sách tạm lỗi; backend vẫn kiểm tra lại.
      }
    }
    // Email/mật khẩu do backend tự xử lý (kiểm tra bằng JDBC, cấp JWT); đăng nhập xong
    // SessionController tự tải hồ sơ và router chuyển trang.
    await _run(() async {
      if (!_isRegister) {
        await _backend.login(email, _password.text);
        return;
      }
      await _backend.register(email, _password.text);
    });
  }

  Future<void> _signInWithGoogle() async {
    await _run(() async {
      final account = await GoogleSignIn(scopes: ['email', 'profile']).signIn();
      if (account == null) return;
      final auth = await account.authentication;
      if ((auth.idToken == null || auth.idToken!.isEmpty) &&
          (auth.accessToken == null || auth.accessToken!.isEmpty)) {
        throw Exception('Không lấy được Google token');
      }
      await BackendAuth.instance.loginWithGoogle(
        idToken: auth.idToken,
        accessToken: auth.accessToken,
      );
    });
  }

  Future<void> _forgotPassword() async {
    final error = validateEmail(_email.text);
    if (error != null) {
      setState(() {
        _info = null;
        _error = 'Nhập email của bạn vào ô Email rồi bấm "Quên mật khẩu?".';
      });
      return;
    }
    final email = _email.text.trim();
    final api = widget.securityApi;
    if (api != null) {
      await _run(() async {
        final channel = await api.requestRecovery(email);
        if (!mounted) return;
        // Backend luôn trả cùng một câu cho mọi email; luồng email của Supabase vẫn chạy
        // song song, còn SMS (nếu tài khoản có số điện thoại) là kênh phụ người dùng tự chọn.
        await _auth.resetPasswordForEmail(email, redirectTo: _redirectUrl);
        if (!mounted) return;
        setState(() {
          _recoveryEmail = email;
          _info = channel.message.isNotEmpty
              ? channel.message
              : 'Nếu tài khoản tồn tại, hướng dẫn khôi phục sẽ được gửi tới email đăng ký.';
        });
      });
      return;
    }
    await _run(() async {
      await _auth.resetPasswordForEmail(email, redirectTo: _redirectUrl);
      if (mounted) setState(() => _info = 'Đã gửi hướng dẫn đặt lại mật khẩu tới $email.');
    });
  }

  /// D6-01: người dùng có thể nhận mã 6 số qua SMS và tự mở ô nhập mã.
  Future<void> _openSmsRecovery() async {
    final api = widget.securityApi;
    final email = _recoveryEmail ?? _email.text.trim();
    if (api == null || email.isEmpty) return;
    final reset = await showDialog<bool>(
      context: context,
      builder: (_) => _SmsRecoveryDialog(email: email, api: api, maskedPhone: null),
    );
    if (reset == true && mounted) {
      setState(() => _info = 'Đã đặt lại mật khẩu. Hãy đăng nhập bằng mật khẩu mới.');
    }
  }

  void _toggleMode() {
    setState(() {
      _isRegister = !_isRegister;
      _error = null;
      _info = null;
      _confirmPassword.clear();
    });
    _formKey.currentState?.reset();
  }

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    return Scaffold(
      floatingActionButtonLocation: FloatingActionButtonLocation.endTop,
      floatingActionButton: const Padding(padding: EdgeInsets.only(top: 4), child: ThemeModeButton()),
      body: Center(
        child: SingleChildScrollView(
          padding: const EdgeInsets.all(24),
          child: ConstrainedBox(
            constraints: const BoxConstraints(maxWidth: 620),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                const _ProductMark(),
                const SizedBox(height: 20),
                Card(
                  child: Padding(
                    padding: const EdgeInsets.symmetric(horizontal: 48, vertical: 32),
                    child: Form(
                      key: _formKey,
                      child: AutofillGroup(
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.stretch,
                          children: [
                            Text(_isRegister ? 'Tạo tài khoản' : 'Chào mừng bạn', style: theme.textTheme.headlineSmall),
                            const SizedBox(height: 8),
                            Text(
                              'Tạo tài khoản hoặc đăng nhập để quản lý cơ sở.',
                              style: theme.textTheme.bodyMedium?.copyWith(color: context.colors.textSecondary),
                            ),
                            const SizedBox(height: 24),
                            OutlinedButton.icon(
                              onPressed: _busy ? null : _signInWithGoogle,
                              icon: const _GoogleMark(),
                              label: const Text('Tiếp tục với Google'),
                            ),
                            const SizedBox(height: 18),
                            const _OrDivider(),
                            const SizedBox(height: 18),
                            if (_error != null) ...[
                              NoticeBanner(message: _error!, type: NoticeType.error),
                              const SizedBox(height: 16),
                            ],
                            if (_info != null) ...[
                              NoticeBanner(message: _info!),
                              if (widget.securityApi != null)
                                Align(
                                  alignment: Alignment.centerLeft,
                                  child: TextButton(
                                    onPressed: _busy ? null : _openSmsRecovery,
                                    child: const Text('Tôi nhận được mã 6 số qua SMS'),
                                  ),
                                ),
                              const SizedBox(height: 16),
                            ],
                            const FormLabel('Email'),
                            TextFormField(
                              controller: _email,
                              keyboardType: TextInputType.emailAddress,
                              autofillHints: const [AutofillHints.email],
                              decoration: const InputDecoration(hintText: 'name@example.com'),
                              validator: validateEmail,
                              enabled: !_busy,
                            ),
                            const SizedBox(height: 16),
                            const FormLabel('Mật khẩu'),
                            TextFormField(
                              controller: _password,
                              obscureText: _obscure,
                              autofillHints: [_isRegister ? AutofillHints.newPassword : AutofillHints.password],
                              decoration: InputDecoration(
                                hintText: '••••••••',
                                suffixIcon: IconButton(
                                  tooltip: _obscure ? 'Hiện mật khẩu' : 'Ẩn mật khẩu',
                                  icon: Icon(_obscure ? Icons.visibility_outlined : Icons.visibility_off_outlined),
                                  onPressed: () => setState(() => _obscure = !_obscure),
                                ),
                              ),
                              validator: (v) => validatePassword(v, isRegister: _isRegister),
                              onFieldSubmitted: (_) => _isRegister ? null : _submit(),
                              enabled: !_busy,
                            ),
                            if (_isRegister) ...[
                              const SizedBox(height: 16),
                              const FormLabel('Nhập lại mật khẩu'),
                              TextFormField(
                                controller: _confirmPassword,
                                obscureText: _obscure,
                                decoration: const InputDecoration(hintText: '••••••••'),
                                validator: (v) => v != _password.text ? 'Mật khẩu nhập lại không khớp.' : null,
                                onFieldSubmitted: (_) => _submit(),
                                enabled: !_busy,
                              ),
                            ],
                            const SizedBox(height: 22),
                            FilledButton(
                              onPressed: _busy ? null : _submit,
                              child: _busy
                                  ? SizedBox.square(
                                      dimension: 18,
                                      child: CircularProgressIndicator(strokeWidth: 2, color: context.colors.onAccent),
                                    )
                                  : Text(_isRegister ? 'Đăng ký' : 'Đăng nhập'),
                            ),
                            const SizedBox(height: 14),
                            Wrap(
                              crossAxisAlignment: WrapCrossAlignment.center,
                              children: [
                                Text(_isRegister ? 'Đã có tài khoản?' : 'Chưa có tài khoản?'),
                                TextButton(
                                  onPressed: _busy ? null : _toggleMode,
                                  child: Text(_isRegister ? 'Đăng nhập' : 'Đăng ký'),
                                ),
                              ],
                            ),
                            if (!_isRegister)
                              Align(
                                alignment: Alignment.centerLeft,
                                child: TextButton(
                                  style: TextButton.styleFrom(padding: EdgeInsets.zero),
                                  onPressed: _busy ? null : _forgotPassword,
                                  child: const Text('Quên mật khẩu?'),
                                ),
                              ),
                          ],
                        ),
                      ),
                    ),
                  ),
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }
}

class _ProductMark extends StatelessWidget {
  const _ProductMark();

  @override
  Widget build(BuildContext context) {
    return Row(
      mainAxisAlignment: MainAxisAlignment.center,
      children: [
        Container(
          padding: const EdgeInsets.all(6),
          decoration: BoxDecoration(color: context.colors.sidebar, borderRadius: BorderRadius.circular(8)),
          child: Icon(Icons.shield_outlined, color: context.colors.onSidebar, size: 20),
        ),
        const SizedBox(width: 10),
        Text(
          'Review Funnel',
          style: TextStyle(fontSize: 18, fontWeight: FontWeight.w700, color: context.colors.secondary),
        ),
      ],
    );
  }
}

class _GoogleMark extends StatelessWidget {
  const _GoogleMark();

  @override
  Widget build(BuildContext context) {
    return Container(
      width: 20,
      height: 20,
      alignment: Alignment.center,
      decoration: BoxDecoration(shape: BoxShape.circle, border: Border.all(color: context.colors.border)),
      child: Text('G', style: TextStyle(fontSize: 12, fontWeight: FontWeight.w700, color: context.colors.secondary)),
    );
  }
}

class _OrDivider extends StatelessWidget {
  const _OrDivider();

  @override
  Widget build(BuildContext context) {
    return Row(
      children: [
        Expanded(child: Divider()),
        Padding(
          padding: EdgeInsets.symmetric(horizontal: 12),
          child: Text('hoặc', style: TextStyle(color: context.colors.textMuted)),
        ),
        Expanded(child: Divider()),
      ],
    );
  }
}

/// Hộp thoại nhập OTP SMS và mật khẩu mới (D6-01 — khôi phục tài khoản).
class _SmsRecoveryDialog extends StatefulWidget {
  const _SmsRecoveryDialog({required this.email, required this.api, this.maskedPhone});

  final String email;
  final SecurityApi api;
  final String? maskedPhone;

  @override
  State<_SmsRecoveryDialog> createState() => _SmsRecoveryDialogState();
}

class _SmsRecoveryDialogState extends State<_SmsRecoveryDialog> {
  final _code = TextEditingController();
  final _password = TextEditingController();
  final _confirm = TextEditingController();
  bool _busy = false;
  String? _error;

  @override
  void dispose() {
    _code.dispose();
    _password.dispose();
    _confirm.dispose();
    super.dispose();
  }

  Future<void> _submit() async {
    final password = _password.text;
    // SCRUM-587: khôi phục dùng đúng chính sách với form đổi mật khẩu.
    final weak = validateNewPasswordStrong(password);
    if (weak != null) {
      setState(() => _error = weak);
      return;
    }
    if (password != _confirm.text) {
      setState(() => _error = 'Mật khẩu nhập lại không khớp.');
      return;
    }
    setState(() {
      _busy = true;
      _error = null;
    });
    try {
      await widget.api.verifyRecovery(
        email: widget.email,
        code: _code.text.trim(),
        newPassword: password,
      );
      if (mounted) Navigator.of(context).pop(true);
    } catch (e) {
      if (mounted) setState(() => _error = e.toString());
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    return AlertDialog(
      title: const Text('Khôi phục bằng SMS'),
      content: SizedBox(
        width: 380,
        child: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Text('Nhập mã 6 số đã gửi tới ${widget.maskedPhone ?? 'số điện thoại đăng ký'} '
                'và đặt mật khẩu mới.'),
            const SizedBox(height: 12),
            TextField(
              controller: _code,
              keyboardType: TextInputType.number,
              maxLength: 6,
              decoration: const InputDecoration(labelText: 'Mã OTP', counterText: ''),
            ),
            const SizedBox(height: 8),
            TextField(
              controller: _password,
              obscureText: true,
              decoration: const InputDecoration(labelText: 'Mật khẩu mới'),
            ),
            const SizedBox(height: 8),
            TextField(
              controller: _confirm,
              obscureText: true,
              decoration: const InputDecoration(labelText: 'Nhập lại mật khẩu mới'),
            ),
            if (_error != null) ...[
              const SizedBox(height: 12),
              Text(_error!, style: TextStyle(color: context.colors.error)),
            ],
          ],
        ),
      ),
      actions: [
        TextButton(
          onPressed: _busy ? null : () => Navigator.of(context).pop(false),
          child: const Text('Huỷ'),
        ),
        FilledButton(
          onPressed: _busy ? null : _submit,
          child: _busy
              ? const SizedBox.square(dimension: 16, child: CircularProgressIndicator(strokeWidth: 2))
              : const Text('Đặt lại mật khẩu'),
        ),
      ],
    );
  }
}
