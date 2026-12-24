import '../api/api_exception.dart';
import 'offline_cache.dart';

/// Loads from the server and keeps a copy under [key]. If the server can't be reached, returns
/// the copy instead (marked with when it was saved). A refusal (e.g. 403/404) deletes the copy:
/// the user may no longer read it.
Future<Loaded<T>> cachedFetch<T>(
  OfflineCache cache,
  String key, {
  required Future<Object?> Function() fetchJson,
  required T Function(Object? json) parse,
}) async {
  try {
    final json = await fetchJson();
    final value = parse(json);
    await cache.write(key, json);
    return Loaded(value);
  } catch (e) {
    final error = ApiException.from(e);
    if (!error.isNetwork) {
      if (error.status == 403 || error.status == 404) await cache.remove(key);
      throw error;
    }
    final cached = await cache.read(key);
    if (cached == null) throw error;
    return Loaded(parse(cached.data), offlineSince: cached.savedAt);
  }
}
