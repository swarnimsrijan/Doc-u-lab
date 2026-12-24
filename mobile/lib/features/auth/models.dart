/// The signed-in user (user-service `UserResponse`).
class User {
  const User({required this.userId, required this.username, required this.email, required this.role});

  final String userId;
  final String username;
  final String email;
  final String role;

  Map<String, dynamic> toJson() => {'userId': userId, 'username': username, 'email': email, 'role': role};

  factory User.fromJson(Map<String, dynamic> json) => User(
    userId: json['userId'] as String,
    username: json['username'] as String,
    email: json['email'] as String,
    role: json['role'] as String,
  );
}

/// What sign-in, register and refresh return.
class AuthResult {
  const AuthResult({required this.accessToken, required this.refreshToken, required this.expiresIn, required this.user});

  final String accessToken;
  final String refreshToken;
  final Duration expiresIn;
  final User user;

  factory AuthResult.fromJson(Object? json) {
    final map = json as Map<String, dynamic>;
    return AuthResult(
      accessToken: map['accessToken'] as String,
      refreshToken: map['refreshToken'] as String,
      expiresIn: Duration(seconds: (map['expiresIn'] as num).toInt()),
      user: User.fromJson(map['user'] as Map<String, dynamic>),
    );
  }

  @override
  String toString() => 'AuthResult(user: ${user.userId})'; // never the tokens
}

/// Where the session stands.
sealed class Session {
  const Session();
}

/// Still reading the stored refresh token at start-up.
class SessionRestoring extends Session {
  const SessionRestoring();
}

class SignedOut extends Session {
  const SignedOut();
}

class SignedIn extends Session {
  const SignedIn({required this.user, required this.accessToken, required this.expiresAt});

  final User user;
  final String accessToken;
  final DateTime expiresAt;

  /// True when the token expires within [margin].
  bool staleAt(DateTime now, {Duration margin = const Duration(seconds: 30)}) =>
      !expiresAt.subtract(margin).isAfter(now);

  @override
  String toString() => 'SignedIn(${user.userId})';
}
