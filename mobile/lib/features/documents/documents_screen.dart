import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';

import '../../shared/api/api_client.dart';
import '../../shared/widgets/widgets.dart';
import '../auth/auth.dart';
import 'documents_controller.dart';
import 'widgets/document_tile.dart';

class DocumentsScreen extends ConsumerWidget {
  const DocumentsScreen({super.key, this.actions = const [], this.onOpen});

  /// Extra app-bar actions other features add (e.g. notifications).
  final List<Widget> actions;

  /// What tapping a document does; null until the document screen exists.
  final void Function(String documentId)? onOpen;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final documents = ref.watch(documentsProvider);
    final session = ref.watch(sessionProvider);
    return Scaffold(
      appBar: AppBar(
        title: const Text('Your documents'),
        actions: [
          ...actions,
          PopupMenuButton<String>(
            key: const Key('account-menu'),
            tooltip: 'Account',
            onSelected: (_) => ref.read(sessionProvider.notifier).logout(),
            itemBuilder: (_) => [
              if (session is SignedIn) PopupMenuItem(enabled: false, child: Text(session.user.username)),
              const PopupMenuItem(value: 'logout', child: Text('Sign out')),
            ],
          ),
        ],
      ),
      body: RefreshIndicator(
        onRefresh: () => ref.refresh(documentsProvider.future),
        child: documents.when(
          data: (list) => list.isEmpty
              ? const _Scrollable(child: StatusMessage(icon: Icons.description_outlined,
                  message: 'No documents yet. Create one on the web, or ask someone to share theirs.'))
              : ListView.separated(
                  itemCount: list.length,
                  separatorBuilder: (_, _) => const Divider(height: 1),
                  itemBuilder: (_, i) => DocumentTile(
                    document: list[i],
                    onTap: onOpen == null ? null : () => onOpen!(list[i].documentId),
                  ),
                ),
          loading: () => const Center(child: CircularProgressIndicator()),
          error: (e, _) => _Scrollable(
            child: StatusMessage(
              icon: Icons.cloud_off_outlined,
              message: ApiException.from(e).message,
              actionLabel: 'Try again',
              onAction: () => ref.invalidate(documentsProvider),
            ),
          ),
        ),
      ),
    );
  }
}

/// Lets pull-to-refresh work on empty and error states too.
class _Scrollable extends StatelessWidget {
  const _Scrollable({required this.child});

  final Widget child;

  @override
  Widget build(BuildContext context) => LayoutBuilder(
    builder: (context, constraints) => SingleChildScrollView(
      physics: const AlwaysScrollableScrollPhysics(),
      child: SizedBox(height: constraints.maxHeight, child: child),
    ),
  );
}
