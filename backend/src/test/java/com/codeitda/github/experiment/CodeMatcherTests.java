package com.codeitda.github.experiment;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CodeMatcherTests {
    private final CodeMatcher matcher=new CodeMatcher();
    @Test void coversAgreedThirtyCodes() {
        assertEquals(30,matcher.supportedCodes().size());
        assertTrue(matcher.supportedCodes().contains("DB-01-01-01"));
        assertTrue(matcher.supportedCodes().contains("DB-02-03-04"));
    }
    @Test void returnsActualEvidenceLineAndStableSnippetRange() {
        String source="package demo;\n\n@Entity\nclass Student {\n  @Id Long id;\n}\n";
        var result=matcher.match("DB-01-01-02","Student.java",source).orElseThrow();
        assertEquals(3,result.evidenceLine());
        assertEquals(1,result.startLine());
        assertEquals(6,result.endLine());
        assertTrue(result.snippet().contains("@Entity"));
        assertFalse(result.indirect());
    }
    @Test void commentsAreNotCodeEvidenceAndNoMatchIsEmpty() {
        String source="// SELECT example\n/*\nSELECT another_example\n*/\n-- SELECT SQL comment\nclass Student {}";
        assertTrue(matcher.match("DB-02-01-02","Student.java",source).isEmpty());
        assertTrue(matcher.match("unknown","Student.java","SELECT 1").isEmpty());
    }
    @Test void normalizationIsOnlyAnIndirectClue() {
        var result=matcher.match("DB-01-02-01","schema.sql","FOREIGN KEY (student_id) REFERENCES students(id)").orElseThrow();
        assertTrue(result.indirect());
        assertTrue(result.explanation().contains("정규형을 판정하지 않습니다"));
    }
    @Test void sensitiveAssignmentsTokensAndMultilineKeysAreMaskedWithoutMovingLines() {
        String source="@Entity\nString password = \"example-only\";\napi_key: example-only\n-----BEGIN PRIVATE KEY-----\nexample-only-key-body\n-----END PRIVATE KEY-----\n@Id Long id;";
        String cleaned=CodeMatcher.sanitize(source);
        assertEquals(source.split("\n").length,cleaned.split("\n").length);
        assertFalse(cleaned.contains("example-only"));
        assertTrue(cleaned.contains("@Id Long id"));
        assertTrue(matcher.match("DB-01-01-02","Student.java",cleaned).orElseThrow().snippet().contains("줄 숨김"));
    }
    @Test void excludesSensitiveGeneratedTestAndUnsupportedFiles() {
        assertTrue(PublicCodeCollector.eligible("src/Student.java"));
        assertTrue(PublicCodeCollector.eligible("db/migration/V1__schema.sql"));
        for(String path:new String[]{".env","config/application.yml","src/credentials.xml","node_modules/a/index.js","target/A.java","src/test/A.java","a.test.ts","a.d.ts","../schema.sql","key.pem"}) {
            assertFalse(PublicCodeCollector.eligible(path),path);
        }
    }
}
