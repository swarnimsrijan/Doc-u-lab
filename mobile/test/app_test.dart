import 'package:doculab/app/app.dart';
import 'package:doculab/features/auth/auth.dart';
import 'package:doculab/features/auth/data/auth_api.dart';
import 'package:doculab/features/auth/data/token_store.dart';
import 'package:doculab/features/document/data/document_api.dart';
import 'package:doculab/features/documents/data/documents_api.dart';
import 'package:doculab/features/users/users.dart';
import 'package:doculab/features/notifications/data/notifications_api.dart';
import 'package:doculab/features/notifications/notifications.dart';
import 'package:doculab/features/document/comment_outbox.dart';
import 'package:doculab/shared/api/api_client.dart';
import 'package:doculab/shared/offline/offline_cache.dart';
import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

import 'document_test.dart' show FakeDocumentApi;
import 'notifications_test.dart' show FakeNotificationsApi;
import 'support/fakes.dart';

class FakeDocumentsApi extends DocumentsApi {
  FakeDocumentsApi(this.answer) : super(Dio());

  Future<Object?> Function() answer;

  @override
  Future<Object?> listJson({int page = 0}) => answer();
}

Map<String, dynamic> page(List<Map<String, dynamic>> rows) => {
  'content': rows,
  'page': 0,
  'size': 50,
  'totalElements': rows.length,
  'totalPages': 1,
};

ApiException offline() => ApiException('Could not reach the server.', network: true);

void main() {
  late FakeAuthApi auth;
  late FakeDocumentsApi documents;
  late FakeNotificationsApi notifications;
  late MemoryTokenStore tokens;
  late MemoryOfflineCache cache;

  Future<void> start(WidgetTester tester) async {
    await tester.pumpWidget(ProviderScope(
      overrides: [
        authApiProvider.overrideWithValue(auth),
        tokenStoreProvider.overrideWithValue(tokens),
        offlineCacheProvider.overrideWithValue(cache),
        outboxRetryIntervalProvider.overrideWithValue(null),
        documentsApiProvider.overrideWithValue(documents),
        documentApiProvider.overrideWithValue(FakeDocumentApi()),
        userLookupProvider.overrideWithValue((id) async => 'alice'),
        notificationsApiProvider.overrideWithValue(notifications),
        pollIntervalProvider.overrideWithValue(null),
      ],
      child: const DoculabApp(),
    ));
    await tester.pumpAndSettle();
  }

  Future<void> signIn(WidgetTester tester) async {
    await tester.enterText(find.byKey(const Key('login-identifier')), 'alice');
    await tester.enterText(find.byKey(const Key('login-password')), 'correct-horse');
    await tester.tap(find.byKey(const Key('auth-submit')));
    await tester.pumpAndSettle();
  }

  setUp(() {
    tokens = MemoryTokenStore();
    cache = MemoryOfflineCache();
    auth = FakeAuthApi();
    notifications = FakeNotificationsApi();
    documents = FakeDocumentsApi(() async => page([
      {
        'documentId': 'd1',
        'title': 'Lab plan',
        'type': 'MARKDOWN',
        'ownerId': 'u-alice',
        'myAccess': 'OWNER',
        'currentVersion': 2,
        'createdAt': '2026-12-20T10:00:00Z',
        'updatedAt': '2026-12-20T10:00:00Z',
      },
    ]));
  });

  testWidgets('starts on sign-in and checks the fields first', (tester) async {
    await start(tester);
    expect(find.text('Sign in'), findsWidgets);

    await tester.tap(find.byKey(const Key('auth-submit')));
    await tester.pumpAndSettle();
    expect(find.text('Enter your email or username.'), findsOneWidget);
    expect(find.text('Enter your password.'), findsOneWidget);
  });

  testWidgets('shows the service message when sign-in fails', (tester) async {
    auth.onLogin = (_, _) async => throw rejected(401, 'Invalid email/username or password.');
    await start(tester);

    await tester.enterText(find.byKey(const Key('login-identifier')), 'alice');
    await tester.enterText(find.byKey(const Key('login-password')), 'wrong-password');
    await tester.tap(find.byKey(const Key('auth-submit')));
    await tester.pumpAndSettle();

    expect(find.text('Invalid email/username or password.'), findsOneWidget);
  });

  testWidgets('signing in shows the documents; signing out goes back', (tester) async {
    await start(tester);
    await tester.enterText(find.byKey(const Key('login-identifier')), 'alice');
    await tester.enterText(find.byKey(const Key('login-password')), 'correct-horse');
    await tester.tap(find.byKey(const Key('auth-submit')));
    await tester.pumpAndSettle();

    expect(find.text('Your documents'), findsOneWidget);
    expect(find.text('Lab plan'), findsOneWidget);
    expect(find.textContaining('Markdown · yours'), findsOneWidget);

    await tester.tap(find.byKey(const Key('account-menu')));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Sign out'));
    await tester.pumpAndSettle();
    expect(find.byKey(const Key('login-identifier')), findsOneWidget);
  });

  testWidgets('tapping a document opens it, and back returns to the list', (tester) async {
    await start(tester);
    await tester.enterText(find.byKey(const Key('login-identifier')), 'alice');
    await tester.enterText(find.byKey(const Key('login-password')), 'correct-horse');
    await tester.tap(find.byKey(const Key('auth-submit')));
    await tester.pumpAndSettle();

    await tester.tap(find.text('Lab plan'));
    await tester.pumpAndSettle();
    expect(find.byKey(const Key('document-content')), findsOneWidget);

    await tester.pageBack();
    await tester.pumpAndSettle();
    expect(find.text('Your documents'), findsOneWidget);
  });

  testWidgets('the bell shows the unread count and opens the inbox, then the document', (tester) async {
    await start(tester);
    await tester.enterText(find.byKey(const Key('login-identifier')), 'alice');
    await tester.enterText(find.byKey(const Key('login-password')), 'correct-horse');
    await tester.tap(find.byKey(const Key('auth-submit')));
    await tester.pumpAndSettle();

    expect(find.byKey(const Key('notifications-count')), findsOneWidget);
    expect(find.text('2'), findsOneWidget);
    await tester.tap(find.byKey(const Key('notifications-bell')));
    await tester.pumpAndSettle();

    expect(find.text('bob mentioned you on “Lab plan”'), findsOneWidget);
    expect(find.textContaining('look @alice'), findsOneWidget);
    await tester.tap(find.text('bob mentioned you on “Lab plan”'));
    await tester.pumpAndSettle();

    expect(notifications.marked, ['n1']);
    expect(find.byKey(const Key('document-content')), findsOneWidget);
  });

  testWidgets('no bell when notification-service is down', (tester) async {
    notifications.down = true;
    await start(tester);
    await tester.enterText(find.byKey(const Key('login-identifier')), 'alice');
    await tester.enterText(find.byKey(const Key('login-password')), 'correct-horse');
    await tester.tap(find.byKey(const Key('auth-submit')));
    await tester.pumpAndSettle();

    expect(find.text('Your documents'), findsOneWidget);
    expect(find.byKey(const Key('notifications-bell')), findsNothing);
  });

  testWidgets('a failing list offers to try again', (tester) async {
    documents.answer = () async => throw offline();
    await start(tester);
    await tester.enterText(find.byKey(const Key('login-identifier')), 'alice');
    await tester.enterText(find.byKey(const Key('login-password')), 'correct-horse');
    await tester.tap(find.byKey(const Key('auth-submit')));
    await tester.pumpAndSettle();

    expect(find.text('Could not reach the server.'), findsOneWidget);
    documents.answer = () async => page([]);
    await tester.tap(find.text('Try again'));
    await tester.pumpAndSettle();
    expect(find.textContaining('No documents yet'), findsOneWidget);
  });

  testWidgets('register checks the same rules as the server', (tester) async {
    await start(tester);
    await tester.tap(find.text('New here? Create an account'));
    await tester.pumpAndSettle();

    await tester.enterText(find.byKey(const Key('register-email')), 'not-an-email');
    await tester.enterText(find.byKey(const Key('register-username')), 'a!');
    await tester.enterText(find.byKey(const Key('register-password')), 'short');
    await tester.tap(find.byKey(const Key('auth-submit')));
    await tester.pumpAndSettle();

    expect(find.text('Enter a valid email.'), findsOneWidget);
    expect(find.text('Use 3–25 letters, digits or _.'), findsOneWidget);
    expect(find.text('Use 8–64 characters.'), findsOneWidget);
  });

  testWidgets('offline, the list shows the copy saved last time', (tester) async {
    await start(tester);
    await signIn(tester);
    expect(find.text('Lab plan'), findsOneWidget);
    expect(find.byKey(const Key('offline-banner')), findsNothing);

    documents.answer = () async => throw offline();
    await tester.fling(find.text('Lab plan'), const Offset(0, 400), 1000);
    await tester.pumpAndSettle();
    expect(find.text('Lab plan'), findsOneWidget);
    expect(find.byKey(const Key('offline-banner')), findsOneWidget);
  });

  testWidgets('launching without a network opens on the cached documents', (tester) async {
    // Signed in earlier: a refresh token, the profile and a cached list are on the phone.
    tokens.value = 'refresh-1';
    tokens.user = authResult().user.toJson();
    await cache.claim('u-alice');
    await cache.write('documents', page([
      {'documentId': 'd1', 'title': 'Cached plan', 'type': 'MARKDOWN', 'ownerId': 'u-alice', 'myAccess': 'OWNER',
       'currentVersion': 2, 'createdAt': '2026-12-20T10:00:00Z', 'updatedAt': '2026-12-20T10:00:00Z'},
    ]));
    cache.userId = null; // a fresh launch hasn't claimed anyone yet
    auth.onRefresh = (_) async => throw offline();
    documents.answer = () async => throw offline();

    await start(tester);
    expect(find.text('Your documents'), findsOneWidget);
    expect(find.text('Cached plan'), findsOneWidget);
    expect(find.byKey(const Key('offline-banner')), findsOneWidget);
    expect(tokens.value, 'refresh-1'); // kept for when the network is back
  });

  testWidgets('a rejected refresh at launch still signs out', (tester) async {
    tokens.value = 'revoked';
    tokens.user = authResult().user.toJson();
    auth.onRefresh = (_) async => throw rejected(401);
    await start(tester);
    expect(find.byKey(const Key('login-identifier')), findsOneWidget);
    expect(tokens.user, isNull);
  });

  testWidgets('signing out deletes what was kept on the phone', (tester) async {
    await start(tester);
    await signIn(tester);
    expect(cache.users['u-alice']?.keys, contains('documents'));
    expect(tokens.user, isNotNull);

    await tester.tap(find.byKey(const Key('account-menu')));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Sign out'));
    await tester.pumpAndSettle();
    expect(cache.users, isEmpty);
    expect(tokens.user, isNull);
  });
}
