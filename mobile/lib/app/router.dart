import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';

import '../features/auth/auth.dart';
import '../features/document/document.dart';
import '../features/documents/documents.dart';
import '../features/notifications/notifications.dart';

/// Where a path may go given the session: signed-out users only see sign-in and register, and
/// signed-in users skip them. Null means stay.
String? redirectFor(Session session, String location) {
  final public = location == '/login' || location == '/register';
  return switch (session) {
    SessionRestoring() => location == '/splash' ? null : '/splash',
    SignedOut() => public ? null : '/login',
    SignedIn() => (public || location == '/splash') ? '/documents' : null,
  };
}

/// Each feature owns its screens; the router only maps paths to them.
final routerProvider = Provider<GoRouter>((ref) {
  final refresh = ValueNotifier<Session>(ref.read(sessionProvider));
  ref.listen(sessionProvider, (_, next) => refresh.value = next);
  final router = GoRouter(
    initialLocation: '/splash',
    refreshListenable: refresh,
    redirect: (context, state) => redirectFor(ref.read(sessionProvider), state.matchedLocation),
    routes: [
      GoRoute(path: '/splash', builder: (_, _) => const Scaffold(body: Center(child: CircularProgressIndicator()))),
      GoRoute(path: '/login', builder: (_, _) => const LoginScreen()),
      GoRoute(path: '/register', builder: (_, _) => const RegisterScreen()),
      GoRoute(
        path: '/documents',
        builder: (context, _) => DocumentsScreen(
          onOpen: (id) => context.push(_documentPath(id)),
          actions: [NotificationBell(onOpen: () => context.push('/notifications'))],
        ),
        routes: [
          GoRoute(path: ':id', builder: (_, state) => DocumentScreen(documentId: state.pathParameters['id']!)),
        ],
      ),
      GoRoute(
        path: '/notifications',
        builder: (context, _) => InboxScreen(onOpenDocument: (id) => context.push(_documentPath(id))),
      ),
    ],
    errorBuilder: (_, _) => const Scaffold(body: Center(child: Text('Not found'))),
  );
  ref.onDispose(() {
    router.dispose();
    refresh.dispose();
  });
  return router;
});

String _documentPath(String id) => '/documents/${Uri.encodeComponent(id)}';
