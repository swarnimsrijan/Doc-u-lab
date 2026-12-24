import 'dart:convert';
import 'dart:io';

import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:path_provider/path_provider.dart';

/// A JSON value read from the cache, with when it was saved.
class Cached {
  const Cached(this.data, this.savedAt);

  final Object? data;
  final DateTime savedAt;
}

/// What the app last loaded, kept on the device so documents and comments can be read without a
/// network. Entries belong to one signed-in user: [claim] selects the user (and deletes anyone
/// else's entries), [forget] deletes the user's entries on sign-out. With no user claimed,
/// reads find nothing and writes are ignored.
abstract class OfflineCache {
  Future<Cached?> read(String key);
  Future<void> write(String key, Object? data);
  Future<void> remove(String key);
  Future<void> claim(String userId);
  Future<void> forget();
}

/// Only letters, digits and dashes reach the file system (user ids are UUIDs).
String _safe(String value) => value.replaceAll(RegExp(r'[^A-Za-z0-9-]'), '_');

/// One JSON file per entry under the app's support directory (not backed up to iCloud on iOS).
class FileOfflineCache implements OfflineCache {
  FileOfflineCache([Future<Directory> Function()? root]) : _root = root ?? getApplicationSupportDirectory;

  final Future<Directory> Function() _root;
  String? _userId;

  Future<Directory> _base() async => Directory('${(await _root()).path}/offline');

  Future<File?> _file(String key) async {
    final user = _userId;
    if (user == null) return null;
    return File('${(await _base()).path}/${_safe(user)}/${Uri.encodeComponent(key)}.json');
  }

  @override
  Future<Cached?> read(String key) async {
    final file = await _file(key);
    if (file == null || !await file.exists()) return null;
    try {
      final json = jsonDecode(await file.readAsString()) as Map<String, dynamic>;
      return Cached(json['data'], DateTime.parse(json['savedAt'] as String));
    } on FormatException {
      return null;
    }
  }

  @override
  Future<void> write(String key, Object? data) async {
    final file = await _file(key);
    if (file == null) return;
    await file.parent.create(recursive: true);
    final tmp = File('${file.path}.tmp');
    await tmp.writeAsString(jsonEncode({'savedAt': DateTime.now().toUtc().toIso8601String(), 'data': data}));
    await tmp.rename(file.path); // never leave a half-written entry
  }

  @override
  Future<void> remove(String key) async {
    final file = await _file(key);
    if (file != null && await file.exists()) await file.delete();
  }

  @override
  Future<void> claim(String userId) async {
    _userId = userId;
    final base = await _base();
    if (!await base.exists()) return;
    await for (final entry in base.list()) {
      if (entry is Directory && entry.uri.pathSegments.where((s) => s.isNotEmpty).last != _safe(userId)) {
        await entry.delete(recursive: true);
      }
    }
  }

  @override
  Future<void> forget() async {
    final user = _userId;
    _userId = null;
    if (user == null) return;
    final dir = Directory('${(await _base()).path}/${_safe(user)}');
    if (await dir.exists()) await dir.delete(recursive: true);
  }
}

/// For tests.
class MemoryOfflineCache implements OfflineCache {
  final Map<String, Map<String, Cached>> users = {};
  String? userId;

  @override
  Future<Cached?> read(String key) async => userId == null ? null : users[userId]?[key];

  @override
  Future<void> write(String key, Object? data) async {
    final user = userId;
    if (user == null) return;
    (users[user] ??= {})[key] = Cached(jsonDecode(jsonEncode(data)), DateTime.now());
  }

  @override
  Future<void> remove(String key) async => users[userId]?.remove(key);

  @override
  Future<void> claim(String userId) async {
    this.userId = userId;
    users.removeWhere((user, _) => user != userId);
  }

  @override
  Future<void> forget() async {
    users.remove(userId);
    userId = null;
  }
}

final offlineCacheProvider = Provider<OfflineCache>((ref) => FileOfflineCache());

/// A value and, when it came from the cache because the network failed, when it was saved.
class Loaded<T> {
  const Loaded(this.value, {this.offlineSince});

  final T value;

  /// Null when the value is fresh from the server.
  final DateTime? offlineSince;

  bool get fromCache => offlineSince != null;
}
