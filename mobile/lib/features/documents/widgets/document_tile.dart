import 'package:material_ui/material_ui.dart';

import '../../../shared/format/dates.dart';
import '../models.dart';

class DocumentTile extends StatelessWidget {
  const DocumentTile({super.key, required this.document, this.onTap});

  final DocumentSummary document;
  final VoidCallback? onTap;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final dark = theme.brightness == Brightness.dark;
    final color = Color(dark ? document.type.dark : document.type.light);
    final role = document.access == Access.owner ? 'yours' : document.access.name;
    return ListTile(
      key: Key('document-${document.documentId}'),
      onTap: onTap,
      leading: Container(
        width: 4,
        height: 36,
        decoration: BoxDecoration(color: color, borderRadius: BorderRadius.circular(2)),
      ),
      title: Text(document.title, maxLines: 1, overflow: TextOverflow.ellipsis),
      subtitle: Text('${document.type.label} · $role · ${formatRelative(document.updatedAt)}'),
    );
  }
}
