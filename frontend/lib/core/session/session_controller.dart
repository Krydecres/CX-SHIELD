import 'dart:async';

import 'package:flutter/foundation.dart';
import 'package:supabase_flutter/supabase_flutter.dart';

import '../../features/d6_01_account_security/security_models.dart';
import '../../features/e35_1_mobile_app/push_device_registrar.dart';
import '../api/api_client.dart';
import '../auth/backend_auth.dart';
import '../models/account_models.dart';

enum SessionStatus { initializing, signedOut, loadingProfile, mfaRequired, ready, profileError }

/// Trạng thái đăng nhập + hồ sơ (cơ sở, chi nhánh đang chọn) dùng chung cho router và khung admin.
class SessionController extends ChangeNotifier {
  SessionController({required this.api, GoTrueClient? auth, BackendAuth? backendAuth})
      : _auth = auth ?? Supabase.instance.client.auth,
        _backend = backendAuth ?? BackendAuth.instance {
    _subscription = _auth.onAuthStateChange.listen(_onAuthChange, onError: _onAuthError);
    _backend.addListener(_onBackendChange);
  }

  final ApiClient api;
  final GoTrueClient _auth;

  /// Phiên đăng nhập email/mật khẩu do backend cấp (JDBC + JWT). Google vẫn dùng Supabase.
  final BackendAuth _backend;

  /// Đang đăng nhập bằng email/mật khẩu qua backend.
  bool get backendSession => _backend.signedIn;
  BackendAuth get backendAuth => _backend;
  late final StreamSubscription<AuthState> _subscription;

  SessionStatus status = SessionStatus.initializing;
  Me? me;
  List<Branch> branches = const [];
  Branch? selectedBranch;
  String? profileError;
  PasswordPolicy? passwordPolicy;

  /// Tài khoản vận hành nền tảng: dùng chung cho D6-10 / D6-11 / D6-12.
  bool platformAdmin = false;

  /// D6-12: cờ tính năng hiệu lực cho cơ sở của người đang đăng nhập.
  /// Bản đồ rỗng khi backend cũ chưa có endpoint, nghĩa là bật hết.
  Map<String, bool> features = const {};

  /// E35.1: đăng ký thiết bị di động sau khi đăng nhập (chỉ Android/iOS).
  /// Bỏ trống ở test và bản web để không phát sinh lời gọi mạng ngoài luồng.
  PushDeviceRegistrar? pushDevices;

  /// E35.2: số thông báo đẩy chưa đọc, hiển thị trên chuông ở thanh tiêu đề.
  int unreadNotifications = 0;

  /// Đã đăng nhập nhưng phiên mới chỉ ở mức aal1, cần xác thực thêm 2FA.
  bool mfaRequired = false;

  /// Mã dự phòng do backend xác thực, không làm Supabase nâng phiên lên aal2.
  bool _mfaSatisfiedByRecovery = false;

  /// Lý do phiên bị chặn bởi chính sách SSO, hiển thị ở màn đăng nhập.
  String? authBlockMessage;

  /// D6-12: cơ sở đang được xem dưới quyền hỗ trợ (null khi xem cơ sở của chính mình).
  /// Backend chỉ trả về cơ sở này khi phiên hỗ trợ còn hiệu lực, hết hạn thì mọi
  /// lời gọi dữ liệu cơ sở tự trả 403/404.
  String? supportBusinessId;

  Membership? get membership {
    final list = me?.memberships ?? const <Membership>[];
    if (supportBusinessId != null) {
      final match = list.where((m) => m.business.id == supportBusinessId).firstOrNull;
      if (match != null) return match;
    }
    return list.isEmpty ? null : list.first;
  }

  /// Đang xem dữ liệu cơ sở khác dưới quyền hỗ trợ (D6-12).
  bool get impersonating => supportBusinessId != null && membership?.business.id == supportBusinessId;

  /// Chi nhánh và danh sách chi nhánh của cơ sở mình, lưu lại lúc bắt đầu phiên hỗ trợ
  /// để trả đúng chỗ khi thoát (D6-12 / SCRUM-597).
  Branch? _branchBeforeSupport;
  List<Branch> _branchesBeforeSupport = const [];

  /// Mỗi lần tải hồ sơ tăng một nhịp. Lượt tải cũ đang chờ mạng mà thấy nhịp đã đổi thì
  /// bỏ kết quả, không ghi đè trạng thái mới hơn (SCRUM-597).
  int _profileGeneration = 0;

  /// Bắt đầu xem một cơ sở dưới quyền hỗ trợ; hồ sơ phải được tải lại để có membership tạm.
  Future<void> enterSupportBusiness(String businessId) async {
    // Chỉ ghi nhớ ở lần vào đầu tiên: đang ở trong phiên hỗ trợ mà đổi cơ sở thì mốc
    // quay về vẫn phải là cơ sở của chính mình.
    if (supportBusinessId == null) {
      _branchesBeforeSupport = List.of(branches);
      _branchBeforeSupport = selectedBranch;
    }
    supportBusinessId = businessId;
    await reloadProfile();
  }

  /// Trở lại cơ sở của chính mình.
  ///
  /// SCRUM-597: trước đây chỉ xoá [supportBusinessId] rồi báo cho UI, nên `branches` và
  /// `selectedBranch` vẫn là của cơ sở vừa hỗ trợ. Sidebar hiện đúng tên cơ sở mình nhưng
  /// ô chọn chi nhánh và mọi lời gọi API vẫn dùng chi nhánh của cơ sở khác — người dùng
  /// xem nhầm dữ liệu. Vì vậy phải trả lại danh sách chi nhánh của cơ sở mình và tải lại
  /// hồ sơ (cờ tính năng, thông báo cũng phải theo cơ sở mình).
  Future<void> exitSupportBusiness() async {
    if (supportBusinessId == null) return;
    // Vô hiệu hoá lượt tải đang chạy: nó đã kịp tính `effective` theo cơ sở được hỗ trợ,
    // nếu để nó ghi kết quả thì chi nhánh của cơ sở kia quay lại sau khi đã thoát.
    _profileGeneration++;
    final restoreBranches = _branchesBeforeSupport;
    final restoreBranch = _branchBeforeSupport;
    supportBusinessId = null;
    _branchesBeforeSupport = const [];
    _branchBeforeSupport = null;
    // Trả dữ liệu cơ sở mình ngay, không để UI kịp dùng chi nhánh của cơ sở vừa hỗ trợ.
    branches = restoreBranches;
    selectedBranch = restoreBranch ?? (restoreBranches.isEmpty ? null : restoreBranches.first);
    notifyListeners();
    await reloadProfile();
  }

  Business? get business => membership?.business;
  bool get isOnboarded => me?.onboarded ?? false;
  User? get user => _auth.currentUser;

  /// D6-12: cờ tính năng có đang bật cho cơ sở hiện tại không. Cờ chưa có trong
  /// bản đồ (backend cũ hoặc chưa cấu hình) được coi là bật.
  bool isFeatureEnabled(String? key) => key == null || features[key] != false;

  void _onAuthChange(AuthState state) {
    switch (state.event) {
      case AuthChangeEvent.initialSession:
      case AuthChangeEvent.signedIn:
        if (state.session == null) {
          // Không có phiên Google nhưng có phiên email/mật khẩu của backend thì vẫn vào app.
          if (_backend.signedIn) {
            if (status != SessionStatus.ready) unawaited(reloadProfile());
          } else {
            _clear();
          }
        } else if (status != SessionStatus.ready || me?.userId != state.session!.user.id) {
          unawaited(reloadProfile());
        }
      case AuthChangeEvent.signedOut:
        if (!_backend.signedIn) _clear();
      default:
        break;
    }
  }

  /// Link đăng nhập đã dùng hoặc hết hạn (ví dụ tải lại trang còn `?code=`): Supabase chỉ phát lỗi,
  /// không phát initialSession, nên tự quyết định trạng thái để app không đứng ở màn chờ.
  void _onBackendChange() {
    if (_backend.signedIn) {
      if (status != SessionStatus.ready && status != SessionStatus.loadingProfile) unawaited(reloadProfile());
    } else if (_auth.currentSession == null && status != SessionStatus.signedOut) {
      _clear();
    }
  }

  void _onAuthError(Object error) {
    if (status != SessionStatus.initializing) return;
    if (_auth.currentSession == null && !_backend.signedIn) {
      _clear();
    } else {
      unawaited(reloadProfile());
    }
  }

  /// Cập nhật số chưa đọc sau khi người dùng đọc thông báo, không cần tải lại hồ sơ.
  void setUnreadNotifications(int value) {
    final next = value < 0 ? 0 : value;
    if (next == unreadNotifications) return;
    unreadNotifications = next;
    notifyListeners();
  }

  /// Phiên do backend cấp (email hoặc Google) hỏi backend xem đã bật 2FA chưa; phiên Supabase cũ hỏi Supabase.
  Future<bool> _needsMfa() async {
    if (_backend.signedIn) {
      if (_backend.mfaVerified) return false;
      final status = await api.get('/security/2fa');
      return status is Map<String, dynamic> && status['enabled'] == true;
    }
    final assurance = _auth.mfa.getAuthenticatorAssuranceLevel();
    return !_mfaSatisfiedByRecovery &&
        assurance.currentLevel == AuthenticatorAssuranceLevels.aal1 &&
        assurance.nextLevel == AuthenticatorAssuranceLevels.aal2;
  }

  Future<void> reloadProfile() async {
    final generation = ++_profileGeneration;
    status = SessionStatus.loadingProfile;
    profileError = null;
    notifyListeners();
    try {
      final needsMfa = await _needsMfa();
      if (generation != _profileGeneration) return;
      if (needsMfa) {
        mfaRequired = true;
        status = SessionStatus.mfaRequired;
        notifyListeners();
        return;
      }
      mfaRequired = false;
      final loaded = Me.fromJson(await api.get('/me') as Map<String, dynamic>);
      // SCRUM-597: đã có lượt tải mới hơn (ví dụ vừa thoát phiên hỗ trợ) thì bỏ lượt này.
      if (generation != _profileGeneration) return;
      var loadedBranches = const <Branch>[];
      // D6-12: đang xem dưới quyền hỗ trợ thì tải chi nhánh của cơ sở được hỗ trợ.
      final effective = supportBusinessId == null
          ? loaded.memberships.firstOrNull
          : (loaded.memberships.where((m) => m.business.id == supportBusinessId).firstOrNull ??
              loaded.memberships.firstOrNull);
      if (effective != null) {
        final list = await api.get('/businesses/${effective.business.id}/branches') as List<dynamic>;
        if (generation != _profileGeneration) return;
        loadedBranches = list.map((b) => Branch.fromJson(b as Map<String, dynamic>)).toList();
      }
      final sso = await api.get('/security/sso-status') as Map<String, dynamic>;
      if (generation != _profileGeneration) return;
      if (sso['satisfied'] == false) {
        final reason = sso['reason'] as String? ?? 'Phiên đăng nhập không thỏa chính sách Google Workspace của cơ sở.';
        await _backend.signOut();
        await _auth.signOut();
        _clear();
        authBlockMessage = reason;
        notifyListeners();
        return;
      }
      authBlockMessage = null;
      try {
        passwordPolicy = PasswordPolicy.fromJson(
          await api.get('/security/password-policy') as Map<String, dynamic>,
        );
      } catch (_) {
        // Backend cũ chưa có endpoint: bỏ qua nhắc nhở, không chặn đăng nhập.
        passwordPolicy = null;
      }
      try {
        // D6-12: endpoint này chỉ dành cho PLATFORM_ADMIN. Chỉ 200 mới coi là có quyền:
        // 404/500/503 (ví dụ chưa chạy migration) không được mở menu quản trị nền tảng.
        await api.get('/platform/support-access');
        platformAdmin = true;
      } on ApiException {
        platformAdmin = false;
      } catch (_) {
        // Backend cũ hoặc lỗi mạng: coi như không có quyền vận hành nền tảng.
        platformAdmin = false;
      }
      try {
        final count = await api.get('/push/notifications/unread-count');
        final payload = count is Map<String, dynamic>
            ? (count['data'] as Map<String, dynamic>? ?? count)
            : const <String, dynamic>{};
        unreadNotifications = (payload['unread'] as num?)?.toInt() ?? 0;
      } catch (_) {
        // Backend cũ chưa có E35.2: coi như không có thông báo.
        unreadNotifications = 0;
      }
      try {
        final flags = await api.get('/feature-flags');
        final payload = flags is Map<String, dynamic>
            ? (flags['data'] as Map<String, dynamic>? ?? flags)
            : const <String, dynamic>{};
        features = payload.map((key, value) => MapEntry(key, value == true));
      } catch (_) {
        // Backend cũ chưa có D6-12: coi như mọi tính năng đang bật.
        features = const {};
      }
      // Chốt chặn cuối: chỉ lượt tải mới nhất được ghi trạng thái.
      if (generation != _profileGeneration) return;
      me = loaded;
      branches = loadedBranches;
      selectedBranch = loadedBranches.where((b) => b.id == selectedBranch?.id).firstOrNull ?? loadedBranches.firstOrNull;
      status = SessionStatus.ready;
      unawaited(_registerCurrentSession());
      unawaited(pushDevices?.registerCurrentDevice() ?? Future<void>.value());
    } on ApiException catch (e) {
      if (e.statusCode == 401) {
        final revokedReason = e.code == 'SESSION_REVOKED' ? e.message : null;
        await signOut();
        if (revokedReason != null) {
          authBlockMessage = revokedReason;
          notifyListeners();
        }
        return;
      }
      profileError = e.message;
      status = SessionStatus.profileError;
    }
    notifyListeners();
  }

  void selectBranch(Branch branch) {
    selectedBranch = branch;
    notifyListeners();
  }

  /// Đồng bộ lại danh sách chi nhánh sau khi thêm hoặc chỉnh sửa chi nhánh ở D3-03.
  void syncBranches(List<Branch> updated) {
    branches = List.of(updated);
    selectedBranch = updated.where((b) => b.id == selectedBranch?.id).firstOrNull ?? updated.firstOrNull;
    notifyListeners();
  }

  @visibleForTesting
  void applyProfileForTesting(Me loaded, {List<Branch> loadedBranches = const []}) {
    me = loaded;
    branches = loadedBranches;
    selectedBranch = loadedBranches.firstOrNull;
    status = SessionStatus.ready;
    notifyListeners();
  }

  /// Ghi nhận phiên hiện tại vào D6-03; lỗi mạng không được chặn đăng nhập.
  Future<void> _registerCurrentSession() async {
    try {
      await api.post('/security/sessions/current', const {});
    } catch (_) {
      // D6-03 chỉ là lớp quan sát; không làm hỏng luồng đăng nhập.
    }
  }

  /// Gọi sau khi Supabase xác thực xong mã 2FA; tải lại hồ sơ với phiên aal2.
  ///
  /// [recoveryCode] dành cho mã dự phòng do backend xác thực: Supabase không có
  /// khái niệm mã dự phòng nên phiên vẫn ở aal1; ta ghi nhận đã qua bước 2FA.
  Future<void> completeMfaVerification({bool recoveryCode = false}) async {
    if (recoveryCode) _mfaSatisfiedByRecovery = true;
    mfaRequired = false;
    await reloadProfile();
  }

  Future<void> signOut() async {
    await _backend.signOut();
    await _auth.signOut();
    _clear();
  }

  void _clear() {
    unawaited(pushDevices?.revokeCurrentDevice() ?? Future<void>.value());
    me = null;
    branches = const [];
    selectedBranch = null;
    profileError = null;
    passwordPolicy = null;
    platformAdmin = false;
    supportBusinessId = null;
    _branchBeforeSupport = null;
    _branchesBeforeSupport = const [];
    features = const {};
    unreadNotifications = 0;
    mfaRequired = false;
    _mfaSatisfiedByRecovery = false;
    authBlockMessage = null;
    status = SessionStatus.signedOut;
    notifyListeners();
  }

  @override
  void dispose() {
    _subscription.cancel();
    _backend.removeListener(_onBackendChange);
    super.dispose();
  }
}
