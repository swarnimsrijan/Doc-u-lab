package com.doculab.document_service.service.impl;

import com.doculab.document_service.dao.DocumentSearchDao;
import com.doculab.document_service.dto.requests.SearchRequest;
import com.doculab.document_service.dto.responses.PageResponse;
import com.doculab.document_service.dto.responses.SearchResultResponse;
import com.doculab.document_service.enums.AccessLevel;
import com.doculab.document_service.search.SearchQueryParser;
import com.doculab.document_service.search.SnippetParser;
import com.doculab.document_service.security.AuthenticatedUser;
import com.doculab.document_service.service.SearchService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class SearchServiceImpl implements SearchService {

    private final DocumentSearchDao dao;

    @Override
    @Transactional(readOnly = true)
    public PageResponse<SearchResultResponse> search(AuthenticatedUser user, SearchRequest request) {
        int size = request.size();
        String tsQuery = SearchQueryParser.toTsQuery(request.q()).orElse(null);
        if (tsQuery == null) {
            // Only punctuation was typed: nothing can match.
            return new PageResponse<>(List.of(), request.page(), size, 0, 0);
        }
        long total = dao.count(user.userId(), tsQuery);
        List<SearchResultResponse> hits = total == 0 ? List.of()
                : dao.search(user.userId(), tsQuery, size, (long) request.page() * size).stream()
                        .map(hit -> toResponse(hit, user))
                        .toList();
        return new PageResponse<>(hits, request.page(), size, total, (int) ((total + size - 1) / size));
    }

    private static SearchResultResponse toResponse(DocumentSearchDao.Hit hit, AuthenticatedUser user) {
        AccessLevel access = hit.ownerId().equals(user.userId()) ? AccessLevel.OWNER : AccessLevel.of(hit.role());
        return SearchResultResponse.builder()
                .documentId(hit.documentId())
                .title(hit.title())
                .type(hit.type())
                .myAccess(access)
                .updatedAt(hit.updatedAt())
                .snippet(SnippetParser.parse(hit.headline()))
                .build();
    }
}
