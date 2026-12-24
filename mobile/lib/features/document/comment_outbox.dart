import 'dart:async';

import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';

import '../../shared/api/api_client.dart';
import '../../shared/offline/ids.dart';
import '../../shared/offline/offline_cache.dart';
import '../auth/auth.dart';
import 'data/document_api.dart';
import 'models.dart';

/// A comment or reply written without a network, waiting to be posted.
class QueuedComment {
  const QueuedComment({
    required this.key,
    required this.documentId,
    required this.text,
    required this.type,
    required this.queuedAt,
    this.parentId,
    this.error,
  });

  /// Sent as the Idempotency-Key, so a retry never posts twice.
  final String key;
  final String documentId;

  /// Null for a top-level comment.
  final String? parentId;
  final String text;
  final CommentType type;
  final DateTime queuedAt;

  /// Set when comment-service refused it later (e.g. access lost); it stays until discarded.
  final String? error;

  QueuedComment refused(String message) => QueuedComment(
    key: key, documentId: documentId, parentId: parentId, text: text, type: type, queuedAt: queuedAt, error: message);

  Map<String, dynamic> toJson() => {
    'key': key, 'documentId': documentId, 'parentId': parentId, 'text': text, 'type': type.wire,
    'queuedAt': queuedAt.toUtc().toIso8601String(), 'error': error,
  };

  factory QueuedComment.fromJson(Map<String, dynamic> json) => QueuedComment(
    key: json['key'] as String,
    documentId: json['documentId'] as String,
    parentId: json['parentId'] as String?,
    text: json['text'] as String,
    type: CommentType.parse(json['type'] as String?),
    queuedAt: DateTime.parse(json['queuedAt'] as String),
    error: json['error'] as String?,
  );
}

enum SubmitOutcome { sent, queued }

/// How often queued comments are retried while the app is in the foreground; null turns the
/// timer off (tests).
final outboxRetryIntervalProvider = Provider<Duration?>((ref) => const Duration(seconds: 30));

final commentOutboxProvider = NotifierProvider<CommentOutbox, List<QueuedComment>>(CommentOutbox.new);

/// Comments waiting for the network, kept in the user's offline cache. Posted in order when the
/// app comes back to the foreground, every 30 s while any wait, or on "Try now".
class CommentOutbox extends Notifier<List<QueuedComment>> {
  static const _cacheKey = 'comment-outbox';
  Timer? _timer;
  AppLifecycleListener? _lifecycle;
  Future<int>? _flushing;
  late Future<void> _loaded;

  DocumentApi get _api => ref.read(documentApiProvider);
  OfflineCache get _cache => ref.read(offlineCacheProvider);

  @override
  List<QueuedComment> build() {
    final userId = ref.watch(sessionProvider.select((s) => s is SignedIn ? s.user.userId : null));
    ref.onDispose(_stop);
    _loaded = userId == null ? Future.value() : _load();
    if (userId != null) _start();
    return const [];
  }

  Future<void> _load() async {
    final cached = await _cache.read(_cacheKey);
    final items = (cached?.data as List?)?.cast<Map<String, dynamic>>().map(QueuedComment.fromJson).toList() ?? [];
    if (items.isNotEmpty) {
      state = items;
      unawaited(flush());
    }
  }

  void _start() {
    _lifecycle = AppLifecycleListener(onResume: () => unawaited(flush()));
    final every = ref.read(outboxRetryIntervalProvider);
    if (every != null) {
      _timer = Timer.periodic(every, (_) {
        if (state.isNotEmpty) unawaited(flush());
      });
    }
  }

  void _stop() {
    _timer?.cancel();
    _lifecycle?.dispose();
  }

  List<QueuedComment> pendingFor(String documentId) => state.where((c) => c.documentId == documentId).toList();

  /// Posts now if possible, else keeps it for later. Throws [ApiException] if it was refused.
  Future<SubmitOutcome> submit({required String documentId, String? parentId, required String text, required CommentType type}) async {
    await _loaded;
    final item = QueuedComment(key: newUuid(), documentId: documentId, parentId: parentId, text: text, type: type,
        queuedAt: DateTime.now());
    await _save([...state, item]);
    try {
      await _send(item);
      await _save(state.where((c) => c.key != item.key).toList());
      return SubmitOutcome.sent;
    } on ApiException catch (e) {
      if (_retryable(e)) return SubmitOutcome.queued;
      await _save(state.where((c) => c.key != item.key).toList());
      rethrow;
    }
  }

  /// Posts waiting comments in order, stopping at the first network failure. Returns how many went.
  Future<int> flush() => _flushing ??= _flushNow().whenComplete(() => _flushing = null);

  Future<int> _flushNow() async {
    await _loaded;
    var sent = 0;
    for (final item in state.where((c) => c.error == null).toList()) {
      try {
        await _send(item);
        await _save(state.where((c) => c.key != item.key).toList());
        sent++;
      } on ApiException catch (e) {
        if (_retryable(e)) break;
        await _save([for (final c in state) c.key == item.key ? c.refused(e.message) : c]);
      }
    }
    return sent;
  }

  Future<void> discard(String key) => _save(state.where((c) => c.key != key).toList());

  Future<void> _send(QueuedComment item) => item.parentId == null
      ? _api.comment(item.documentId, item.text, item.type, idempotencyKey: item.key)
      : _api.reply(item.documentId, item.parentId!, item.text, idempotencyKey: item.key);

  /// No answer, or a 409 from two identical requests racing (the retry replays).
  static bool _retryable(ApiException e) => e.isNetwork || e.status == 409;

  Future<void> _save(List<QueuedComment> items) async {
    state = items;
    await _cache.write(_cacheKey, [for (final c in items) c.toJson()]);
  }
}
