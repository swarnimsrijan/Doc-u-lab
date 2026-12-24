import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';

import '../../shared/format/dates.dart';
import '../../shared/widgets/widgets.dart';
import 'inbox_controller.dart';

/// The latest 20 notifications. Opening one marks it read and goes to its document.
class InboxScreen extends ConsumerStatefulWidget {
  const InboxScreen({super.key, required this.onOpenDocument});

  final void Function(String documentId) onOpenDocument;

  @override
  ConsumerState<InboxScreen> createState() => _InboxScreenState();
}

class _InboxScreenState extends ConsumerState<InboxScreen> {
  @override
  void initState() {
    super.initState();
    Future.microtask(() => ref.read(inboxProvider.notifier).loadLatest());
  }

  @override
  Widget build(BuildContext context) {
    final inbox = ref.watch(inboxProvider);
    final controller = ref.read(inboxProvider.notifier);
    final theme = Theme.of(context);
    return Scaffold(
      appBar: AppBar(
        title: const Text('Notifications'),
        actions: [
          if (inbox.unread > 0)
            TextButton(key: const Key('notifications-read-all'), onPressed: controller.markAllRead, child: const Text('Mark all read')),
        ],
      ),
      body: RefreshIndicator(
        onRefresh: controller.loadLatest,
        child: inbox.loading && inbox.items.isEmpty
            ? const Center(child: CircularProgressIndicator())
            : inbox.error != null && inbox.items.isEmpty
            ? ListView(children: [
                const SizedBox(height: 48),
                StatusMessage(icon: Icons.cloud_off_outlined, message: inbox.error!, actionLabel: 'Try again', onAction: controller.loadLatest),
              ])
            : inbox.items.isEmpty
            ? ListView(children: const [
                SizedBox(height: 48),
                StatusMessage(icon: Icons.notifications_none, message: 'Nothing yet. Shares, comments and mentions show up here.'),
              ])
            : ListView.separated(
                itemCount: inbox.items.length,
                separatorBuilder: (_, _) => const Divider(height: 1),
                itemBuilder: (_, i) {
                  final n = inbox.items[i];
                  return ListTile(
                    key: Key('notification-${n.notificationId}'),
                    tileColor: n.read ? null : theme.colorScheme.primaryContainer,
                    leading: Icon(
                      n.read ? Icons.circle_outlined : Icons.circle,
                      size: 10,
                      color: n.read ? theme.colorScheme.outline : theme.colorScheme.primary,
                      semanticLabel: n.read ? null : 'unread',
                    ),
                    title: Text(n.summary),
                    subtitle: Text(
                      [if (n.excerpt != null) n.excerpt!, formatRelative(n.createdAt)].join('\n'),
                      maxLines: 3,
                      overflow: TextOverflow.ellipsis,
                    ),
                    onTap: () async {
                      await controller.markRead(n);
                      if (n.documentId != null) widget.onOpenDocument(n.documentId!);
                    },
                  );
                },
              ),
      ),
    );
  }
}
