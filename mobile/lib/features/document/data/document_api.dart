import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../shared/api/api_client.dart';
import '../../auth/auth.dart';
import '../models.dart';

final documentApiProvider = Provider<DocumentApi>((ref) => DocumentApi(ref.watch(apiProvider)));

/// One document (document-service) and its comments (comment-service). Reads come back as JSON
/// too, so they can be kept on the device.
class DocumentApi {
  DocumentApi(this._dio);

  final Dio _dio;

  String _path(String id) => '/api/v1/documents/${Uri.encodeComponent(id)}';

  Future<Object?> getJson(String id) => unwrap(_dio.get(_path(id)), (data) => data);

  Future<Object?> threadJson(String id) => unwrap(_dio.get('${_path(id)}/comments'), (data) => data);

  Future<DocumentDetail> get(String id) async => DocumentDetail.fromJson(await getJson(id));

  Future<List<CommentNode>> thread(String id) async => parseThread(await threadJson(id));

  static List<CommentNode> parseThread(Object? json) =>
      (json as List).cast<Map<String, dynamic>>().map(CommentNode.fromJson).toList();

  /// [idempotencyKey] makes a retry safe: comment-service creates the comment once.
  Future<void> comment(String id, String text, CommentType type, {String? idempotencyKey}) => unwrap(
    _dio.post('${_path(id)}/comments', data: {'text': text, 'type': type.wire}, options: _keyed(idempotencyKey)),
    (_) {},
  );

  Future<void> reply(String id, String commentId, String text, {String? idempotencyKey}) => unwrap(
    _dio.post('${_path(id)}/comments/${Uri.encodeComponent(commentId)}/replies',
        data: {'text': text}, options: _keyed(idempotencyKey)),
    (_) {},
  );

  static Options? _keyed(String? key) => key == null ? null : Options(headers: {'Idempotency-Key': key});
}
