enum NotificationType {
  documentShared('DOCUMENT_SHARED'),
  commentAdded('COMMENT_ADDED'),
  commentReply('COMMENT_REPLY'),
  mention('MENTION'),
  other('');

  const NotificationType(this.wire);

  final String wire;

  static NotificationType parse(String? value) =>
      values.firstWhere((t) => t.wire == value && t != other, orElse: () => other);
}

/// One in-app notification (notification-service).
class AppNotification {
  const AppNotification({
    required this.notificationId,
    required this.type,
    required this.actorName,
    required this.documentId,
    required this.documentTitle,
    required this.excerpt,
    required this.createdAt,
    required this.read,
  });

  final String notificationId;
  final NotificationType type;
  final String? actorName;
  final String? documentId;
  final String? documentTitle;
  final String? excerpt;
  final DateTime createdAt;
  final bool read;

  factory AppNotification.fromJson(Map<String, dynamic> json) => AppNotification(
    notificationId: json['notificationId'] as String,
    type: NotificationType.parse(json['type'] as String?),
    actorName: json['actorName'] as String?,
    documentId: json['documentId'] as String?,
    documentTitle: json['documentTitle'] as String?,
    excerpt: json['excerpt'] as String?,
    createdAt: DateTime.parse(json['createdAt'] as String),
    read: json['read'] as bool? ?? false,
  );

  AppNotification markedRead() => AppNotification(
    notificationId: notificationId,
    type: type,
    actorName: actorName,
    documentId: documentId,
    documentTitle: documentTitle,
    excerpt: excerpt,
    createdAt: createdAt,
    read: true,
  );

  /// One line saying what happened; the same wording as the web.
  String get summary {
    final who = actorName ?? 'Someone';
    final what = documentTitle == null ? 'a document' : '“$documentTitle”';
    return switch (type) {
      NotificationType.documentShared => '$who shared $what with you',
      NotificationType.mention => '$who mentioned you on $what',
      NotificationType.commentReply => '$who replied to your comment on $what',
      NotificationType.commentAdded => '$who commented on $what',
      NotificationType.other => '$who did something on $what',
    };
  }
}

/// Badge text: nothing for 0, "99+" past 99.
String badgeText(int unread) => unread <= 0 ? '' : (unread > 99 ? '99+' : '$unread');
