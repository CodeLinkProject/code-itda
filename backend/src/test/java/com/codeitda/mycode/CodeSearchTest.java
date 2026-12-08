package com.codeitda.mycode;

import static org.junit.jupiter.api.Assertions.*;
import java.util.*;
import org.junit.jupiter.api.Test;

class CodeSearchTest {
    @Test void splitsAndPreservesLines() {
        var chunks = CodeSearch.split("a", "repo", "x.java", "one\ntwo\nthree", 2);
        assertEquals(2, chunks.size());
        assertEquals(3, chunks.get(1).startLine());
        assertEquals(3, chunks.get(1).endLine());
    }
    @Test void scopesDeduplicatesAndRejectsUnrelated() {
        var chunks = new ArrayList<CodeSearch.Chunk>();
        chunks.addAll(CodeSearch.split("a", "r", "one.sql", "SELECT users FROM accounts", 10));
        chunks.addAll(CodeSearch.split("a", "r", "two.sql", "SELECT users FROM accounts", 10));
        chunks.addAll(CodeSearch.split("b", "r", "secret.sql", "SELECT users", 10));
        chunks.addAll(CodeSearch.split("a", "other", "other.sql", "SELECT users", 10));
        var results = CodeSearch.search(chunks, "a", Set.of("r"), "SELECT users", 10, 0);
        assertEquals(1, results.size());
        assertEquals("a", results.get(0).chunk().owner());
        assertTrue(CodeSearch.search(chunks, "a", Set.of("r"), "pivot", 10, 0).isEmpty());
    }

    @Test void chunkBoundariesAffectJoinEvidence() {
        String sql = "JOIN orders o\nON customer.id = o.customer_id";
        var join = MyCodeConcepts.find("JOIN");
        var split = CodeSearch.split("a", "r", "query.sql", sql, 1);
        var together = CodeSearch.split("a", "r", "query.sql", sql, 40);
        assertTrue(split.stream().noneMatch(chunk -> MyCodeConcepts.mock(join, chunk).relevant()));
        assertTrue(MyCodeConcepts.mock(join, together.getFirst()).relevant());
        assertEquals(2, together.getFirst().endLine());
    }
}
