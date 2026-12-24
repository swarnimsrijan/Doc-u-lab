import 'dart:async';

import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../shared/api/api_client.dart';
import 'data/auth_api.dart';
import 'data/token_store.dart';
import 'models.dart';

final tokenStoreProvider = Provider<TokenStore>((ref) => SecureTokenStore());

/// The clock, replaceable in tests.
final clockProvider = Provider<DateTime Function()>((ref) => DateTime.now);

final sessionProvider = NotifierProvider<SessionController, Session>(SessionController.new);

/// Signs in and out, and keeps the access token fresh. Refreshes happen one at a time.
class SessionController extends Notifier<Session> {
  Future<String?>? _refreshing;

  @override
  Session build() {
    unawaited(_restore());
    return const SessionRestoring();
  }

  AuthApi get _api => ref.read(authApiProvider);
  TokenStore get _store => ref.read(tokenStoreProvider);
  DateTime _now() => ref.read(clockProvider)();

  Future<void> _restore() async {
    final stored = await _store.read();
    if (stored == null) {
      state = const SignedOut();
      return;
    }
    await refresh();
  }

  Future<void> login(String identifier, String password) async =>
      _signIn(await _api.login(identifier.trim(), password));

  Future<void> register(String email, String username, String password) async =>
      _signIn(await _api.register(email.trim(), username.trim(), password));

  Future<void> logout() async {
    await _store.clear();
    state = const SignedOut();
  }

  /// A valid access token, refreshing first if it is about to expire; null when signed out.
  Future<String?> accessToken() async {
    final current = state;
    if (current is SignedIn && !current.staleAt(_now())) return current.accessToken;
    return refresh();
  }

  /// Swaps the refresh token for new tokens. A rejected refresh token signs out; a network error
  /// keeps the session so the next call can try again.
  Future<String?> refresh() => _refreshing ??= _doRefresh().whenComplete(() => _refreshing = null);

  Future<String?> _doRefresh() async {
    final stored = await _store.read();
    if (stored == null) {
      state = const SignedOut();
      return null;
    }
    try {
      final result = await _api.refresh(stored);
      await _signIn(result);
      return result.accessToken;
    } on ApiException catch (e) {
      if (e.status != null && e.status! < 500) {
        await logout();
      } else if (state is SessionRestoring) {
        state = const SignedOut(); // can't reach the server at launch: show sign-in, keep the token
      }
      return null;
    }
  }

  Future<void> _signIn(AuthResult result) async {
    await _store.write(result.refreshToken);
    state = SignedIn(user: result.user, accessToken: result.accessToken, expiresAt: _now().add(result.expiresIn));
  }
}
