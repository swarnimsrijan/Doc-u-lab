import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../shared/api/api_client.dart';
import '../../auth/auth.dart';
import '../models.dart';

final notificationsApiProvider = Provider<NotificationsApi>((ref) => NotificationsApi(ref.watch(apiProvider)));

/// notification-service: always the caller's own notifications.
class NotificationsApi {
  NotificationsApi(this._dio);

  final Dio _dio;
  static const _base = '/api/v1/notifications';

  Future<List<AppNotification>> latest({int size = 20}) => unwrap(
    _dio.get(_base, queryParameters: {'page': 0, 'size': size}),
    (data) => ResultPage.fromJson(data, AppNotification.fromJson).content,
  );

  Future<int> unreadCount() =>
      unwrap(_dio.get('$_base/unread-count'), (data) => ((data as Map)['unread'] as num).toInt());

  /// Returns the unread count after the change.
  Future<int> markRead(String id) =>
      unwrap(_dio.post('$_base/${Uri.encodeComponent(id)}/read'), (data) => ((data as Map)['unread'] as num).toInt());

  Future<int> markAllRead() =>
      unwrap(_dio.post('$_base/read-all'), (data) => ((data as Map)['unread'] as num).toInt());
}
