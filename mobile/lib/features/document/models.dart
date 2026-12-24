import '../documents/documents.dart';

/// A document with its content (document-service `DocumentDetail`).
class DocumentDetail {
  const DocumentDetail({
    required this.documentId,
    required this.title,
    required this.type,
    required this.ownerId,
    required this.access,
    required this.currentVersion,
    required this.updatedAt,
    required this.content,
  });

  final String documentId;
  final String title;
  final DocumentType type;
  final String ownerId;
  final Access access;
  final int currentVersion;
  final DateTime updatedAt;
  final String content;

  factory DocumentDetail.fromJson(Object? json) {
    final map = json as Map<String, dynamic>;
    final summary = DocumentSummary.fromJson(map);
    return DocumentDetail(
      documentId: summary.documentId,
      title: summary.title,
      type: summary.type,
      ownerId: summary.ownerId,
      access: summary.access,
      currentVersion: summary.currentVersion,
      updatedAt: summary.updatedAt,
      content: map['content'] as String? ?? '',
    );
  }
}

enum CommentType {
  doubt('Doubt'),
  suggestion('Suggestion'),
  bug('Bug'),
  conflict('Conflict');

  const CommentType(this.label);

  final String label;

  static CommentType parse(String? value) =>
      values.firstWhere((t) => t.name.toUpperCase() == value, orElse: () => CommentType.doubt);

  String get wire => name.toUpperCase();
}

/// One comment and its replies (comment-service `CommentNode`).
class CommentNode {
  const CommentNode({
    required this.commentId,
    required this.commenterId,
    required this.type,
    required this.text,
    required this.deleted,
    required this.edited,
    required this.createdAt,
    required this.replies,
  });

  final String commentId;
  final String commenterId;
  final CommentType type;
  final String text;
  final bool deleted;
  final bool edited;
  final DateTime createdAt;
  final List<CommentNode> replies;

  factory CommentNode.fromJson(Map<String, dynamic> json) => CommentNode(
    commentId: json['commentId'] as String,
    commenterId: json['commenterId'] as String,
    type: CommentType.parse(json['type'] as String?),
    text: json['text'] as String? ?? '',
    deleted: json['deleted'] as bool? ?? false,
    edited: json['edited'] as bool? ?? false,
    createdAt: DateTime.parse(json['createdAt'] as String),
    replies: (json['replies'] as List? ?? const []).cast<Map<String, dynamic>>().map(CommentNode.fromJson).toList(),
  );

  /// This comment and all replies, depth first, with their depth (for indenting).
  Iterable<(CommentNode, int)> flatten([int depth = 0]) sync* {
    yield (this, depth);
    for (final reply in replies) {
      yield* reply.flatten(depth + 1);
    }
  }

  /// Everyone who wrote in this thread.
  Iterable<String> get authors => flatten().map((e) => e.$1.commenterId);
}

/// Same limit as comment-service.
const maxCommentLength = 5000;
