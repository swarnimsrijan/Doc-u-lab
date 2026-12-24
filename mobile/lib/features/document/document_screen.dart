import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';

import '../../shared/api/api_client.dart';
import '../../shared/format/dates.dart';
import '../../shared/widgets/widgets.dart';
import '../users/users.dart';
import 'comment_outbox.dart';
import 'document_providers.dart';
import 'models.dart';
import 'widgets/comment_composer.dart';
import 'widgets/comment_tile.dart';

/// One document: its content (read-only; live editing is in the web app) and its comments.
class DocumentScreen extends ConsumerWidget {
  const DocumentScreen({super.key, required this.documentId});

  final String documentId;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final document = ref.watch(documentProvider(documentId));
    // Load the comments with the document, so both are on the phone for reading offline later.
    ref.listen(threadProvider(documentId), (_, _) {});
    return DefaultTabController(
      length: 2,
      child: Scaffold(
        appBar: AppBar(
          title: Text(document.value?.value.title ?? 'Document', maxLines: 1, overflow: TextOverflow.ellipsis),
          bottom: const TabBar(tabs: [Tab(text: 'Document'), Tab(text: 'Comments')]),
        ),
        body: document.when(
          loading: () => const Center(child: CircularProgressIndicator()),
          error: (e, _) => StatusMessage(
            icon: Icons.cloud_off_outlined,
            message: ApiException.from(e).message,
            actionLabel: 'Try again',
            onAction: () => ref.invalidate(documentProvider(documentId)),
          ),
          data: (loaded) => Column(children: [
            if (loaded.offlineSince != null) OfflineBanner(savedAt: loaded.offlineSince!),
            Expanded(child: TabBarView(children: [_Content(loaded.value), _Comments(documentId)])),
          ]),
        ),
      ),
    );
  }
}

class _Content extends StatelessWidget {
  const _Content(this.doc);

  final DocumentDetail doc;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    return ListView(
      padding: const EdgeInsets.all(16),
      children: [
        Text('${doc.type.label} · ${doc.access.name} · v${doc.currentVersion} · ${formatRelative(doc.updatedAt)}',
            style: theme.textTheme.labelMedium?.copyWith(color: theme.colorScheme.onSurfaceVariant)),
        const SizedBox(height: 12),
        if (doc.content.isEmpty)
          const StatusMessage(message: 'This document is empty.')
        else
          SelectableText(
            doc.content,
            key: const Key('document-content'),
            style: theme.textTheme.bodyMedium?.copyWith(fontFamily: 'monospace', height: 1.45),
          ),
      ],
    );
  }
}

class _Comments extends ConsumerStatefulWidget {
  const _Comments(this.documentId);

  final String documentId;

  @override
  ConsumerState<_Comments> createState() => _CommentsState();
}

class _CommentsState extends ConsumerState<_Comments> {
  CommentNode? _replyTo;

  @override
  void initState() {
    super.initState();
    // Comments queued earlier (maybe on another screen) get another try when the thread opens.
    Future.microtask(() => ref.read(commentOutboxProvider.notifier).flush());
  }

  /// Throws [ApiException] when comment-service refuses it, so the composer shows why.
  Future<void> _send(String text, CommentType type) async {
    final parent = _replyTo;
    final outcome = await ref.read(commentOutboxProvider.notifier).submit(
      documentId: widget.documentId,
      parentId: parent?.commentId,
      text: text,
      type: parent?.type ?? type,
    );
    if (!mounted) return;
    setState(() => _replyTo = null);
    if (outcome == SubmitOutcome.queued) {
      ScaffoldMessenger.of(context).showSnackBar(const SnackBar(
        content: Text('Saved on this phone. It will be posted when you are back online.'),
      ));
    } else {
      ref.invalidate(threadProvider(widget.documentId));
    }
  }

  @override
  Widget build(BuildContext context) {
    final thread = ref.watch(threadProvider(widget.documentId));
    final names = ref.watch(usernamesProvider.notifier);
    ref.watch(usernamesProvider);
    final waiting = ref.watch(commentOutboxProvider).where((c) => c.documentId == widget.documentId).toList();
    // Posted in the background (back online): the thread has them now.
    ref.listen(commentOutboxProvider, (before, now) {
      int sendable(List<QueuedComment>? items) =>
          (items ?? const []).where((c) => c.documentId == widget.documentId && c.error == null).length;
      if (sendable(now) < sendable(before)) ref.invalidate(threadProvider(widget.documentId));
    });
    return Column(
      children: [
        Expanded(
          child: RefreshIndicator(
            onRefresh: () => ref.refresh(threadProvider(widget.documentId).future),
            child: thread.when(
              loading: () => const Center(child: CircularProgressIndicator()),
              error: (e, _) => StatusMessage(
                icon: Icons.cloud_off_outlined,
                message: ApiException.from(e).message,
                actionLabel: 'Try again',
                onAction: () => ref.invalidate(threadProvider(widget.documentId)),
              ),
              data: (loaded) {
                final rows = loaded.value.expand((c) => c.flatten()).toList();
                final header = <Widget>[
                  if (loaded.offlineSince != null) OfflineBanner(savedAt: loaded.offlineSince!),
                  for (final item in waiting) _WaitingComment(item),
                ];
                if (rows.isEmpty) {
                  return ListView(children: [
                    ...header,
                    if (waiting.isEmpty) ...const [
                      SizedBox(height: 48),
                      StatusMessage(icon: Icons.forum_outlined, message: 'No comments yet. Start the discussion.'),
                    ],
                  ]);
                }
                return ListView.builder(
                  padding: const EdgeInsets.only(bottom: 8),
                  itemCount: header.length + rows.length,
                  itemBuilder: (_, i) {
                    if (i < header.length) return header[i];
                    final (comment, depth) = rows[i - header.length];
                    return CommentTile(
                      comment: comment,
                      depth: depth,
                      author: names.of(comment.commenterId),
                      onReply: () => setState(() => _replyTo = comment),
                    );
                  },
                );
              },
            ),
          ),
        ),
        CommentComposer(
          key: ValueKey(_replyTo?.commentId),
          onSend: _send,
          replyingTo: _replyTo == null ? null : names.of(_replyTo!.commenterId),
          onCancelReply: () => setState(() => _replyTo = null),
        ),
      ],
    );
  }
}

/// A comment written offline, not posted yet (or refused later, with the reason).
class _WaitingComment extends ConsumerWidget {
  const _WaitingComment(this.item);

  final QueuedComment item;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final theme = Theme.of(context);
    final outbox = ref.read(commentOutboxProvider.notifier);
    return Card(
      key: Key('waiting-${item.key}'),
      margin: const EdgeInsets.fromLTRB(12, 8, 12, 0),
      color: item.error == null ? theme.colorScheme.secondaryContainer : theme.colorScheme.errorContainer,
      child: ListTile(
        title: Text(item.text, maxLines: 4, overflow: TextOverflow.ellipsis),
        subtitle: Text(item.error == null
            ? '${item.parentId == null ? item.type.label : 'Reply'} · waiting for the network'
            : 'Not sent: ${item.error}'),
        trailing: Row(mainAxisSize: MainAxisSize.min, children: [
          if (item.error == null)
            IconButton(tooltip: 'Try now', icon: const Icon(Icons.refresh), onPressed: outbox.flush),
          IconButton(tooltip: 'Discard', icon: const Icon(Icons.delete_outline), onPressed: () => outbox.discard(item.key)),
        ]),
      ),
    );
  }
}
