import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';

import '../inbox_controller.dart';
import '../models.dart';

/// App-bar bell with the unread count. Hidden while notification-service is unavailable.
class NotificationBell extends ConsumerWidget {
  const NotificationBell({super.key, required this.onOpen});

  final VoidCallback onOpen;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final inbox = ref.watch(inboxProvider);
    if (!inbox.available) return const SizedBox.shrink();
    final text = badgeText(inbox.unread);
    return IconButton(
      key: const Key('notifications-bell'),
      tooltip: inbox.unread > 0 ? 'Notifications, ${inbox.unread} unread' : 'Notifications',
      onPressed: onOpen,
      icon: Badge(
        isLabelVisible: text.isNotEmpty,
        label: Text(text, key: const Key('notifications-count')),
        child: const Icon(Icons.notifications_outlined),
      ),
    );
  }
}
