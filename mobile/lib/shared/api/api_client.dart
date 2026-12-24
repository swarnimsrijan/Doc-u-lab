import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../config.dart';
import 'api_exception.dart';

export 'api_exception.dart';
export 'page.dart';

/// Settings shared by every client: JSON and bounded timeouts.
BaseOptions apiOptions() => BaseOptions(
  baseUrl: AppConfig.apiBaseUrl,
  connectTimeout: const Duration(seconds: 5),
  receiveTimeout: const Duration(seconds: 10),
  sendTimeout: const Duration(seconds: 10),
  headers: {'Accept': 'application/json'},
  responseType: ResponseType.json,
);

/// HTTP client without credentials (sign-in, register, refresh). Signed-in calls use the auth
/// feature's client, which adds the bearer token.
final dioProvider = Provider<Dio>((ref) {
  final dio = Dio(apiOptions());
  ref.onDispose(dio.close);
  return dio;
});

/// Returns the `data` of a `{success, message, data}` envelope, or throws [ApiException].
Future<T> unwrap<T>(Future<Response<dynamic>> call, T Function(Object? data) parse) async {
  try {
    final response = await call;
    final body = response.data;
    return parse(body is Map ? body['data'] : null);
  } catch (e) {
    throw ApiException.from(e);
  }
}
