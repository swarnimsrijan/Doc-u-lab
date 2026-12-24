import 'dart:async';

import 'package:dio/dio.dart';
import 'package:doculab/features/auth/data/auth_api.dart';
import 'package:doculab/features/auth/models.dart';
import 'package:doculab/shared/api/api_client.dart';

AuthResult authResult({String access = 'access-1', String refresh = 'refresh-1', int expiresIn = 900}) =>
    AuthResult.fromJson({
      'accessToken': access,
      'refreshToken': refresh,
      'expiresIn': expiresIn,
      'user': {'userId': 'u-alice', 'username': 'alice', 'email': 'alice@example.com', 'role': 'USER'},
    });

/// Scriptable user-service auth endpoints.
class FakeAuthApi extends AuthApi {
  FakeAuthApi() : super(Dio());

  Future<AuthResult> Function(String identifier, String password) onLogin =
      (_, _) async => authResult();
  Future<AuthResult> Function(String refreshToken) onRefresh = (_) async => authResult(access: 'access-2', refresh: 'refresh-2');
  int refreshCalls = 0;

  @override
  Future<AuthResult> login(String identifier, String password) => onLogin(identifier, password);

  @override
  Future<AuthResult> register(String email, String username, String password) async => authResult();

  @override
  Future<AuthResult> refresh(String refreshToken) {
    refreshCalls++;
    return onRefresh(refreshToken);
  }
}

ApiException rejected(int status, [String message = 'Rejected.']) => ApiException(message, status: status);

/// Answers requests from a list of (status, body) replies and records what was sent.
class ScriptedAdapter implements HttpClientAdapter {
  ScriptedAdapter(this.replies);

  final List<(int, String)> replies;
  final List<RequestOptions> requests = [];

  /// The Authorization header of each request, as it was when sent.
  final List<Object?> authorizations = [];

  @override
  Future<ResponseBody> fetch(RequestOptions options, Stream<List<int>>? requestStream, Future<void>? cancelFuture) async {
    requests.add(options);
    authorizations.add(options.headers['Authorization']);
    final (status, body) = replies.removeAt(0);
    return ResponseBody.fromString(body, status, headers: {
      Headers.contentTypeHeader: ['application/json'],
    });
  }

  @override
  void close({bool force = false}) {}
}
