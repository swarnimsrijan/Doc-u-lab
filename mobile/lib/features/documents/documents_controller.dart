import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../shared/offline/cached_fetch.dart';
import '../../shared/offline/offline_cache.dart';
import 'data/documents_api.dart';
import 'models.dart';

/// The signed-in user's documents, or the copy on the device when offline. Refresh with
/// `ref.refresh(documentsProvider.future)`.
final documentsProvider = FutureProvider.autoDispose<Loaded<List<DocumentSummary>>>((ref) {
  final api = ref.watch(documentsApiProvider);
  return cachedFetch(
    ref.watch(offlineCacheProvider),
    'documents',
    fetchJson: api.listJson,
    parse: (json) => DocumentsApi.parseList(json).content,
  );
});
