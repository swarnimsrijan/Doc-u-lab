import 'package:doculab/features/auth/auth.dart';
import 'package:doculab/features/auth/data/auth_api.dart';
import 'package:doculab/features/auth/data/token_store.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:doculab/shared/offline/offline_cache.dart';
import 'package:flutter_test/flutter_test.dart';

import 'support/fakes.dart';

void main() {
  late FakeAuthApi api;
  late MemoryTokenStore store;
  var now = DateTime.utc(2026, 12, 24, 10);

  ProviderContainer container() {
    final c = ProviderContainer(overrides: [
      authApiProvider.overrideWithValue(api),
      tokenStoreProvider.overrideWithValue(store),
      offlineCacheProvider.overrideWithValue(MemoryOfflineCache()),
      clockProvider.overrideWithValue(() => now),
    ]);
    addTearDown(c.dispose);
    return c;
  }

  Future<Session> settled(ProviderContainer c) async {
    c.read(sessionProvider);
    for (var i = 0; i < 20 && c.read(sessionProvider) is SessionRestoring; i++) {
      await Future<void>.delayed(Duration.zero);
    }
    return c.read(sessionProvider);
  }

  setUp(() {
    api = FakeAuthApi();
    store = MemoryTokenStore();
    now = DateTime.utc(2026, 12, 24, 10);
  });

  test('without a stored token it starts signed out', () async {
    expect(await settled(container()), isA<SignedOut>());
    expect(api.refreshCalls, 0);
  });

  test('a stored token restores the session and is rotated', () async {
    store.value = 'refresh-old';
    final session = await settled(container());
    expect(session, isA<SignedIn>());
    expect((session as SignedIn).accessToken, 'access-2');
    expect(store.value, 'refresh-2');
  });

  test('sign-in keeps only the refresh token; sign-out forgets it', () async {
    final c = container();
    await settled(c);
    await c.read(sessionProvider.notifier).login('  alice ', 'pw');
    expect(c.read(sessionProvider), isA<SignedIn>());
    expect(store.value, 'refresh-1');

    await c.read(sessionProvider.notifier).logout();
    expect(c.read(sessionProvider), isA<SignedOut>());
    expect(store.value, isNull);
  });

  test('a rejected refresh token signs out; a network error keeps it', () async {
    store.value = 'refresh-old';
    api.onRefresh = (_) async => throw rejected(503);
    final c = container();
    expect(await settled(c), isA<SignedOut>());
    expect(store.value, 'refresh-old', reason: 'server unreachable at launch: try again later');

    api.onRefresh = (_) async => throw rejected(401);
    expect(await c.read(sessionProvider.notifier).refresh(), isNull);
    expect(store.value, isNull);
  });

  test('concurrent callers share one refresh', () async {
    final c = container();
    await settled(c);
    await c.read(sessionProvider.notifier).login('alice', 'pw');
    now = now.add(const Duration(minutes: 15)); // access token expired

    final tokens = await Future.wait(List.generate(5, (_) => c.read(sessionProvider.notifier).accessToken()));
    expect(tokens, everyElement('access-2'));
    expect(api.refreshCalls, 1);
  });

  test('a fresh access token is used without refreshing', () async {
    final c = container();
    await settled(c);
    await c.read(sessionProvider.notifier).login('alice', 'pw');
    expect(await c.read(sessionProvider.notifier).accessToken(), 'access-1');
    expect(api.refreshCalls, 0);
  });
}
