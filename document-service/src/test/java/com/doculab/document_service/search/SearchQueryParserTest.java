package com.doculab.document_service.search;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class SearchQueryParserTest {

    @Test
    void everyWordMustMatchAndMayBeAPrefix() {
        assertThat(SearchQueryParser.toTsQuery("Quarterly  plan")).contains("quarterly:* & plan:*");
    }

    @Test
    void operatorsAndPunctuationCannotReachTheQuery() {
        assertThat(SearchQueryParser.toTsQuery("a & b | !c:* (d) <-> 'e'")).contains("a:* & b:* & c:* & d:* & e:*");
        assertThat(SearchQueryParser.toTsQuery("&|!:*()'\"")).isEmpty();
        assertThat(SearchQueryParser.toTsQuery("   ")).isEmpty();
        assertThat(SearchQueryParser.toTsQuery(null)).isEmpty();
    }

    @Test
    void keepsLettersOfAnyLanguageAndDigits() {
        assertThat(SearchQueryParser.toTsQuery("Café März v2")).contains("café:* & märz:* & v2:*");
    }

    @Test
    void limitsTermsAndTheirLengthAndDropsRepeats() {
        assertThat(SearchQueryParser.toTsQuery("a b a c d e f g h i j")).contains("a:* & b:* & c:* & d:* & e:* & f:* & g:* & h:*");
        assertThat(SearchQueryParser.toTsQuery("x".repeat(80))).contains("x".repeat(50) + ":*");
    }
}
