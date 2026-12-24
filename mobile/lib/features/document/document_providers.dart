import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../users/users.dart';
import 'data/document_api.dart';
import 'models.dart';

final documentProvider = FutureProvider.autoDispose.family<DocumentDetail, String>(
  (ref, id) => ref.watch(documentApiProvider).get(id),
);

/// The comment thread, with the authors' names looked up.
final threadProvider = FutureProvider.autoDispose.family<List<CommentNode>, String>((ref, id) async {
  final thread = await ref.watch(documentApiProvider).thread(id);
  await ref.read(usernamesProvider.notifier).resolve(thread.expand((c) => c.authors));
  return thread;
});
