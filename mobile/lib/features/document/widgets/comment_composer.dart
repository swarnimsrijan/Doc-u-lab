import 'package:material_ui/material_ui.dart';

import '../../../shared/api/api_client.dart';
import '../models.dart';

/// Writes a new comment, or a reply when [replyingTo] is set. Returns errors to show inline.
class CommentComposer extends StatefulWidget {
  const CommentComposer({super.key, required this.onSend, this.replyingTo, this.onCancelReply});

  final Future<void> Function(String text, CommentType type) onSend;
  final String? replyingTo;
  final VoidCallback? onCancelReply;

  @override
  State<CommentComposer> createState() => _CommentComposerState();
}

class _CommentComposerState extends State<CommentComposer> {
  final _text = TextEditingController();
  CommentType _type = CommentType.doubt;
  bool _busy = false;
  String? _error;

  @override
  void dispose() {
    _text.dispose();
    super.dispose();
  }

  Future<void> _send() async {
    final text = _text.text.trim();
    if (text.isEmpty) return;
    setState(() {
      _busy = true;
      _error = null;
    });
    try {
      await widget.onSend(text, _type);
      _text.clear();
    } on ApiException catch (e) {
      _error = e.message;
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    return Material(
      color: theme.colorScheme.surfaceContainerLowest,
      child: SafeArea(
        top: false,
        child: Padding(
          padding: const EdgeInsets.fromLTRB(12, 8, 8, 8),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              if (widget.replyingTo != null)
                Row(children: [
                  Expanded(child: Text('Replying to ${widget.replyingTo}', style: theme.textTheme.labelMedium)),
                  IconButton(
                    key: const Key('cancel-reply'),
                    tooltip: 'Cancel reply',
                    icon: const Icon(Icons.close, size: 18),
                    onPressed: widget.onCancelReply,
                  ),
                ])
              else
                Wrap(
                  spacing: 6,
                  children: [
                    for (final type in CommentType.values)
                      ChoiceChip(
                        label: Text(type.label),
                        selected: _type == type,
                        onSelected: (_) => setState(() => _type = type),
                      ),
                  ],
                ),
              if (_error != null)
                Padding(
                  padding: const EdgeInsets.only(top: 4),
                  child: Text(_error!, style: TextStyle(color: theme.colorScheme.error)),
                ),
              Row(
                crossAxisAlignment: CrossAxisAlignment.end,
                children: [
                  Expanded(
                    child: TextField(
                      key: const Key('comment-text'),
                      controller: _text,
                      minLines: 1,
                      maxLines: 5,
                      maxLength: maxCommentLength,
                      decoration: InputDecoration(
                        hintText: widget.replyingTo == null ? 'Add a comment' : 'Write a reply',
                        counterText: '',
                      ),
                    ),
                  ),
                  IconButton(
                    key: const Key('comment-send'),
                    tooltip: 'Send',
                    onPressed: _busy ? null : _send,
                    icon: const Icon(Icons.send),
                  ),
                ],
              ),
            ],
          ),
        ),
      ),
    );
  }
}
