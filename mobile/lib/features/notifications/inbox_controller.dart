import 'dart:async';

import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';

import '../../shared/api/api_client.dart';
import '../auth/auth.dart';
import 'data/notifications_api.dart';
import 'models.dart';

/// How often the unread count is refreshed while the app is in the foreground; null turns
/// polling off (tests).
final pollIntervalProvider = Provider<Duration?>((ref) => const Duration(seconds: 30));

class Inbox {
  const Inbox({this.available = true, this.unread = 0, this.items = const [], this.loading = false, this.error});

  /// False when notification-service can't be reached: the bell hides instead of erroring.
  final bool available;
  final int unread;
  final List<AppNotification> items;
  final bool loading;
  final String? error;

  Inbox copyWith({bool? available, int? unread, List<AppNotification>? items, bool? loading, String? error}) => Inbox(
    available: available ?? this.available,
    unread: unread ?? this.unread,
    items: items ?? this.items,
    loading: loading ?? this.loading,
    error: error,
  );
}

final inboxProvider = NotifierProvider<InboxController, Inbox>(InboxController.new);

/// The signed-in user's notifications. Rebuilt (so emptied) whenever the user changes.
class InboxController extends Notifier<Inbox> {
  Timer? _timer;
  AppLifecycleListener? _lifecycle;

  NotificationsApi get _api => ref.read(notificationsApiProvider);

  @override
  Inbox build() {
    final signedIn = ref.watch(sessionProvider.select((s) => s is SignedIn ? s.user.userId : null)) != null;
    ref.onDispose(_stop);
    if (signedIn) {
      _start();
      Future.microtask(refreshCount);
    }
    return const Inbox();
  }

  void _start() {
    final every = ref.read(pollIntervalProvider);
    if (every == null) return;
    _timer = Timer.periodic(every, (_) => refreshCount());
    _lifecycle = AppLifecycleListener(
      onResume: () {
        _timer ??= Timer.periodic(every, (_) => refreshCount());
        refreshCount();
      },
      onHide: () {
        _timer?.cancel();
        _timer = null;
      },
    );
  }

  void _stop() {
    _timer?.cancel();
    _timer = null;
    _lifecycle?.dispose();
    _lifecycle = null;
  }

  Future<void> refreshCount() async {
    try {
      final unread = await _api.unreadCount();
      state = state.copyWith(available: true, unread: unread);
    } on ApiException {
      state = state.copyWith(available: false);
    }
  }

  Future<void> loadLatest() async {
    state = state.copyWith(loading: true);
    try {
      final items = await _api.latest();
      state = state.copyWith(items: items, loading: false, available: true);
      await refreshCount();
    } on ApiException catch (e) {
      state = state.copyWith(loading: false, error: e.message);
    }
  }

  /// Optimistic: shown as read at once, then the server's count is used.
  Future<void> markRead(AppNotification n) async {
    if (n.read) return;
    final before = state.items;
    state = state.copyWith(
      items: [for (final i in before) i.notificationId == n.notificationId ? i.markedRead() : i],
      unread: state.unread > 0 ? state.unread - 1 : 0,
    );
    try {
      state = state.copyWith(unread: await _api.markRead(n.notificationId));
    } on ApiException {
      state = state.copyWith(items: before);
      await refreshCount();
    }
  }

  Future<void> markAllRead() async {
    try {
      final unread = await _api.markAllRead();
      state = state.copyWith(unread: unread, items: [for (final i in state.items) i.markedRead()]);
    } on ApiException catch (e) {
      state = state.copyWith(error: e.message);
    }
  }
}
