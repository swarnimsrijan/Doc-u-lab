import 'package:material_ui/material_ui.dart';

/// The web UI's "lab notebook" palette (frontend/src/styles/tokens.css).
ThemeData _theme({
  required Brightness brightness,
  required Color paper,
  required Color sheet,
  required Color ink,
  required Color inkSoft,
  required Color rule,
  required Color accent,
  required Color onAccent,
  required Color accentWash,
  required Color danger,
}) {
  final scheme = ColorScheme.fromSeed(seedColor: accent, brightness: brightness).copyWith(
    primary: accent,
    onPrimary: onAccent,
    primaryContainer: accentWash,
    surface: paper,
    surfaceContainerLowest: sheet,
    onSurface: ink,
    onSurfaceVariant: inkSoft,
    outline: rule,
    outlineVariant: rule,
    error: danger,
  );
  return ThemeData(
    colorScheme: scheme,
    scaffoldBackgroundColor: paper,
    appBarTheme: AppBarTheme(backgroundColor: paper, foregroundColor: ink, elevation: 0, scrolledUnderElevation: 0),
    dividerTheme: DividerThemeData(color: rule),
    inputDecorationTheme: InputDecorationTheme(
      filled: true,
      fillColor: sheet,
      border: OutlineInputBorder(borderSide: BorderSide(color: rule)),
    ),
  );
}

final lightTheme = _theme(
  brightness: Brightness.light,
  paper: const Color(0xFFF3EFE6),
  sheet: const Color(0xFFFFFDF8),
  ink: const Color(0xFF1C1F22),
  inkSoft: const Color(0xFF4A4740),
  rule: const Color(0xFFDDD5C5),
  accent: const Color(0xFFB83C15),
  onAccent: const Color(0xFFFFFFFF),
  accentWash: const Color(0xFFF8E3D8),
  danger: const Color(0xFFB3261E),
);

final darkTheme = _theme(
  brightness: Brightness.dark,
  paper: const Color(0xFF111518),
  sheet: const Color(0xFF181D21),
  ink: const Color(0xFFEBE6DA),
  inkSoft: const Color(0xFFC9C2B2),
  rule: const Color(0xFF2B3237),
  accent: const Color(0xFFFF7A45),
  onAccent: const Color(0xFF1A0D06),
  accentWash: const Color(0xFF3A2219),
  danger: const Color(0xFFFF8A80),
);
