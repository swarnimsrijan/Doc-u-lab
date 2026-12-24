import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';

import '../session_controller.dart';
import 'auth_form.dart';

/// Same rules as user-service, checked here first so mistakes show next to the field.
final _username = RegExp(r'^[A-Za-z0-9_]{3,25}$');
const _minPassword = 8;
const _maxPassword = 64;

class RegisterScreen extends ConsumerStatefulWidget {
  const RegisterScreen({super.key});

  @override
  ConsumerState<RegisterScreen> createState() => _RegisterScreenState();
}

class _RegisterScreenState extends ConsumerState<RegisterScreen> {
  final _form = GlobalKey<FormState>();
  final _email = TextEditingController();
  final _name = TextEditingController();
  final _password = TextEditingController();
  bool _busy = false;
  String? _error;

  @override
  void dispose() {
    _email.dispose();
    _name.dispose();
    _password.dispose();
    super.dispose();
  }

  Future<void> _submit() async {
    if (!_form.currentState!.validate()) return;
    setState(() {
      _busy = true;
      _error = null;
    });
    final error = await attempt(
      () => ref.read(sessionProvider.notifier).register(_email.text, _name.text, _password.text),
    );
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
    title: 'Create an account',
    busy: _busy,
    error: _error,
    submitLabel: 'Create account',
    onSubmit: _submit,
    fields: [
      TextFormField(
        key: const Key('register-email'),
        controller: _email,
        decoration: const InputDecoration(labelText: 'Email'),
        autofillHints: const [AutofillHints.email],
        keyboardType: TextInputType.emailAddress,
        autocorrect: false,
        validator: (v) => requiredField(v, 'your email') ?? (v!.contains('@') ? null : 'Enter a valid email.'),
      ),
      TextFormField(
        key: const Key('register-username'),
        controller: _name,
        decoration: const InputDecoration(labelText: 'Username', helperText: '3–25 letters, digits or _'),
        autofillHints: const [AutofillHints.newUsername],
        autocorrect: false,
        validator: (v) => requiredField(v, 'a username') ?? (_username.hasMatch(v!.trim()) ? null : 'Use 3–25 letters, digits or _.'),
      ),
      TextFormField(
        key: const Key('register-password'),
        controller: _password,
        decoration: const InputDecoration(labelText: 'Password', helperText: '$_minPassword–$_maxPassword characters'),
        autofillHints: const [AutofillHints.newPassword],
        obscureText: true,
        validator: (v) => (v == null || v.length < _minPassword || v.length > _maxPassword)
            ? 'Use $_minPassword–$_maxPassword characters.'
            : null,
        onFieldSubmitted: (_) => _submit(),
      ),
    ],
    footer: TextButton(onPressed: () => context.go('/login'), child: const Text('Have an account? Sign in')),
  );
}
