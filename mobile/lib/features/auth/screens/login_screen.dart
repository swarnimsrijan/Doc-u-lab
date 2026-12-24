import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';

import '../session_controller.dart';
import 'auth_form.dart';

class LoginScreen extends ConsumerStatefulWidget {
  const LoginScreen({super.key});

  @override
  ConsumerState<LoginScreen> createState() => _LoginScreenState();
}

class _LoginScreenState extends ConsumerState<LoginScreen> {
  final _form = GlobalKey<FormState>();
  final _identifier = TextEditingController();
  final _password = TextEditingController();
  bool _busy = false;
  String? _error;

  @override
  void dispose() {
    _identifier.dispose();
    _password.dispose();
    super.dispose();
  }

  Future<void> _submit() async {
    if (!_form.currentState!.validate()) return;
    setState(() {
      _busy = true;
      _error = null;
    });
    final error = await attempt(() => ref.read(sessionProvider.notifier).login(_identifier.text, _password.text));
    if (mounted) {
      setState(() {
        _busy = false;
        _error = error;
      });
    }
  }

  @override
  Widget build(BuildContext context) => AuthForm(
    formKey: _form,
    title: 'Sign in',
    busy: _busy,
    error: _error,
    submitLabel: 'Sign in',
    onSubmit: _submit,
    fields: [
      TextFormField(
        key: const Key('login-identifier'),
        controller: _identifier,
        decoration: const InputDecoration(labelText: 'Email or username'),
        autofillHints: const [AutofillHints.username, AutofillHints.email],
        keyboardType: TextInputType.emailAddress,
        autocorrect: false,
        validator: (v) => requiredField(v, 'your email or username'),
      ),
      TextFormField(
        key: const Key('login-password'),
        controller: _password,
        decoration: const InputDecoration(labelText: 'Password'),
        autofillHints: const [AutofillHints.password],
        obscureText: true,
        validator: (v) => requiredField(v, 'your password'),
        onFieldSubmitted: (_) => _submit(),
      ),
    ],
    footer: TextButton(onPressed: () => context.go('/register'), child: const Text('New here? Create an account')),
  );
}
