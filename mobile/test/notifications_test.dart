import 'package:dio/dio.dart';
import 'package:doculab/features/auth/auth.dart';
import 'package:doculab/features/auth/data/auth_api.dart';
import 'package:doculab/features/auth/data/token_store.dart';
import 'package:doculab/features/notifications/data/notifications_api.dart';
import 'package:doculab/features/notifications/models.dart';
import 'package:doculab/features/notifications/notifications.dart';
import 'package:doculab/shared/api/api_client.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:doculab/shared/offline/offline_cache.dart';
import 'package:flutter_test/flutter_test.dart';

import 'support/fakes.dart';

Map<String, dynamic> notificationJson(String id, {String type = 'MENTION', bool read = false, String? excerpt}) => {
  'notificationId': id,
  'type': type,
  'actorId': 'u-bob',
  'actorName': 'bob',
  'documentId': 'd1',
  'documentTitle': 'Lab plan',
  'commentId': 'c1',
  'excerpt': excerpt,
  'createdAt': '2026-12-24T09:00:00Z',
  'read': read,
};

/// Scriptable notification-service.
class FakeNotificationsApi extends NotificationsApi {
  FakeNotificationsApi() : super(Dio());

  int unread = 2;
  bool down = false;
  bool failMarkRead = false;
  List<Map<String, dynamic>> items = [notificationJson('n1', excerpt: 'look @alice'), notificationJson('n2', type: 'DOCUMENT_SHARED')];
  final marked = <String>[];

  void _check() {
    if (down) throw ApiException('Could not reach the server.');
  }

  @override
  Future<List<AppNotification>> latest({int size = 20}) async {
    _check();
    return items.map(AppNotification.fromJson).toList();
  }

  @override
  Future<int> unreadCount() async {
    _check();
    return unread;
  }

  @override
  Future<int> markRead(String id) async {
    if (failMarkRead) throw ApiException('Something went wrong on our side. Please try again.', status: 500);
    marked.add(id);
    return --unread;
  }

  @override
  Future<int> markAllRead() async {
    marked.add('all');
    return unread = 0;
  }
}

void main() {
  late FakeNotificationsApi api;
  late FakeAuthApi auth;

  ProviderContainer container() {
    final c = ProviderContainer(overrides: [
      authApiProvider.overrideWithValue(auth),
      tokenStoreProvider.overrideWithValue(MemoryTokenStore()),
      offlineCacheProvider.overrideWithValue(MemoryOfflineCache()),
      notificationsApiProvider.overrideWithValue(api),
      pollIntervalProvider.overrideWithValue(null),
    ]);
    addTearDown(c.dispose);
    return c;
  }

  Future<ProviderContainer> signedIn() async {
    final c = container();
    c.read(sessionProvider);
    await Future<void>.delayed(Duration.zero);
    await c.read(sessionProvider.notifier).login('alice', 'pw');
    c.read(inboxProvider);
    await Future<void>.delayed(Duration.zero);
    await Future<void>.delayed(Duration.zero);
    return c;
  }

  setUp(() {
    api = FakeNotificationsApi();
    auth = FakeAuthApi();
  });

  test('summaries read like the web, and the badge is capped', () {
    final n = AppNotification.fromJson(notificationJson('n1'));
    expect(n.summary, 'bob mentioned you on “Lab plan”');
    expect(AppNotification.fromJson({...notificationJson('n'), 'type': 'DOCUMENT_SHARED'}).summary, 'bob shared “Lab plan” with you');
    expect(AppNotification.fromJson({...notificationJson('n'), 'type': 'COMMENT_REPLY', 'actorName': null, 'documentTitle': null}).summary,
        'Someone replied to your comment on a document');
    expect([0, 1, 99, 100].map(badgeText), ['', '1', '99', '99+']);
  });

  test('signing in loads the unread count', () async {
    final c = await signedIn();
    expect(c.read(inboxProvider).unread, 2);
    expect(c.read(inboxProvider).available, isTrue);
  });

  test('marking read is optimistic and rolls back when it fails', () async {
    final c = await signedIn();
    await c.read(inboxProvider.notifier).loadLatest();
    final first = c.read(inboxProvider).items.first;

    await c.read(inboxProvider.notifier).markRead(first);
    expect(c.read(inboxProvider).items.first.read, isTrue);
    expect(c.read(inboxProvider).unread, 1);

    api.failMarkRead = true;
    final second = c.read(inboxProvider).items[1];
    await c.read(inboxProvider.notifier).markRead(second);
    expect(c.read(inboxProvider).items[1].read, isFalse);
    expect(c.read(inboxProvider).unread, 1);
  });

  test('mark all read clears the count and the list', () async {
    final c = await signedIn();
    await c.read(inboxProvider.notifier).loadLatest();
    await c.read(inboxProvider.notifier).markAllRead();
    expect(c.read(inboxProvider).unread, 0);
    expect(c.read(inboxProvider).items.every((n) => n.read), isTrue);
  });

  test('hides when the service is down and comes back', () async {
    api.down = true;
    final c = await signedIn();
    expect(c.read(inboxProvider).available, isFalse);

    api.down = false;
    await c.read(inboxProvider.notifier).refreshCount();
    expect(c.read(inboxProvider).available, isTrue);
  });

  test('signing out forgets everything', () async {
    final c = await signedIn();
    await c.read(inboxProvider.notifier).loadLatest();
    await c.read(sessionProvider.notifier).logout();
    expect(c.read(inboxProvider).unread, 0);
    expect(c.read(inboxProvider).items, isEmpty);
  });
}
