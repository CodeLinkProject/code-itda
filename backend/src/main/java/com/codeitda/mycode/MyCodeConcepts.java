package com.codeitda.mycode;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

final class MyCodeConcepts {
    public record Concept(String code, String label, String description) {}
    record Example(Concept concept, Pattern evidence, String explanation) {}
    private static final List<Example> EXAMPLES = List.of(
        example("ENTITY", "엔터티", "entity CREATE TABLE @Entity persistent object schema",
            "@Entity\\b|\\bCREATE\\s+TABLE\\b", "테이블 또는 엔터티 선언에서 저장할 대상의 구조를 정의합니다."),
        example("ATTRIBUTE", "속성", "attribute column data type constraint @Column VARCHAR DECIMAL BIGINT NOT NULL",
            "@Column\\b|\\b(?:VARCHAR|DECIMAL|BIGINT)\\s*(?:\\(|NOT\\s+NULL)", "열 선언의 자료형 또는 제약 조건이 엔터티의 속성을 정의합니다."),
        example("RELATIONSHIP", "관계", "relationship FOREIGN KEY REFERENCES @ManyToOne @OneToMany",
            "\\bFOREIGN\\s+KEY\\b|@(?:ManyToOne|OneToMany|ManyToMany|OneToOne)\\b", "외래 키 또는 매핑 어노테이션이 두 엔터티 사이의 관계를 지정합니다."),
        example("IDENTIFIER", "식별자", "identifier PRIMARY KEY unique entity @Id",
            "\\bPRIMARY\\s+KEY\\b|@Id\\b", "기본 키 또는 @Id가 개별 행이나 엔터티를 식별합니다."),
        example("NORMALIZATION", "정규화", "normalization separate tables FOREIGN KEY normalization functional dependency 3NF",
            null, "정규형 판단에는 테이블 간 함수 종속성과 도메인 규칙이 필요합니다."),
        example("TRANSACTION", "트랜잭션", "transaction BEGIN START TRANSACTION COMMIT ROLLBACK @Transactional atomicity",
            "@Transactional\\b|\\bSTART\\s+TRANSACTION\\b|\\bBEGIN\\s+(?:TRANSACTION|WORK)\\b|\\bCOMMIT\\s*;|\\bROLLBACK\\s*;", "트랜잭션의 경계를 설정하거나 변경을 확정·취소합니다."),
        example("SELECT", "SELECT", "SELECT FROM projection columns SQL retrieve rows",
            "\\bSELECT\\b[\\s\\S]+?\\bFROM\\b", "SELECT가 조회할 열을 지정하고 FROM이 조회 대상을 지정합니다."),
        example("WHERE", "WHERE", "WHERE filtering predicates condition SQL rows",
            "\\bWHERE\\s+[\\w.]+\\s*(?:[=<>!]|IS\\b|IN\\b|LIKE\\b|BETWEEN\\b)", "WHERE 조건을 만족하는 행으로 연산 대상을 제한합니다."),
        example("JOIN", "JOIN", "JOIN INNER LEFT RIGHT CROSS ON relational rows",
            "\\bJOIN\\s+[\\w.]+\\s+(?:\\w+\\s+)?(?:ON|USING)\\b|\\bCROSS\\s+JOIN\\s+\\w+", "JOIN이 여러 테이블을 결합합니다. ON이나 USING이 있으면 해당 조건으로 행을 연결합니다."),
        example("DML", "DML", "INSERT INTO UPDATE SET DELETE FROM SQL mutate rows",
            "\\bINSERT\\s+INTO\\b|\\bUPDATE\\s+[\\w.]+\\s+SET\\b|\\bDELETE\\s+FROM\\b", "INSERT, UPDATE 또는 DELETE가 테이블의 데이터를 변경합니다."),
        example("DDL", "DDL", "CREATE TABLE ALTER TABLE DROP TABLE SQL schema definition",
            "\\b(?:CREATE|ALTER|DROP|TRUNCATE)\\s+(?:TABLE|VIEW|INDEX)\\b", "DDL 문이 데이터베이스 객체의 구조를 만들거나 변경합니다."),
        example("PIVOT_UNPIVOT", "PIVOT / UNPIVOT", "PIVOT UNPIVOT SQL rotate rows columns aggregation",
            "\\b(?:UNPIVOT|PIVOT)\\s*\\(", "PIVOT 또는 UNPIVOT으로 행과 열의 배치를 변환합니다.")
    );

    private static final Map<String, String> RULES = Map.ofEntries(
        Map.entry("DB-01-01-02", "ENTITY"), Map.entry("DB-01-01-03", "ATTRIBUTE"),
        Map.entry("DB-01-01-04", "RELATIONSHIP"), Map.entry("DB-01-01-05", "IDENTIFIER"),
        Map.entry("DB-01-02-01", "NORMALIZATION"), Map.entry("DB-01-02-02", "JOIN"),
        Map.entry("DB-01-02-03", "TRANSACTION"), Map.entry("DB-02-01-02", "SELECT"),
        Map.entry("DB-02-01-04", "WHERE"), Map.entry("DB-02-01-07", "JOIN"),
        Map.entry("DB-02-01-08", "JOIN"), Map.entry("DB-02-02-07", "PIVOT_UNPIVOT"),
        Map.entry("DB-02-03-01", "DML"), Map.entry("DB-02-03-02", "TRANSACTION"),
        Map.entry("DB-02-03-03", "DDL"));

    private MyCodeConcepts() {}

    static String rule(String conceptCode) { return RULES.get(conceptCode); }

    static List<Concept> catalog() { return EXAMPLES.stream().map(Example::concept).toList(); }

    static Example find(String code) {
        return EXAMPLES.stream().filter(item -> item.concept().code().equals(code)).findFirst()
            .orElseThrow(() -> new IllegalArgumentException("지원하지 않는 개념 코드입니다."));
    }

    static AiProviders.Verdict mock(Example concept, CodeSearch.Chunk chunk) {
        if (concept == null) return new AiProviders.Verdict(false, "이 검색에는 적용할 수 있는 로컬 검증 규칙이 없습니다.", true);
        if (concept.evidence() == null) return new AiProviders.Verdict(false, concept.explanation(), true);
        String code = String.join("\n", Arrays.stream(chunk.code().split("\n"))
            .filter(line -> !line.stripLeading().matches("^(--|//|#|/\\*|\\*).*")).toList());
        boolean matches = concept.evidence().matcher(code).find();
        return new AiProviders.Verdict(matches, matches ? concept.explanation() : "이 조각에서 해당 개념의 구문을 찾지 못했습니다.", false);
    }

    private static Example example(String code, String label, String description, String evidence, String explanation) {
        return new Example(new Concept(code, label, description),
            evidence == null ? null : Pattern.compile(evidence, Pattern.CASE_INSENSITIVE), explanation);
    }
}
