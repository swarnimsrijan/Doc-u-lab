import 'package:doculab/app/router.dart';
import 'package:doculab/features/auth/auth.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  final signedIn = SignedIn(
    user: const User(userId: 'u', username: 'alice', email: 'a@example.com', role: 'USER'),
    accessToken: 't',
    expiresAt: DateTime.utc(2030),
  );

  test('signed out: only sign-in and register', () {
    expect(redirectFor(const SignedOut(), '/documents'), '/login');
    expect(redirectFor(const SignedOut(), '/login'), isNull);
    expect(redirectFor(const SignedOut(), '/register'), isNull);
  });

  test('signed in: straight to documents', () {
    expect(redirectFor(signedIn, '/login'), '/documents');
    expect(redirectFor(signedIn, '/splash'), '/documents');
    expect(redirectFor(signedIn, '/documents'), isNull);
  });

  test('restoring: wait on the splash', () {
    expect(redirectFor(const SessionRestoring(), '/documents'), '/splash');
    expect(redirectFor(const SessionRestoring(), '/splash'), isNull);
  });
}
