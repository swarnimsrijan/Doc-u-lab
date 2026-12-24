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

  /// Newest first, up to 50 (the same page the web list shows).
  Future<ResultPage<DocumentSummary>> list({int page = 0}) => unwrap(
    _dio.get('/api/v1/documents', queryParameters: {'page': page, 'size': 50}),
    (data) => ResultPage.fromJson(data, DocumentSummary.fromJson),
  );
}
