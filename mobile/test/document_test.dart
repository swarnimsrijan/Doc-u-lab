import 'package:dio/dio.dart';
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

  @override
  Future<DocumentDetail> get(String id) async => DocumentDetail.fromJson({
    'documentId': id,
    'title': 'Lab plan',
    'type': 'MARKDOWN',
    'ownerId': 'u-alice',
    'myAccess': 'EDITOR',
    'currentVersion': 3,
    'createdAt': '2026-12-20T10:00:00Z',
    'updatedAt': '2026-12-20T10:00:00Z',
    'content': '# Plan\n\n- step one',
  });

  @override
  Future<List<CommentNode>> thread(String id) async => thread_.map(CommentNode.fromJson).toList();

  @override
  Future<void> comment(String id, String text, CommentType type) async {
    sent.add('comment:${type.wire}:$text');
    thread_ = [...thread_, commentJson('c-new', 'u-bob', text)];
  }

  @override
  Future<void> reply(String id, String commentId, String text) async => sent.add('reply:$commentId:$text');

}

void main() {
  late FakeDocumentApi api;
  final lookups = <String>[];

  Future<void> open(WidgetTester tester) async {
    await tester.pumpWidget(ProviderScope(
      overrides: [
        documentApiProvider.overrideWithValue(api),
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
}
