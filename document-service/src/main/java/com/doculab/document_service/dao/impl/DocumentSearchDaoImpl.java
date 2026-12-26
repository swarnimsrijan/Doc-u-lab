package com.doculab.document_service.dao.impl;

import com.doculab.document_service.dao.DocumentSearchDao;
import com.doculab.document_service.enums.DocumentRole;
import com.doculab.document_service.enums.DocumentType;
import com.doculab.document_service.search.SnippetParser;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
@RequiredArgsConstructor
public class DocumentSearchDaoImpl implements DocumentSearchDao {

    /** Matching documents the user owns or was shared, not deleted. {@code :tsq} is built by SearchQueryParser. */
    private static final String MATCHES = """
            FROM documents d
            JOIN document_content c ON c.document_id = d.document_id
            LEFT JOIN document_permissions p ON p.document_id = d.document_id AND p.user_id = :userId
            CROSS JOIN to_tsquery('simple', :tsq) AS q(query)
            WHERE d.deleted_at IS NULL
              AND (d.owner_id = :userId OR p.user_id IS NOT NULL)
              AND (d.search_title @@ q.query OR c.search_content @@ q.query)
            """;

    // The excerpt is only built for the rows of the page, since ts_headline reads the whole text.
    // ts_headline drops anything that looks like an HTML tag, which would gut XML and code
    // snippets, so '<' is swapped for a placeholder first and swapped back by SnippetParser.
    private static final String SEARCH = """
            SELECT h.document_id, h.title, h.document_type, h.owner_id, h.role, h.updated_at,
                   ts_headline('simple', replace(left(c.content, 200000), '<', :lt), to_tsquery('simple', :tsq),
                               :options) AS headline
            FROM (SELECT d.document_id, d.title, d.document_type, d.owner_id, p.role, d.updated_at,
                         ts_rank(d.search_title, q.query) * 2 + ts_rank(c.search_content, q.query) AS rank
                  """ + MATCHES + """
                  ORDER BY rank DESC, d.updated_at DESC, d.document_id
                  LIMIT :limit OFFSET :offset) h
            JOIN document_content c ON c.document_id = h.document_id
            ORDER BY h.rank DESC, h.updated_at DESC, h.document_id
            """;

    private static final String COUNT = "SELECT count(*) " + MATCHES;

    private static final String HEADLINE_OPTIONS = "StartSel=" + SnippetParser.START + ",StopSel=" + SnippetParser.STOP
            + ",MaxFragments=2,MaxWords=20,MinWords=8,FragmentDelimiter=\" … \"";

    private final NamedParameterJdbcTemplate jdbc;

    @Override
    public List<Hit> search(UUID userId, String tsQuery, int limit, long offset) {
        MapSqlParameterSource params = params(userId, tsQuery)
                .addValue("limit", limit)
                .addValue("offset", offset)
                .addValue("options", HEADLINE_OPTIONS)
                .addValue("lt", String.valueOf(SnippetParser.LESS_THAN));
        return jdbc.query(SEARCH, params, (rs, i) -> Hit.builder()
                .documentId(rs.getObject("document_id", UUID.class))
                .title(rs.getString("title"))
                .type(DocumentType.valueOf(rs.getString("document_type")))
                .ownerId(rs.getObject("owner_id", UUID.class))
                .role(rs.getString("role") == null ? null : DocumentRole.valueOf(rs.getString("role")))
                .updatedAt(rs.getTimestamp("updated_at").toInstant())
                .headline(rs.getString("headline"))
                .build());
    }

    @Override
    public long count(UUID userId, String tsQuery) {
        Long total = jdbc.queryForObject(COUNT, params(userId, tsQuery), Long.class);
        return total == null ? 0 : total;
    }

    private static MapSqlParameterSource params(UUID userId, String tsQuery) {
        return new MapSqlParameterSource().addValue("userId", userId).addValue("tsq", tsQuery);
    }
}
