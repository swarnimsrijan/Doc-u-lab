import 'package:material_ui/material_ui.dart';

import '../../../shared/format/dates.dart';
import '../models.dart';

/// One comment in the flattened thread, indented by depth (capped so deep threads stay readable).
class CommentTile extends StatelessWidget {
  const CommentTile({super.key, required this.comment, required this.depth, required this.author, this.onReply});

  static const maxIndent = 4;

  final CommentNode comment;
  final int depth;
  final String author;
  final VoidCallback? onReply;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final muted = theme.colorScheme.onSurfaceVariant;
    return Padding(
      key: Key('comment-${comment.commentId}'),
      padding: EdgeInsets.fromLTRB(16 + 16.0 * (depth < maxIndent ? depth : maxIndent), 10, 8, 4),
      child: Container(
        padding: depth > 0 ? const EdgeInsets.only(left: 10) : EdgeInsets.zero,
        decoration: depth > 0
            ? BoxDecoration(border: Border(left: BorderSide(color: theme.colorScheme.outline, width: 2)))
            : null,
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Wrap(
              spacing: 8,
              crossAxisAlignment: WrapCrossAlignment.center,
              children: [
                Text(author, style: theme.textTheme.labelLarge),
                if (depth == 0)
                  Text(comment.type.label.toUpperCase(),
                      style: theme.textTheme.labelSmall?.copyWith(color: theme.colorScheme.primary, letterSpacing: 0.8)),
                Text(formatRelative(comment.createdAt) + (comment.edited ? ' · edited' : ''),
                    style: theme.textTheme.labelSmall?.copyWith(color: muted)),
              ],
            ),
            const SizedBox(height: 4),
            comment.deleted
                ? Text('This comment was deleted.', style: theme.textTheme.bodyMedium?.copyWith(color: muted, fontStyle: FontStyle.italic))
                : SelectableText(comment.text, style: theme.textTheme.bodyMedium),
            if (onReply != null && !comment.deleted)
              Align(
                alignment: Alignment.centerLeft,
                child: TextButton(onPressed: onReply, child: const Text('Reply')),
              ),
          ],
        ),
      ),
    );
  }
}
