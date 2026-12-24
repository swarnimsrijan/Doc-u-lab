import 'package:dio/dio.dart';

/// A failed API call, with a message fit to show. Services answer errors as
/// `{errorCode, errorMessage}`; their messages are written for users, except for 5xx.
class ApiException implements Exception {
  ApiException(this.message, {this.status, this.code});

  final String message;
  final int? status;
  final String? code;

  bool get unauthorized => status == 401;

  factory ApiException.from(Object error) {
    if (error is ApiException) return error;
    if (error is DioException) {
      if (error.error is ApiException) return error.error! as ApiException;
      final status = error.response?.statusCode;
      return switch (error.type) {
        DioExceptionType.connectionTimeout ||
        DioExceptionType.receiveTimeout ||
        DioExceptionType.sendTimeout =>
          ApiException('The server took too long to respond.'),
        DioExceptionType.badResponse => _fromResponse(status ?? 0, error.response?.data),
        _ => ApiException('Could not reach the server.'),
      };
    }
    return ApiException('Something went wrong.');
  }

  static ApiException _fromResponse(int status, Object? body) {
    final code = body is Map ? body['errorCode']?.toString() : null;
    final message = body is Map ? body['errorMessage']?.toString() : null;
    if (status >= 500) {
      return ApiException('Something went wrong on our side. Please try again.', status: status, code: code);
    }
    if (message != null && message.isNotEmpty) return ApiException(message, status: status, code: code);
    if (status == 401) return ApiException('Please sign in again.', status: status, code: code);
    if (status == 403) return ApiException('You do not have access.', status: status, code: code);
    if (status == 404) return ApiException('Not found.', status: status, code: code);
    return ApiException('Request failed ($status).', status: status, code: code);
  }

  @override
  String toString() => 'ApiException($status, $code)'; // no message: it may echo user input
}
