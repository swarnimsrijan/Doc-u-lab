import 'package:dio/dio.dart';

/// Adds the bearer token, and on a 401 refreshes once and retries the request. A plain
/// interceptor on purpose: a queued one deadlocks when the retry fails too, and refreshes are
/// already one at a time in the session.
class AuthInterceptor extends Interceptor {
  AuthInterceptor({required this.dio, required this.accessToken, required this.refresh});

  final Dio dio;
  final Future<String?> Function() accessToken;
  final Future<String?> Function() refresh;

  static const _retried = 'doculab.retried';

  @override
  Future<void> onRequest(RequestOptions options, RequestInterceptorHandler handler) async {
    final token = await accessToken();
    if (token != null) options.headers['Authorization'] = 'Bearer $token';
    handler.next(options);
  }

  @override
  Future<void> onError(DioException err, ErrorInterceptorHandler handler) async {
    final options = err.requestOptions;
    if (err.response?.statusCode != 401 || options.extra[_retried] == true) {
      handler.next(err);
      return;
    }
    final fresh = await refresh();
    if (fresh == null) {
      handler.next(err);
      return;
    }
    options.extra[_retried] = true;
    options.headers['Authorization'] = 'Bearer $fresh';
    try {
      handler.resolve(await dio.fetch(options));
    } on DioException catch (e) {
      handler.next(e);
    }
  }
}
