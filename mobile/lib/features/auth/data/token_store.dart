import 'dart:convert';

import 'package:flutter_secure_storage/flutter_secure_storage.dart';

/// Keeps the refresh token between launches, and who it belongs to (so the app can open offline
/// with the cached documents). The access token is never stored.
abstract interface class TokenStore {
  Future<String?> read();
  Future<void> write(String refreshToken);

  /// The signed-in user's profile (`User.toJson`), or null.
  Future<Map<String, dynamic>?> readUser();
  Future<void> writeUser(Map<String, dynamic> user);

  /// Deletes the token and the profile.
  Future<void> clear();
}

/// Keychain on iOS, Keystore-backed storage on Android. Readable only after first unlock and
/// never synced to other devices or backups.
class SecureTokenStore implements TokenStore {
  SecureTokenStore([FlutterSecureStorage? storage])
    : _storage = storage ??
          const FlutterSecureStorage(
            iOptions: IOSOptions(accessibility: KeychainAccessibility.first_unlock_this_device),
          );

  static const _key = 'doculab.refreshToken';
  static const _userKey = 'doculab.user';
  final FlutterSecureStorage _storage;

  @override
  Future<String?> read() => _storage.read(key: _key);

  @override
  Future<void> write(String refreshToken) => _storage.write(key: _key, value: refreshToken);

  @override
  Future<Map<String, dynamic>?> readUser() async {
    final raw = await _storage.read(key: _userKey);
    if (raw == null) return null;
    try {
      return jsonDecode(raw) as Map<String, dynamic>;
    } on FormatException {
      return null;
    }
  }

  @override
  Future<void> writeUser(Map<String, dynamic> user) => _storage.write(key: _userKey, value: jsonEncode(user));

  @override
  Future<void> clear() async {
    await _storage.delete(key: _key);
    await _storage.delete(key: _userKey);
  }
}

/// For tests.
class MemoryTokenStore implements TokenStore {
  String? value;
  Map<String, dynamic>? user;

  @override
  Future<String?> read() async => value;

  @override
  Future<void> write(String refreshToken) async => value = refreshToken;

  @override
  Future<Map<String, dynamic>?> readUser() async => user;

  @override
  Future<void> writeUser(Map<String, dynamic> user) async => this.user = user;

  @override
  Future<void> clear() async {
    value = null;
    user = null;
  }
}
