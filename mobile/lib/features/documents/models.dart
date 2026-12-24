/// Document types, with the colour the web UI uses for each (light, dark).
enum DocumentType {
  markdown('Markdown', 0xFFB83C15, 0xFFFF7A45),
  json('JSON', 0xFF1D7465, 0xFF5CC9B4),
  yaml('YAML', 0xFF7A4FA8, 0xFFC39BF0),
  xml('XML', 0xFF2F62B5, 0xFF8AB4FF),
  mermaid('Mermaid', 0xFFA7741A, 0xFFF0C060),
  unknown('Other', 0xFF6B6558, 0xFFA19A8A);

  const DocumentType(this.label, this.light, this.dark);

  final String label;
  final int light;
  final int dark;

  static DocumentType parse(String? value) =>
      values.firstWhere((t) => t.name.toUpperCase() == value, orElse: () => DocumentType.unknown);
}

enum Access { reader, editor, owner, admin }

/// A row of the documents list (document-service `DocumentSummary`).
class DocumentSummary {
  const DocumentSummary({
    required this.documentId,
    required this.title,
    required this.type,
    required this.ownerId,
    required this.access,
    required this.currentVersion,
    required this.updatedAt,
  });

  final String documentId;
  final String title;
  final DocumentType type;
  final String ownerId;
  final Access access;
  final int currentVersion;
  final DateTime updatedAt;

  factory DocumentSummary.fromJson(Map<String, dynamic> json) => DocumentSummary(
    documentId: json['documentId'] as String,
    title: json['title'] as String,
    type: DocumentType.parse(json['type'] as String?),
    ownerId: json['ownerId'] as String,
    access: Access.values.firstWhere((a) => a.name.toUpperCase() == json['myAccess'], orElse: () => Access.reader),
    currentVersion: (json['currentVersion'] as num?)?.toInt() ?? 0,
    updatedAt: DateTime.parse(json['updatedAt'] as String),
  );
}
