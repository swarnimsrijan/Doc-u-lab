import 'dart:io';

import 'package:doculab/shared/api/api_client.dart';
import 'package:doculab/shared/offline/cached_fetch.dart';
import 'package:doculab/shared/offline/ids.dart';
import 'package:doculab/shared/offline/offline_cache.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  late Directory root;
  late FileOfflineCache cache;

  setUp(() async {
    root = await Directory.systemTemp.createTemp('doculab-cache-test');
    cache = FileOfflineCache(() async => root);
  });

  tearDown(() => root.delete(recursive: true));

  test('keeps JSON per user and nothing without a user', () async {
    await cache.write('documents', {'a': 1});
    expect(await cache.read('documents'), isNull);

    await cache.claim('u-alice');
    await cache.write('documents', {'a': 1});
    await cache.write('document-x/../../escape', [1, 2]);
    expect((await cache.read('documents'))!.data, {'a': 1});
    expect((await cache.read('document-x/../../escape'))!.data, [1, 2]);
    expect(Directory('${root.path}/offline/u-alice').listSync(), hasLength(2)); // nothing escaped
  });

  test('claiming another user deletes the previous one; forget deletes the current', () async {
    await cache.claim('u-alice');
    await cache.write('documents', 1);
    await cache.claim('u-bob');
    expect(Directory('${root.path}/offline/u-alice').existsSync(), isFalse);
    await cache.write('documents', 2);
    await cache.forget();
    expect(Directory('${root.path}/offline').listSync(), isEmpty);
    expect(await cache.read('documents'), isNull);
  });

  group('cachedFetch', () {
    setUp(() => cache.claim('u-alice'));

    test('fresh answers are cached; network failures fall back to the cache', () async {
      final fresh = await cachedFetch(cache, 'k', fetchJson: () async => 'v1', parse: (j) => j as String);
      expect(fresh.value, 'v1');
      expect(fresh.fromCache, isFalse);
      final stale = await cachedFetch(cache, 'k',
          fetchJson: () async => throw ApiException('down', network: true), parse: (j) => j as String);
      expect(stale.value, 'v1');
      expect(stale.offlineSince, isNotNull);
    });

    test('a refusal is thrown and deletes the copy; nothing cached means the error', () async {
      await cachedFetch(cache, 'k', fetchJson: () async => 'v1', parse: (j) => j);
      await expectLater(cachedFetch(cache, 'k', fetchJson: () async => throw ApiException('gone', status: 404), parse: (j) => j),
          throwsA(isA<ApiException>()));
      expect(await cache.read('k'), isNull);
      await expectLater(cachedFetch(cache, 'k', fetchJson: () async => throw ApiException('down', network: true), parse: (j) => j),
          throwsA(isA<ApiException>().having((e) => e.isNetwork, 'network', isTrue)));
    });
  });

  test('ids are random v4 UUIDs', () {
    final ids = {for (var i = 0; i < 100; i++) newUuid()};
    expect(ids, hasLength(100));
    expect(ids.first, matches(RegExp(r'^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$')));
  });
}
