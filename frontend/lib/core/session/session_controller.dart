import 'dart:async';

import 'package:flutter/foundation.dart';
import 'package:supabase_flutter/supabase_flutter.dart';

import '../api/api_client.dart';
import '../models/account_models.dart';

enum SessionStatus { initializing, signedOut, loadingProfile, ready, profileError }

/// Trạng thái đăng nhập + hồ sơ (cơ sở, chi nhánh đang chọn) dùng chung cho router và khung admin.
class SessionController extends ChangeNotifier {
  SessionController({required this.api, GoTrueClient? auth}) : _auth = auth ?? Supabase.instance.client.auth {
    _subscription = _auth.onAuthStateChange.listen(_onAuthChange, onError: _onAuthError);
  }

  final ApiClient api;
  final GoTrueClient _auth;
  late final StreamSubscription<AuthState> _subscription;

  SessionStatus status = SessionStatus.initializing;
  Me? me;
  List<Branch> branches = const [];
  Branch? selectedBranch;
  String? profileError;

  Membership? get membership => me == null || me!.memberships.isEmpty ? null : me!.memberships.first;
  Business? get business => membership?.business;
  bool get isOnboarded => me?.onboarded ?? false;
  User? get user => _auth.currentUser;

  void _onAuthChange(AuthState state) {
    switch (state.event) {
      case AuthChangeEvent.initialSession:
      case AuthChangeEvent.signedIn:
        if (state.session == null) {
          _clear();
        } else if (status != SessionStatus.ready || me?.userId != state.session!.user.id) {
          unawaited(reloadProfile());
        }
      case AuthChangeEvent.signedOut:
        _clear();
      default:
        break;
    }
  }

  /// Link đăng nhập đã dùng hoặc hết hạn (ví dụ tải lại trang còn `?code=`): Supabase chỉ phát lỗi,
  /// không phát initialSession, nên tự quyết định trạng thái để app không đứng ở màn chờ.
  void _onAuthError(Object error) {
    if (status != SessionStatus.initializing) return;
    if (_auth.currentSession == null) {
      _clear();
    } else {
      unawaited(reloadProfile());
    }
  }

  Future<void> reloadProfile() async {
    status = SessionStatus.loadingProfile;
    profileError = null;
    notifyListeners();
    try {
      final loaded = Me.fromJson(await api.get('/me') as Map<String, dynamic>);
      var loadedBranches = const <Branch>[];
      if (loaded.memberships.isNotEmpty) {
        final list = await api.get('/businesses/${loaded.memberships.first.business.id}/branches') as List<dynamic>;
        loadedBranches = list.map((b) => Branch.fromJson(b as Map<String, dynamic>)).toList();
      }
      me = loaded;
      branches = loadedBranches;
      selectedBranch = loadedBranches.where((b) => b.id == selectedBranch?.id).firstOrNull ?? loadedBranches.firstOrNull;
      status = SessionStatus.ready;
    } on ApiException catch (e) {
      if (e.statusCode == 401) {
        await signOut();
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

  Future<void> signOut() async {
    await _auth.signOut();
    _clear();
  }

  void _clear() {
    me = null;
    branches = const [];
    selectedBranch = null;
    profileError = null;
    status = SessionStatus.signedOut;
    notifyListeners();
  }

  @override
  void dispose() {
    _subscription.cancel();
    super.dispose();
  }
}
