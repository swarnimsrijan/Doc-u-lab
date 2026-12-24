import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'data/documents_api.dart';
import 'models.dart';

/// The signed-in user's documents. Refresh with `ref.refresh(documentsProvider.future)`.
final documentsProvider = FutureProvider.autoDispose<List<DocumentSummary>>(
  (ref) async => (await ref.watch(documentsApiProvider).list()).content,
);
