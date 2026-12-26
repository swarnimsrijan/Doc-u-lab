package com.doculab.document_service.service;

import com.doculab.document_service.dto.requests.SearchRequest;
import com.doculab.document_service.dto.responses.PageResponse;
import com.doculab.document_service.dto.responses.SearchResultResponse;
import com.doculab.document_service.security.AuthenticatedUser;

/** Global search over the documents the caller can open: titles and content. */
public interface SearchService {

    PageResponse<SearchResultResponse> search(AuthenticatedUser user, SearchRequest request);
}
