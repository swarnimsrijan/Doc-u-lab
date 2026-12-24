import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../shared/api/api_client.dart';
import '../auth/auth.dart';

/// Looks up one user's name (user-service `GET /api/v1/users/{id}`).
final userLookupProvider = Provider<Future<String> Function(String userId)>((ref) {
  final Dio dio = ref.watch(apiProvider);
  return (id) => unwrap(dio.get('/api/v1/users/${Uri.encodeComponent(id)}'),
      (data) => (data as Map<String, dynamic>)['username'] as String);
});

final usernamesProvider = NotifierProvider<Usernames, Map<String, String>>(Usernames.new);

/// Resolves user ids to usernames, cached for the session. Unknown ids show a short id, like the web.
class Usernames extends Notifier<Map<String, String>> {
  final _pending = <String>{};

  @override
  Map<String, String> build() {
    ref.watch(sessionProvider.select((s) => s is SignedIn ? s.user.userId : null)); // reset per user
    return const {};
  }

  String of(String userId) => state[userId] ?? userId.substring(0, userId.length < 8 ? userId.length : 8);

  Future<void> resolve(Iterable<String> userIds) async {
    final missing = userIds.toSet().where((id) => !state.containsKey(id) && _pending.add(id)).toList();
    if (missing.isEmpty) return;
    final found = <String, String>{};
    await Future.wait(missing.map((id) async {
      try {
        found[id] = await ref.read(userLookupProvider)(id);
      } on ApiException {
        found[id] = 'unknown user';
      } finally {
        _pending.remove(id);
      }
    }));
    state = {...state, ...found};
  }
}
