import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../shared/offline/cached_fetch.dart';
import '../../shared/offline/offline_cache.dart';
import '../users/users.dart';
import 'data/document_api.dart';
import 'models.dart';

/// The document, or the copy on the device when offline.
final documentProvider = FutureProvider.autoDispose.family<Loaded<DocumentDetail>, String>((ref, id) {
  final api = ref.watch(documentApiProvider);
  return cachedFetch(ref.watch(offlineCacheProvider), 'document-$id',
      fetchJson: () => api.getJson(id), parse: DocumentDetail.fromJson);
});

/// The comment thread (or the device copy), with the authors' names looked up.
final threadProvider = FutureProvider.autoDispose.family<Loaded<List<CommentNode>>, String>((ref, id) async {
  final api = ref.watch(documentApiProvider);
  final thread = await cachedFetch(ref.watch(offlineCacheProvider), 'thread-$id',
      fetchJson: () => api.threadJson(id), parse: DocumentApi.parseThread);
  await ref.read(usernamesProvider.notifier).resolve(thread.value.expand((c) => c.authors));
  return thread;
});
