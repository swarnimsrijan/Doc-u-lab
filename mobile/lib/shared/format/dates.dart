import 'package:intl/intl.dart';

/// "just now", "5 min ago", "3 h ago", then the date. Same wording as the web UI.
String formatRelative(DateTime time, {DateTime? now}) {
  final seconds = (now ?? DateTime.now()).difference(time).inSeconds;
  if (seconds < 45) return 'just now';
  final minutes = (seconds / 60).round();
  if (minutes < 60) return '$minutes min ago';
  final hours = (minutes / 60).round();
  if (hours < 24) return '$hours h ago';
  return DateFormat.yMMMd().format(time.toLocal());
}
