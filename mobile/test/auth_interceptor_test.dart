import 'package:dio/dio.dart';
import 'package:doculab/features/auth/data/auth_interceptor.dart';
import 'package:flutter_test/flutter_test.dart';

import 'support/fakes.dart';

void main() {
  late Dio dio;
  late ScriptedAdapter adapter;
  var refreshes = 0;

  Dio client(List<(int, String)> replies, {String? Function()? refreshed}) {
    adapter = ScriptedAdapter(replies);
    dio = Dio(BaseOptions(baseUrl: 'http://test'))..httpClientAdapter = adapter;
    var token = 'old';
    dio.interceptors.add(AuthInterceptor(
      dio: dio,
      accessToken: () async => token,
      refresh: () async {
        refreshes++;
        final next = (refreshed ?? () => 'new')();
        if (next != null) token = next;
        return next;
      },
    ));
    return dio;
  }

  setUp(() => refreshes = 0);

  test('adds the bearer token', () async {
    await client([(200, '{}')]).get('/a');
    expect(adapter.authorizations.single, 'Bearer old');
  });

  test('on 401 refreshes once and retries with the new token', () async {
    final response = await client([(401, '{}'), (200, '{"data":1}')]).get('/a');
    expect(response.statusCode, 200);
    expect(refreshes, 1);
    expect(adapter.authorizations, ['Bearer old', 'Bearer new']);
  });

  test('a second 401 is returned, not retried again', () async {
    await expectLater(client([(401, '{}'), (401, '{}')]).get('/a'), throwsA(isA<DioException>()));
    expect(refreshes, 1);
    expect(adapter.requests, hasLength(2));
  });

  test('when refreshing fails the 401 is returned', () async {
    await expectLater(client([(401, '{}')], refreshed: () => null).get('/a'), throwsA(isA<DioException>()));
    expect(adapter.requests, hasLength(1));
  });

  test('other errors are not retried', () async {
    await expectLater(client([(403, '{}')]).get('/a'), throwsA(isA<DioException>()));
    expect(refreshes, 0);
  });
}
