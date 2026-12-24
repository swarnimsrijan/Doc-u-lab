import 'package:material_ui/material_ui.dart';

import '../../../shared/api/api_client.dart';

/// Shared layout for the sign-in and register screens: title, fields, one button, an error line.
class AuthForm extends StatelessWidget {
  const AuthForm({
    super.key,
    required this.formKey,
    required this.title,
    required this.fields,
    required this.submitLabel,
    required this.busy,
    required this.error,
    required this.onSubmit,
    required this.footer,
  });

  final GlobalKey<FormState> formKey;
  final String title;
  final List<Widget> fields;
  final String submitLabel;
  final bool busy;
  final String? error;
  final VoidCallback onSubmit;
  final Widget footer;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    return Scaffold(
      body: SafeArea(
        child: Center(
          child: SingleChildScrollView(
            padding: const EdgeInsets.all(24),
            child: ConstrainedBox(
              constraints: const BoxConstraints(maxWidth: 420),
              child: Form(
                key: formKey,
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.stretch,
                  children: [
                    Text('Doc-u-lab', style: theme.textTheme.headlineMedium?.copyWith(fontStyle: FontStyle.italic)),
                    const SizedBox(height: 4),
                    Text(title, style: theme.textTheme.titleMedium),
                    const SizedBox(height: 24),
                    for (final field in fields) ...[field, const SizedBox(height: 12)],
                    if (error != null) ...[
                      Text(error!, key: const Key('auth-error'), style: TextStyle(color: theme.colorScheme.error)),
                      const SizedBox(height: 12),
                    ],
                    FilledButton(
                      key: const Key('auth-submit'),
                      onPressed: busy ? null : onSubmit,
                      child: busy
                          ? const SizedBox.square(dimension: 18, child: CircularProgressIndicator(strokeWidth: 2))
                          : Text(submitLabel),
                    ),
                    const SizedBox(height: 12),
                    footer,
                  ],
                ),
              ),
            ),
          ),
        ),
      ),
    );
  }
}

/// Runs a sign-in style action, turning failures into a message for the form.
Future<String?> attempt(Future<void> Function() action) async {
  try {
    await action();
    return null;
  } on ApiException catch (e) {
    return e.message;
  }
}

String? requiredField(String? value, String what) => (value == null || value.trim().isEmpty) ? 'Enter $what.' : null;

