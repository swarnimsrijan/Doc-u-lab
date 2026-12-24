import 'package:dio/dio.dart';
import 'package:doculab/features/auth/auth.dart';
import 'package:doculab/features/auth/data/token_store.dart';
import 'package:doculab/features/document/comment_outbox.dart';
import 'package:doculab/shared/api/api_client.dart';
import 'package:doculab/shared/offline/offline_cache.dart';
import 'package:doculab/features/document/data/document_api.dart';
import 'package:doculab/features/document/document.dart';
import 'package:doculab/features/document/models.dart';
import 'package:doculab/features/users/users.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

Map<String, dynamic> commentJson(String id, String author, String text, {List<Map<String, dynamic>> replies = const [], bool deleted = false}) => {
  'commentId': id,
  'parentId': null,
  'commenterId': author,
  'type': 'SUGGESTION',
  'text': text,
  'deleted': deleted,
  'edited': false,
  'createdAt': '2026-12-24T09:00:00Z',
  'replies': replies,
};

class FakeDocumentApi extends DocumentApi {
  FakeDocumentApi() : super(Dio());

  List<Map<String, dynamic>> thread_ = [];
  final sent = <String>[];
  final keys = <String?>[];

  /// No network: every call fails like an unreachable server.
  bool offline = false;

  /// Comment-service refuses new comments with this status.
  int? refuseWith;

  void _check() {
    if (offline) throw ApiException('Could not reach the server.', network: true);
  }

  @override
  Future<Object?> getJson(String id) async {
    _check();
    return {
    'documentId': id,
    'title': 'Lab plan',
    'type': 'MARKDOWN',
    'ownerId': 'u-alice',
    'myAccess': 'EDITOR',
    'currentVersion': 3,
    'createdAt': '2026-12-20T10:00:00Z',
    'updatedAt': '2026-12-20T10:00:00Z',
    'content': '# Plan\n\n- step one',
    };
  }

  @override
  Future<Object?> threadJson(String id) async {
    _check();
    return thread_;
  }

  @override
  Future<void> comment(String id, String text, CommentType type, {String? idempotencyKey}) async {
    _check();
    if (refuseWith != null) throw ApiException('No access.', status: refuseWith);
    keys.add(idempotencyKey);
    sent.add('comment:${type.wire}:$text');
    thread_ = [...thread_, commentJson('c-new', 'u-bob', text)];
  }

  @override
  Future<void> reply(String id, String commentId, String text, {String? idempotencyKey}) async {
    _check();
    keys.add(idempotencyKey);
    sent.add('reply:$commentId:$text');
  }

}

void main() {
  late FakeDocumentApi api;
  late MemoryOfflineCache cache;
  final lookups = <String>[];

  Future<void> open(WidgetTester tester) async {
    final tokens = MemoryTokenStore();
    await tester.pumpWidget(ProviderScope(
      overrides: [
        documentApiProvider.overrideWithValue(api),
        offlineCacheProvider.overrideWithValue(cache),
        tokenStoreProvider.overrideWithValue(tokens),
        outboxRetryIntervalProvider.overrideWithValue(null),
        userLookupProvider.overrideWithValue((id) async {
          lookups.add(id);
          return {'u-alice': 'alice', 'u-bob': 'bob'}[id] ?? (throw StateError('unknown'));
        }),
      ],
      child: const MaterialApp(home: DocumentScreen(documentId: 'd1')),
    ));
    await tester.pumpAndSettle();
  }

  setUp(() {
    cache = MemoryOfflineCache()..userId = 'u-alice';
    api = FakeDocumentApi();
    lookups.clear();
  });

  test('a thread flattens depth first with depths', () {
    final node = CommentNode.fromJson(commentJson('a', 'u1', 'top', replies: [
      commentJson('b', 'u2', 'r1', replies: [commentJson('c', 'u1', 'r1.1')]),
      commentJson('d', 'u3', 'r2'),
    ]));
    expect(node.flatten().map((e) => '${e.$1.commentId}${e.$2}'), ['a0', 'b1', 'c2', 'd1']);
    expect(node.authors.toSet(), {'u1', 'u2', 'u3'});
  });

  testWidgets('shows the content read-only with its details', (tester) async {
    await open(tester);
    expect(find.text('Lab plan'), findsOneWidget);
    expect(find.textContaining('Markdown · editor · v3'), findsOneWidget);
    expect(find.byKey(const Key('document-content')), findsOneWidget);
    expect(find.byType(TextField), findsNothing);
  });

  testWidgets('lists comments with names, once per author', (tester) async {
    api.thread_ = [
      commentJson('c1', 'u-alice', 'Use a table here', replies: [commentJson('c2', 'u-bob', 'Agreed')]),
      commentJson('c3', 'u-alice', 'gone', deleted: true),
    ];
    await open(tester);
    await tester.tap(find.text('Comments'));
    await tester.pumpAndSettle();

    expect(find.text('Use a table here'), findsOneWidget);
    expect(find.text('Agreed'), findsOneWidget);
    expect(find.text('alice'), findsNWidgets(2));
    expect(find.text('bob'), findsOneWidget);
    expect(find.text('This comment was deleted.'), findsOneWidget);
    expect(find.text('gone'), findsNothing);
    expect(lookups..sort(), ['u-alice', 'u-bob']);
  });

  testWidgets('adds a comment with its type and shows it', (tester) async {
    await open(tester);
    await tester.tap(find.text('Comments'));
    await tester.pumpAndSettle();
    expect(find.textContaining('No comments yet'), findsOneWidget);

    await tester.tap(find.text('Bug'));
    await tester.enterText(find.byKey(const Key('comment-text')), '  Typo in step one  ');
    await tester.tap(find.byKey(const Key('comment-send')));
    await tester.pumpAndSettle();

    expect(api.sent, ['comment:BUG:Typo in step one']);
    expect(find.text('Typo in step one'), findsOneWidget);
  });

  testWidgets('replies go to the chosen comment', (tester) async {
    api.thread_ = [commentJson('c1', 'u-alice', 'Use a table here')];
    await open(tester);
    await tester.tap(find.text('Comments'));
    await tester.pumpAndSettle();

    await tester.tap(find.text('Reply'));
    await tester.pumpAndSettle();
    expect(find.text('Replying to alice'), findsOneWidget);

    await tester.enterText(find.byKey(const Key('comment-text')), 'Done');
    await tester.tap(find.byKey(const Key('comment-send')));
    await tester.pumpAndSettle();
    expect(api.sent, ['reply:c1:Done']);
    expect(find.text('Replying to alice'), findsNothing);
  });

  testWidgets('offline it shows the copy saved last time, marked as such', (tester) async {
    api.thread_ = [commentJson('c1', 'u-alice', 'Use a table here')];
    await open(tester);
    expect(find.byKey(const Key('offline-banner')), findsNothing);
    await tester.pumpWidget(const SizedBox()); // leave the screen

    api.offline = true;
    await open(tester);
    expect(find.byKey(const Key('offline-banner')), findsWidgets);
    expect(find.byKey(const Key('document-content')), findsOneWidget);
    await tester.tap(find.text('Comments'));
    await tester.pumpAndSettle();
    expect(find.text('Use a table here'), findsOneWidget);
  });

  testWidgets('never opened before and offline: says it cannot be reached', (tester) async {
    api.offline = true;
    await open(tester);
    expect(find.text('Could not reach the server.'), findsOneWidget);
  });

  testWidgets('a comment written offline waits, then is posted once with its key', (tester) async {
    await open(tester);
    await tester.tap(find.text('Comments'));
    await tester.pumpAndSettle();

    api.offline = true;
    await tester.enterText(find.byKey(const Key('comment-text')), 'From the tunnel');
    await tester.tap(find.byKey(const Key('comment-send')));
    await tester.pumpAndSettle();
    expect(find.textContaining('waiting for the network'), findsOneWidget);
    expect(find.textContaining('Saved on this phone'), findsOneWidget);
    expect((cache.users['u-alice']!['comment-outbox']!.data as List), hasLength(1));
    expect(api.sent, isEmpty);

    api.offline = false;
    await tester.tap(find.byTooltip('Try now'));
    await tester.pumpAndSettle();
    expect(api.sent, ['comment:DOUBT:From the tunnel']);
    expect(api.keys.single, matches(RegExp(r'^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$')));
    expect(find.textContaining('waiting for the network'), findsNothing);
    expect(find.text('From the tunnel'), findsOneWidget); // now in the thread
    expect((cache.users['u-alice']!['comment-outbox']!.data as List), isEmpty);
  });

  testWidgets('a queued comment refused later stays with the reason until discarded', (tester) async {
    await open(tester);
    await tester.tap(find.text('Comments'));
    await tester.pumpAndSettle();
    api.offline = true;
    await tester.enterText(find.byKey(const Key('comment-text')), 'Too late');
    await tester.tap(find.byKey(const Key('comment-send')));
    await tester.pumpAndSettle();

    api
      ..offline = false
      ..refuseWith = 404;
    await tester.tap(find.byTooltip('Try now'));
    await tester.pumpAndSettle();
    expect(find.text('Not sent: No access.'), findsOneWidget);
    await tester.tap(find.byTooltip('Discard'));
    await tester.pumpAndSettle();
    expect(find.textContaining('Too late'), findsNothing);
  });

  testWidgets('a comment refused right away stays in the box with the reason', (tester) async {
    await open(tester);
    await tester.tap(find.text('Comments'));
    await tester.pumpAndSettle();
    api.refuseWith = 403;
    await tester.enterText(find.byKey(const Key('comment-text')), 'Nope');
    await tester.tap(find.byKey(const Key('comment-send')));
    await tester.pumpAndSettle();
    expect(find.text('No access.'), findsOneWidget);
    expect(find.textContaining('waiting for the network'), findsNothing);
  });
}
