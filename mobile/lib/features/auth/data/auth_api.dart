import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../shared/api/api_client.dart';
import '../models.dart';

final authApiProvider = Provider<AuthApi>((ref) => AuthApi(ref.watch(dioProvider)));

/// user-service auth endpoints (no bearer token).
class AuthApi {
  AuthApi(this._dio);

  final Dio _dio;

  Future<AuthResult> login(String identifier, String password) => unwrap(
    _dio.post('/api/v1/auth/login', data: {'identifier': identifier, 'password': password}),
    AuthResult.fromJson,
  );

  Future<AuthResult> register(String email, String username, String password) => unwrap(
    _dio.post('/api/v1/auth/register', data: {'email': email, 'username': username, 'password': password}),
    AuthResult.fromJson,
  );

  Future<AuthResult> refresh(String refreshToken) => unwrap(
    _dio.post('/api/v1/auth/refresh', data: {'refreshToken': refreshToken}),
    AuthResult.fromJson,
  );
}
