import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../shared/api/api_client.dart';
import '../../auth/auth.dart';
import '../models.dart';

final documentApiProvider = Provider<DocumentApi>((ref) => DocumentApi(ref.watch(apiProvider)));

/// One document (document-service) and its comments (comment-service).
class DocumentApi {
  DocumentApi(this._dio);

  final Dio _dio;

  String _path(String id) => '/api/v1/documents/${Uri.encodeComponent(id)}';

  Future<DocumentDetail> get(String id) => unwrap(_dio.get(_path(id)), DocumentDetail.fromJson);

  Future<List<CommentNode>> thread(String id) => unwrap(
    _dio.get('${_path(id)}/comments'),
    (data) => (data as List).cast<Map<String, dynamic>>().map(CommentNode.fromJson).toList(),
  );

  Future<void> comment(String id, String text, CommentType type) =>
      unwrap(_dio.post('${_path(id)}/comments', data: {'text': text, 'type': type.wire}), (_) {});

  Future<void> reply(String id, String commentId, String text) => unwrap(
    _dio.post('${_path(id)}/comments/${Uri.encodeComponent(commentId)}/replies', data: {'text': text}),
    (_) {},
  );
}
