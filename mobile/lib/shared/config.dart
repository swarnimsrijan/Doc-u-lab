/// Build-time configuration (pass with `--dart-define`). Never put secrets here: they end up
/// inside the app.
class AppConfig {
  const AppConfig._();

  /// Where the services are reached. The default is the web dev server, which proxies every
  /// service under one origin. Android emulators reach the host as 10.0.2.2; a real phone needs
  /// an https URL (plain http is only allowed for local addresses).
  static const apiBaseUrl = String.fromEnvironment('DOCULAB_API_URL', defaultValue: 'http://127.0.0.1:5173');
}
