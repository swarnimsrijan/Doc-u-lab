import 'package:dio/dio.dart';
import 'package:doculab/shared/api/api_client.dart';
import 'package:flutter_test/flutter_test.dart';

DioException response(int status, Object? body) {
  final options = RequestOptions(path: '/x');
  return DioException(
    requestOptions: options,
    type: DioExceptionType.badResponse,
    response: Response(requestOptions: options, statusCode: status, data: body),
  );
}

void main() {
  test('uses the service message for client errors, with the code', () {
    final e = ApiException.from(response(409, {'errorCode': 'USERNAME_ALREADY_USED', 'errorMessage': 'Username taken.'}));
    expect(e.message, 'Username taken.');
    expect(e.code, 'USERNAME_ALREADY_USED');
    expect(e.status, 409);
  });

  test('hides server error details', () {
    final e = ApiException.from(response(500, {'errorMessage': 'NullPointerException at Foo'}));
    expect(e.message, 'Something went wrong on our side. Please try again.');
  });

  test('explains network problems', () {
    final options = RequestOptions(path: '/x');
    expect(ApiException.from(DioException(requestOptions: options, type: DioExceptionType.connectionError)).message,
        'Could not reach the server.');
    expect(ApiException.from(DioException(requestOptions: options, type: DioExceptionType.receiveTimeout)).message,
        'The server took too long to respond.');
  });

  test('toString never includes the message', () {
    expect(ApiException('secret input', status: 400).toString(), isNot(contains('secret')));
  });
}
