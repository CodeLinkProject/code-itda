package com.codeitda.github.experiment;

import java.util.*;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

@Component
public class CodeMatcher {
    private record Rule(String regex, String explanation, boolean indirect) {}
    public record Match(String path, int startLine, int endLine, int evidenceLine, String snippet,
                        String explanation, boolean indirect, int signalCount) {}
    private static final Pattern SENSITIVE = Pattern.compile(
        "(?i)(password|passwd|secret|token|api[_-]?key|authorization|private[_-]?key)[\\w.\\-\\\"']*\\s*[:=]|"
        + "\\b(?:gh[pousr]_[A-Za-z0-9_]{12,}|github_pat_[A-Za-z0-9_]+|sk-[A-Za-z0-9_-]{12,})|"
        + "\\bIDENTIFIED\\s+(?:WITH\\s+\\w+\\s+)?BY\\b|https?://[^\\s/:]+:[^\\s/@]+@");
    private static final Map<String, Rule> RULES = rules();
    private static Map<String, Rule> rules() {
        var rules = new LinkedHashMap<String, Rule>();
        put(rules,"DB-01-01-01","\\bCREATE\\s+TABLE\\b|@Entity\\b|@Table\\b","테이블·엔터티 선언은 데이터 모델의 구조를 살펴볼 단서입니다. 모델링의 적절성은 업무 규칙과 함께 검토해야 합니다.",true);
        put(rules,"DB-01-01-02","\\bCREATE\\s+TABLE\\b|@Entity\\b","테이블 또는 엔터티 선언에서 지속적으로 관리할 대상을 확인할 수 있습니다.",false);
        put(rules,"DB-01-01-03","@Column\\b|\\bCHECK\\s*\\(|\\bDECIMAL\\s*\\(","컬럼·타입·제약 선언은 속성의 값 범위와 필수 여부를 확인할 단서입니다.",false);
        put(rules,"DB-01-01-04","\\bFOREIGN\\s+KEY\\b|@(?:ManyToOne|OneToMany|OneToOne|ManyToMany)\\b","참조 키 또는 연관관계 선언에서 데이터 간 연결을 확인할 수 있습니다.",false);
        put(rules,"DB-01-01-05","\\bPRIMARY\\s+KEY\\b|\\bUNIQUE\\b|@Id\\b|@EmbeddedId\\b","키 선언은 인스턴스를 구별하는 기준을 확인할 단서입니다. 후보키의 최소성은 별도 검토가 필요합니다.",false);
        put(rules,"DB-01-02-01","\\bFOREIGN\\s+KEY\\b|@(?:ManyToOne|OneToMany)\\b","참조 관계는 테이블 분리를 살펴볼 간접 단서입니다. 함수 종속·후보키를 알 수 없으므로 이 코드만으로 정규형을 판정하지 않습니다.",true);
        put(rules,"DB-01-02-02","\\bJOIN\\b","조인 구문에서 모델의 연결 관계가 조회 조건에 어떻게 반영되는지 확인할 수 있습니다.",false);
        put(rules,"DB-01-02-03","@Transactional\\b|\\bSTART\\s+TRANSACTION\\b|\\bBEGIN\\s+TRANSACTION\\b","트랜잭션 선언은 함께 처리하려는 업무 범위를 살펴볼 단서입니다. 실제 원자성은 호출 경로·DB 설정도 확인해야 합니다.",false);
        put(rules,"DB-01-02-04","\\bIS\\s+(?:NOT\\s+)?NULL\\b|\\bCOALESCE\\s*\\(|nullable\\s*=","NULL 검사·대체 또는 NULL 허용 선언을 확인할 수 있습니다.",false);
        put(rules,"DB-01-02-05","\\bAUTO_INCREMENT\\b|@GeneratedValue\\b|\\bGENERATED\\s+.*IDENTITY\\b","자동 생성 식별자 선언은 인조식별자 사용의 단서입니다. 업무 중복 방지 제약은 별도로 확인해야 합니다.",false);
        put(rules,"DB-02-01-01","\\bCREATE\\s+TABLE\\b|\\bFOREIGN\\s+KEY\\b","테이블과 참조 제약은 관계형 구조를 살펴볼 단서입니다.",true);
        put(rules,"DB-02-01-02","\\bSELECT\\b","SELECT 구문에서 조회할 컬럼과 데이터 원본을 확인할 수 있습니다.",false);
        put(rules,"DB-02-01-03","\\b(?:COUNT|SUM|AVG|UPPER|LOWER|COALESCE|CHAR_LENGTH)\\s*\\(","함수 호출에서 집계·문자 변환·NULL 대체의 사용을 확인할 수 있습니다.",false);
        put(rules,"DB-02-01-04","\\bWHERE\\b|\\.where\\s*\\(","WHERE 또는 쿼리 빌더 조건에서 대상 행을 거르는 기준을 확인할 수 있습니다.",false);
        put(rules,"DB-02-01-05","\\bGROUP\\s+BY\\b|\\bHAVING\\b","그룹화 또는 집계 결과 조건을 확인할 수 있습니다.",false);
        put(rules,"DB-02-01-06","\\bORDER\\s+BY\\b|\\.orderBy\\s*\\(","정렬 구문에서 결과 순서와 동률 처리 기준을 확인할 수 있습니다.",false);
        put(rules,"DB-02-01-07","\\bJOIN\\b","조인 구문에서 여러 테이블을 연결하는 조건을 확인할 수 있습니다.",false);
        put(rules,"DB-02-01-08","\\b(?:INNER|LEFT|RIGHT|FULL|CROSS)\\s+(?:OUTER\\s+)?JOIN\\b|\\bUSING\\s*\\(","명시적인 조인 유형과 연결 문법을 확인할 수 있습니다.",false);
        put(rules,"DB-02-02-01","\\b(?:NOT\\s+)?EXISTS\\s*\\(|\\(\\s*SELECT\\b","서브쿼리 시작 또는 EXISTS 조건을 확인할 수 있습니다. 여러 줄 표현식은 이 실험에서 놓칠 수 있습니다.",false);
        put(rules,"DB-02-02-02","\\b(?:UNION|INTERSECT|EXCEPT|MINUS)\\b","집합 연산 구문에서 여러 조회 결과를 조합하는 방식을 확인할 수 있습니다.",false);
        put(rules,"DB-02-02-03","\\b(?:ROLLUP|CUBE|GROUPING)\\s*\\(|\\bWITH\\s+ROLLUP\\b|\\bGROUPING\\s+SETS\\b","다단계 집계 구문을 확인할 수 있습니다. 지원 문법은 사용하는 DBMS와 대조해야 합니다.",false);
        put(rules,"DB-02-02-04","\\bOVER\\s*\\(|\\b(?:ROW_NUMBER|DENSE_RANK|RANK|LAG|LEAD)\\s*\\(","윈도우 함수에서 분할·순서·계산 범위를 확인할 수 있습니다.",false);
        put(rules,"DB-02-02-05","\\bLIMIT\\s+|\\bFETCH\\s+FIRST\\b|\\bTOP\\s*\\(?\\d|\\bDENSE_RANK\\s*\\(","행 제한 또는 순위 계산은 Top N 조회를 확인할 단서입니다. 정렬과 필터를 함께 확인해야 합니다.",false);
        put(rules,"DB-02-02-06","\\bWITH\\s+RECURSIVE\\b|\\bCONNECT\\s+BY\\b","재귀 탐색 구문에서 시작 조건·반복 조건·종료 기준을 확인할 수 있습니다.",false);
        put(rules,"DB-02-02-07","\\b(?:PIVOT|UNPIVOT)\\b|\\bSUM\\s*\\(\\s*CASE\\b","피벗 또는 조건부 집계는 행·열 표현 변환을 살펴볼 단서입니다.",false);
        put(rules,"DB-02-02-08","\\bREGEXP(?:_LIKE|_REPLACE|_SUBSTR|_INSTR)?\\b","정규식 함수에서 문자열 패턴 검사·치환을 확인할 수 있습니다.",false);
        put(rules,"DB-02-03-01","\\bINSERT\\s+INTO\\b|\\bUPDATE\\s+[\\w`]+|\\bDELETE\\s+FROM\\b","데이터 변경 구문에서 대상·조건·트랜잭션 범위를 확인할 수 있습니다.",false);
        put(rules,"DB-02-03-02","\\b(?:COMMIT|ROLLBACK|SAVEPOINT)\\b","트랜잭션 확정·취소·중간 지점 제어를 확인할 수 있습니다.",false);
        put(rules,"DB-02-03-03","\\b(?:CREATE|ALTER|DROP|TRUNCATE)\\s+(?:TEMPORARY\\s+)?TABLE\\b","테이블 구조를 정의하거나 바꾸는 DDL 구문을 확인할 수 있습니다.",false);
        put(rules,"DB-02-03-04","\\bGRANT\\b|\\bREVOKE\\b","권한 부여·회수 구문에서 적용 대상과 최소 권한 범위를 확인할 수 있습니다.",false);
        return Collections.unmodifiableMap(rules);
    }
    private static void put(Map<String,Rule> rules,String code,String regex,String text,boolean indirect) {
        rules.put(code,new Rule(regex,text,indirect));
    }
    public Set<String> supportedCodes() { return RULES.keySet(); }

    public static String sanitize(String text) {
        var lines=text.replace("\r\n","\n").replace('\r','\n').split("\n",-1);
        boolean privateKey=false;
        for(int i=0;i<lines.length;i++) {
            String line=lines[i];
            if(line.contains("-----BEGIN") && line.contains("PRIVATE KEY-----")) privateKey=true;
            if(privateKey || SENSITIVE.matcher(line).find()) lines[i]="[민감정보 가능성이 있는 줄 숨김]";
            if(line.contains("-----END") && line.contains("PRIVATE KEY-----")) privateKey=false;
        }
        return String.join("\n",lines);
    }

    public Optional<Match> match(String code, String path, String sanitized) {
        Rule rule=RULES.get(code);
        if(rule==null) return Optional.empty();
        Pattern pattern=Pattern.compile(rule.regex(),Pattern.CASE_INSENSITIVE);
        String[] lines=sanitized.split("\n",-1);
        int first=-1, count=0;
        boolean blockComment=false;
        for(int i=0;i<lines.length;i++) {
            String line=lines[i].strip();
            if(blockComment) { if(line.contains("*/")) blockComment=false; continue; }
            if(line.startsWith("/*")) { blockComment=!line.contains("*/"); continue; }
            if(line.startsWith("//") || line.startsWith("--") || line.startsWith("#") || line.startsWith("*")) continue;
            if(pattern.matcher(line).find()) { if(first<0) first=i; count++; }
        }
        if(first<0) return Optional.empty();
        int from=Math.max(0,first-3),to=Math.min(lines.length,first+4);
        return Optional.of(new Match(path,from+1,to,first+1,String.join("\n",Arrays.copyOfRange(lines,from,to)),rule.explanation(),rule.indirect(),count));
    }
}
