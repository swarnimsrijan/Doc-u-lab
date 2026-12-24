import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../shared/api/api_client.dart';
import 'data/auth_interceptor.dart';
import 'session_controller.dart';

/// HTTP client for signed-in calls: same settings as the bare client, plus the bearer token.
final apiProvider = Provider<Dio>((ref) {
  final dio = Dio(apiOptions());
  final session = ref.read(sessionProvider.notifier);
  dio.interceptors.add(AuthInterceptor(dio: dio, accessToken: session.accessToken, refresh: session.refresh));
  ref.onDispose(dio.close);
  return dio;
});
