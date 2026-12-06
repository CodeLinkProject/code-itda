# 데이터베이스 개념 콘텐츠 검토

DB 2영역·5단원·30개 개념의 코드와 제목을 유지하며 설명·SQL 예시·DBMS 구분을 1차 검토했다.
8개 개념은 정의나 경계 조건을 보완했다. AI를 활용한 검토 기록이며 배포 전 사람의 최종 검토가 필요하다.

## 개념별 검토 결과

| 코드 | 개념 | 확인 항목과 처리 |
|---|---|---|
| DB-01-01-01 | 데이터 모델의 이해 | 개념·논리·물리 모델 구분, N:M 분해 설명 유지 |
| DB-01-01-02 | 엔터티 | 대상·인스턴스·속성 구분 유지 |
| DB-01-01-03 | 속성 | 도메인·파생 속성·CHECK 버전 구분 유지 |
| DB-01-01-04 | 관계 | 외래키만으로 전체 필수 참여를 강제할 수 없다는 설명 유지 |
| DB-01-01-05 | 식별자 | 후보키 최소성·복합키·재수강 식별 범위 유지 |
| DB-01-02-01 | 정규화 | 모든 후보키와 비주요 속성, 3NF의 정확한 함수 종속 조건 보완 |
| DB-01-02-02 | 관계와 조인의 이해 | 1:N 조인의 행 증가·집계 기준 유지 |
| DB-01-02-03 | 모델이 표현하는 트랜잭션의 이해 | ACID·트랜잭션 경계·이체 예시의 업무 검증 한계 유지 |
| DB-01-02-04 | Null 속성의 이해 | 3값 논리·COUNT·빈 문자열의 DBMS 차이 유지 |
| DB-01-02-05 | 본질식별자 vs 인조식별자 | 인조 PK와 업무 UNIQUE 제약의 차이 유지 |
| DB-02-01-01 | 관계형 데이터베이스 개요 | 관계 모델과 SQL 중복, 정렬 비보장 설명 유지 |
| DB-02-01-02 | SELECT 문 | 명시 컬럼·별칭·정렬 설명 유지 |
| DB-02-01-03 | 함수 | 문자 수·바이트 수·NULL 대체 설명 유지 |
| DB-02-01-04 | WHERE 절 | NOT IN에 NULL이 섞일 때의 UNKNOWN 예시 추가 |
| DB-02-01-05 | GROUP BY - HAVING 절 | ONLY_FULL_GROUP_BY 기본 활성화·함수 종속 예외 보완 |
| DB-02-01-06 | ORDER BY 절 | 고유 보조 키·NULL 정렬 차이 유지 |
| DB-02-01-07 | 조인 | LEFT JOIN의 WHERE 조건·미매칭 행 설명 유지 |
| DB-02-01-08 | 표준 조인 | ON·USING·NATURAL JOIN 및 MySQL FULL OUTER JOIN 미지원 구분 유지 |
| DB-02-02-01 | 서브쿼리 | 스칼라 결과 0행=NULL, 2행 이상=오류 조건 명확화 |
| DB-02-02-02 | 집합 연산자 | UNION 중복·MySQL 8.0.31 이상 INTERSECT·EXCEPT 지원 확인 |
| DB-02-02-03 | 그룹 함수 | ROLLUP·GROUPING과 타 DBMS CUBE·GROUPING SETS 구분 유지 |
| DB-02-02-04 | 윈도우 함수 | ROWS·기본 RANGE 프레임 설명, 명시 ROWS 누계 예시 추가 |
| DB-02-02-05 | Top N 쿼리 | 최대 N개·점수 수준·동률 순위 차이, DENSE_RANK 예시 보완 |
| DB-02-02-06 | 계층형 질의와 셀프 조인 | 재귀 종료·깊이 제한과 완전한 순환 검출의 차이 유지 |
| DB-02-02-07 | PIVOT / UNPIVOT 절 | MySQL 대체 CASE 집계·UNION ALL, NULL 처리 구분 유지 |
| DB-02-02-08 | 정규 표현식 | ICU·이스케이프·콜레이션·검증 범위 주의 유지 |
| DB-02-03-01 | DML | autocommit·WHERE 누락·영향 행 수 확인 설명 유지 |
| DB-02-03-02 | TCL | ROLLBACK TO SAVEPOINT가 트랜잭션을 종료하지 않음을 추가 |
| DB-02-03-03 | DDL | 원자적 DDL과 사용자 ROLLBACK의 차이, TEMPORARY 예외 보완 |
| DB-02-03-04 | DCL | CREATE USER 선행·최소 권한·학습 예시 구분 유지 |

## 기존 데이터 반영

신규 DB는 갱신된 `004_concept_seed.sql`을 사용한다.
이미 콘텐츠를 넣은 DB에서는 004가 기존 내용을 덮어쓰지 않으므로 `005_concept_content_review.sql`을 별도로 적용한다.
005는 concept_code와 변경 필드의 원래 초안을 조건으로 사용한다. 이미 보완됐거나 개별 수정된 행은 건너뛴다.
ID·개념 코드·학습 완료 기록은 변경하지 않는다. 전체 일괄 삭제·재생성은 하지 않는다.

MySQL 클라이언트 예시:

Windows에서는 `powershell -ExecutionPolicy Bypass -File scripts/apply-concept-review.ps1`로 비밀번호를 직접 입력해 적용할 수 있다.
스크립트는 변경 전후 개념·완료 기록 수와 변경 후 콘텐츠 해시를 `logs/concept-content-review.result.txt`에 남긴다. 비밀번호는 저장하지 않는다.

```sql
USE code_itda;
SET NAMES utf8mb4;
START TRANSACTION;
SOURCE C:/Users/dabae/Desktop/backendtp/code-itda/database/005_concept_content_review.sql;
COMMIT;
```

005는 기존 초안이 온전히 남아 있으면 8행을 수정한다. 사용자별 수정 때문에 건너뛴 행은 별도로 비교한다.
반복 실행해도 최초 완료 시각과 콘텐츠 ID를 바꾸지 않는다.

## 예시 사용 범위

SQL 예시는 개념을 설명하는 텍스트로 표시한다. 서로 다른 개념의 students 등은 독립적인 예시 스키마이며,
서비스 실제 members·concepts 테이블의 실행 스크립트가 아니다. 자동으로 실행하지 않는다.
실제 서비스 DB에서 이체·DDL·권한 예시를 실행하지 않는다.

## 참고 근거

- [Purdue 정규화 강의 자료](https://www.cs.purdue.edu/homes/cs541/other_handouts/normalization.pdf): 후보키·2NF·3NF 정의.
- [MySQL GROUP BY 처리](https://dev.mysql.com/doc/refman/8.0/en/group-by-handling.html): ONLY_FULL_GROUP_BY와 함수 종속.
- [MySQL 스칼라 서브쿼리](https://dev.mysql.com/doc/refman/8.0/en/scalar-subqueries.html): 빈 결과의 NULL 처리.
- [MySQL 윈도우 함수](https://dev.mysql.com/doc/refman/8.0/en/window-function-descriptions.html), [프레임](https://dev.mysql.com/doc/refman/8.0/en/window-functions-frames.html): 순위·동률·계산 범위.
- [MySQL 집합 연산](https://dev.mysql.com/doc/refman/8.0/en/set-operations.html): 8.0.31 이상 INTERSECT·EXCEPT.
- [MySQL ROLLUP](https://dev.mysql.com/doc/refman/8.0/en/group-by-modifiers.html), [PostgreSQL 그룹화](https://www.postgresql.org/docs/18/queries-table-expressions.html): DBMS별 집계 구문.
- [MySQL 트랜잭션 제어](https://dev.mysql.com/doc/refman/8.0/en/commit.html), [암묵적 COMMIT](https://dev.mysql.com/doc/refman/8.0/en/implicit-commit.html): 종료·DDL·임시 테이블 예외.
- [MySQL 재귀 CTE](https://dev.mysql.com/doc/refman/8.0/en/with.html), [정규 표현식](https://dev.mysql.com/doc/refman/8.0/en/regexp.html): 버전·종료·패턴 주의사항.

## 반영 확인

2026-12-05 로컬 MySQL에서 8행을 갱신했다. 변경 전후 개념·완료 기록 수가 동일하며,
보완한 8개 개념의 content/example/dialect_note 총 24개 필드의 SHA-256이 원본 JSON과 일치한다.
콘텐츠 수정 SQL의 멱등성·개별 수정 보호·ID와 최초 완료 시각 보존을 포함한 전체 31개 테스트가 통과했다.

## 2026-12-06 기술 재검토

30개 원본 JSON의 설명·예시·DBMS 주의사항을 다시 확인했다. 이번에는 추가 텍스트 수정이 필요한 오류를 발견하지 않아 콘텐츠·ID·코드·기존 학습 기록을 유지했다.

`scripts/verify-content.ps1`로 실제 MySQL의 별도 난수 DB에서 38개 검사를 실행해 모두 통과했다. 키·CHECK·관계·조인 행 수, NULL/빈 문자열/NOT IN, 정렬·GROUP BY/HAVING, 스칼라 빈 결과, UNION/INTERSECT/EXCEPT, ROLLUP/GROUPING, RANK/DENSE_RANK/ROWS 누계, 재귀 CTE, 조건부 집계, 정규식, 트랜잭션·SAVEPOINT·ROLLBACK·ALTER 동작을 포함한다. 예시의 업무 조건을 재현한 고정 fixture이며 모든 설명을 자동 증명하는 검사는 아니다. DCL은 실제 사용자 생성·권한 변경을 하지 않고 기존 공식 문서 검토를 유지한다.

검사 후 해당 실행이 만든 격리 DB만 삭제했다. 서비스 DB의 콘텐츠를 실행하거나 바꾸지 않는다. 기획이 요구한 사람의 최종 콘텐츠 검토는 이 AI 기술 재검토와 구분한다.
