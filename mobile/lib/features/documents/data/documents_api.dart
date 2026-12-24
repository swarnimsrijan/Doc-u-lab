import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../shared/api/api_client.dart';
import '../../auth/auth.dart';
import '../models.dart';

final documentsApiProvider = Provider<DocumentsApi>((ref) => DocumentsApi(ref.watch(apiProvider)));

/// document-service.
class DocumentsApi {
  DocumentsApi(this._dio);

  final Dio _dio;

  /// Newest first, up to 50 (the same page the web list shows), as JSON (it's also cached).
  Future<Object?> listJson({int page = 0}) =>
      unwrap(_dio.get('/api/v1/documents', queryParameters: {'page': page, 'size': 50}), (data) => data);

  Future<ResultPage<DocumentSummary>> list({int page = 0}) async => parseList(await listJson(page: page));

  static ResultPage<DocumentSummary> parseList(Object? json) => ResultPage.fromJson(json, DocumentSummary.fromJson);
}
