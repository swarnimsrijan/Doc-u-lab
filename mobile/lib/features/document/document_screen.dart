import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';

import '../../shared/api/api_client.dart';
import '../../shared/format/dates.dart';
import '../../shared/widgets/widgets.dart';
import '../users/users.dart';
import 'data/document_api.dart';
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
    return DefaultTabController(
      length: 2,
      child: Scaffold(
        appBar: AppBar(
          title: Text(document.value?.title ?? 'Document', maxLines: 1, overflow: TextOverflow.ellipsis),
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
          data: (doc) => TabBarView(children: [_Content(doc), _Comments(documentId)]),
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

  Future<void> _send(String text, CommentType type) async {
    final api = ref.read(documentApiProvider);
    final parent = _replyTo;
    if (parent == null) {
      await api.comment(widget.documentId, text, type);
    } else {
      await api.reply(widget.documentId, parent.commentId, text);
    }
    if (mounted) setState(() => _replyTo = null);
    ref.invalidate(threadProvider(widget.documentId));
  }

  @override
  Widget build(BuildContext context) {
    final thread = ref.watch(threadProvider(widget.documentId));
    final names = ref.watch(usernamesProvider.notifier);
    ref.watch(usernamesProvider);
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
              data: (comments) {
                final rows = comments.expand((c) => c.flatten()).toList();
                if (rows.isEmpty) {
                  return ListView(children: const [
                    SizedBox(height: 48),
                    StatusMessage(icon: Icons.forum_outlined, message: 'No comments yet. Start the discussion.'),
                  ]);
                }
                return ListView.builder(
                  padding: const EdgeInsets.only(bottom: 8),
                  itemCount: rows.length,
                  itemBuilder: (_, i) {
                    final (comment, depth) = rows[i];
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
