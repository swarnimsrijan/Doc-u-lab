import 'dart:io';

import 'package:flutter_test/flutter_test.dart';

/// Features talk to each other through their barrel file only
/// (`features/<name>/<name>.dart`), and shared code never depends on a feature.
void main() {
  final import = RegExp(r'''^import\s+['"]([^'"]+)['"]''', multiLine: true);

  String? featureOf(String path) => RegExp(r'lib/features/([^/]+)/').firstMatch(path)?.group(1);

  test('imports respect feature boundaries', () {
    final violations = <String>[];
    for (final file in Directory('lib').listSync(recursive: true).whereType<File>()) {
      if (!file.path.endsWith('.dart')) continue;
      final from = file.path.replaceAll(r'\', '/');
      final own = featureOf(from);
      for (final m in import.allMatches(file.readAsStringSync())) {
        final target = m.group(1)!;
        final resolved = target.startsWith('package:doculab/')
            ? 'lib/${target.substring('package:doculab/'.length)}'
            : target.startsWith('package:') || target.startsWith('dart:')
            ? null
            : File.fromUri(file.uri.resolve(target)).path.replaceAll(r'\', '/');
        if (resolved == null) continue;
        final rel = resolved.substring(resolved.indexOf('lib/'));
        final other = featureOf(rel);
        if (other == null) continue;
        if (from.contains('lib/shared/')) violations.add('$from -> $rel (shared must not import features)');
        if (other != own && rel != 'lib/features/$other/$other.dart') violations.add('$from -> $rel');
      }
    }
    expect(violations, isEmpty);
  });
}
