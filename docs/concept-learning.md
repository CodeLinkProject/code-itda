# 개념 학습 구현

기획 문서의 DB 1과목 · 2영역 · 5단원 · 30개 개념과 코드를 그대로 사용한다.
사용자가 해당 30개 개념을 기준으로 진행하도록 확인했다.
B의 quiz·learning·review 테이블과 알고리즘은 생성하거나 수정하지 않았다.
구현한 엔티티/API 계약은 B에게 공유하여 퀴즈 연결 시 활용한다.

## 로컬 실행
기존 인증 설정과 DB를 유지하고 아래 SQL을 순서대로 적용한다.
- database/003_concept_schema.sql: 테이블 생성. 최초 한 번 적용한다.
- database/004_concept_seed.sql: 코드 기반 초기 데이터. 여러 번 실행해도 중복 생성하지 않는다.
- database/005_concept_content_review.sql: 기존 초안의 8개 개념 설명·예시 보완. 기존 DB에 별도 적용하며 개별 수정은 보호한다.

초기 데이터는 database/concepts-db.json을 편집한 뒤
node scripts/generate-concept-seed.mjs로 재생성한다.
기존 코드의 콘텐츠를 자동 덮어쓰지 않는다. 이후 수정은 별도 UPDATE SQL로 관리한다.
JPA ddl-auto=none을 유지한다. 학습 예시 SQL은 화면에 표시할 텍스트이며 실행하지 않는다.
콘텐츠는 초안으로 사람이 최종 검토해야 한다.
30개 개념의 1차 검토와 보완 사항은 [콘텐츠 검토 기록](concept-content-review.md)을 참고한다.

## API

모든 API에 Authorization: Bearer {accessToken}이 필요하다.

| Method | 경로 | 결과 |
|---|---|---|
| GET | /api/v1/subjects | 과목 ID, 코드, 이름 목록 |
| GET | /api/v1/subjects/{subjectId}/concept-map | 과목→영역→단원→개념, 전체/완료 개념 수 |
| GET | /api/v1/concepts/{conceptId} | 설명·예시·DBMS 주의사항·완료 여부·완료 일시 |
| PUT | /api/v1/concepts/{conceptId}/completion | 멱등 완료 처리, 최초 completedAt 보존 |

회원 ID는 요청 body가 아닌 인증 JWT에서 추출한다.
정상 응답은 data, 오류는 code/message. 없는 과목·개념은 404.
완료 진행률은 과목 내 개념 수가 분모이며 초기 DB 과목은 30개다.
UTC로 마이크로초 단위 완료 시각을 보관한다. 화면에서는 브라우저 현지 시각으로 표시한다.
동시 완료는 회원 행 잠금으로 직렬화하고 UNIQUE(member_id,concept_id)로 중복도 차단한다.
현재는 최초 완료만 저장하고 단순 재열람이나 반복 완료를 추가 활동으로 세지 않는다.

## 데이터 관계

subjects 1:N subject_areas 1:N subject_units 1:N concepts.
members 1:N concept_learning_records N:1 concepts.
각 PK는 BIGINT AUTO_INCREMENT이며 concept_code는 UNIQUE다.
로컬 DB마다 ID가 다를 수 있으므로 B의 문제 seed는 concept_code로 개념을 조회하여 연결한다.
다른 도메인에는 ConceptService.getById / getByCode를 제공한다.
학습 기록 조회 구조와 B의 문제·복습 집계 인터페이스는 통계 구현 시 추가 합의가 필요하다.

## 화면
로그인 후 홈의 학습 시작 버튼 또는 /concepts에 접속한다.
개념명/코드 검색, 전체·미학습·완료 필터와 단원별 카드로 탐색한다.
카드를 선택하면 /concepts/{id}에서 학습하고 완료 버튼을 누른다.
개념맵으로 돌아가면 API를 다시 조회하므로 실제 완료 수를 보여준다.
화면은 기존 React/TypeScript/React Router에 추가했으며 새 학습 화면은 Tailwind CSS로 작성했다.
개념 학습 화면에서 해당 코드로 A의 [공개 MyCode 실험](mycode-experiment-a.md)에 진입한다. GitHub OAuth 계정 연결·최종 MyCode 통합은 후속 범위다.

## 검증
인증·개념·회원·통계와 인증 보완 테스트를 함께 검증한다. 개념 학습은 6개의 H2 통합 테스트다.
30개 코드·영역·단원 개수, 콘텐츠 존재, 중복 seed, 인증·404·잘못된 ID,
사용자별 완료 분리, 멱등 완료, 동시 완료를 검증한다.
seed 파일을 Gradle test 입력으로 선언하여 데이터 변경 시 테스트가 다시 실행된다.
콘텐츠 보완 SQL도 테스트 입력이며 초안 갱신·반복 적용·개별 수정 보호·완료 기록 보존을 검증한다.
실제 MySQL에도 스키마와 콘텐츠를 적용하고 API 조회·완료 기록을 확인한다.
프론트엔드 TypeScript 검사와 프로덕션 빌드를 수행한다.
자동 브라우저 테스트는 수행하지 않았다.

## 콘텐츠 참고
- MySQL SELECT: https://dev.mysql.com/doc/refman/8.0/en/select.html
- MySQL 윈도우: https://dev.mysql.com/doc/refman/8.0/en/window-functions-usage.html
- MySQL 재귀 CTE: https://dev.mysql.com/doc/refman/8.0/en/with.html
- MySQL 암묵적 COMMIT: https://dev.mysql.com/doc/refman/8.0/en/implicit-commit.html
- PostgreSQL 그룹화: https://www.postgresql.org/docs/18/queries-table-expressions.html
- Oracle SELECT/PIVOT: https://docs.oracle.com/en/database/oracle/oracle-database/19/sqlrf/SELECT.html
