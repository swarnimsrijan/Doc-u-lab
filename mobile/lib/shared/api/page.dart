/// A page of results, as the services return them.
class ResultPage<T> {
  const ResultPage({required this.content, required this.page, required this.totalElements, required this.totalPages});

  final List<T> content;
  final int page;
  final int totalElements;
  final int totalPages;

  factory ResultPage.fromJson(Object? json, T Function(Map<String, dynamic>) item) {
    final map = json as Map<String, dynamic>;
    return ResultPage(
      content: (map['content'] as List).cast<Map<String, dynamic>>().map(item).toList(),
      page: map['page'] as int,
      totalElements: (map['totalElements'] as num).toInt(),
      totalPages: map['totalPages'] as int,
    );
  }
}
