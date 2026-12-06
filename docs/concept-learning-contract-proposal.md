# 개념 학습 및 통계 연결 계약 — 공동 검토안

상태: 제안. 개발자 B의 확인을 받지 않았으며 공통 계약으로 확정하지 않는다.
기획 문서의 공통 데이터 구조 및 도메인 인터페이스 사전 합의 규칙을 따른다.
A의 개념 콘텐츠와 B의 퀴즈 초기 데이터는 concept_code로 연결한다.

## 확정된 기획을 유지하는 부분

- 과목 → 영역 → 단원 → 개념. DB 1과목, 2영역, 5단원, 30개 개념.
- 모든 테이블 PK는 BIGINT AUTO_INCREMENT, 개념 코드는 UNIQUE.
- DB-01-01-01 등 기획의 30개 코드를 그대로 유지한다.
- 문제 하나는 개념 하나에 연결한다. 퀴즈 스키마는 B가 설계한다.
- 실제 회원 PK는 members.id. 회원 정보는 MemberService를 통해 조회한다.
- API 기본 경로 /api/v1, 성공 data, 오류 code/message.
- UTC 저장, JPA ddl-auto=none, MySQL SQL은 database에서 관리.

## A 담당 테이블 제안

| 테이블 | 주요 컬럼 | 관계 |
|---|---|---|
| subjects | id, subject_code UNIQUE, name, display_order | 과목 |
| subject_areas | id, subject_id, area_code UNIQUE, name, display_order | 과목 1:N 영역 |
| subject_units | id, area_id, unit_code UNIQUE, name, display_order | 영역 1:N 단원 |
| concepts | id, unit_id, concept_code UNIQUE, title, summary, content, example, dialect_note, display_order | 단원 1:N 개념 |
| concept_learning_records | id, member_id, concept_id, completed_at | 회원/개념별 최초 완료 1건 |

개념 콘텐츠 content/example/dialect_note는 서버가 생성한 학습 텍스트로 제공한다.
HTML을 직접 삽입하지 않는다. SQL 예시는 코드 블록으로 표시한다.
학습 완료 버튼을 눌렀을 때 완료 처리하고, 동일 개념 재요청은 새 완료 건을 만들지 않는다.
회원·개념 UNIQUE로 동시 중복 완료를 방지한다.
최초 완료 일시는 보존한다. 재열람 자체는 학습 잔디에 집계하지 않는 안이다.
반복 학습 활동도 기록하려면 별도 이벤트 테이블 도입 여부를 공동 검토한다.

## 개념 API 제안

| Method | 경로 | 응답/처리 |
|---|---|---|
| GET | /subjects | 과목 목록 |
| GET | /subjects/{subjectId}/concept-map | 영역·단원·개념 트리와 현재 회원의 완료 여부 |
| GET | /concepts/{conceptId} | 코드·제목·본문·예시·DBMS 주의사항·완료 여부 |
| PUT | /concepts/{conceptId}/completion | 현재 회원의 완료를 멱등 처리 |

읽기와 쓰기 모두 회원 인증을 요구하는 안이다.
다른 도메인에 제공할 ConceptService:
- getById(long conceptId): 존재 확인과 개념 기본 정보
- getByCode(String conceptCode): 초기 퀴즈 연결 시 활용
- 목록 정렬은 display_order, 동률이면 id 순서

응답 개념 공통 필드: conceptId, conceptCode, title, unitId.
인증 사용자 ID는 서버가 JWT subject에서 추출하며 요청 body의 memberId는 받지 않는다.

## 통계를 위해 B에게 요청하는 계약

B의 내부 테이블 구조를 A가 정하지 않는다. 다음 정보를 조회 서비스 또는 전용 집계 쿼리로 제공받는다.

| 정보 | 필요한 필드 |
|---|---|
| 개별 풀이 | 회원 ID, 개념 ID, 문제 ID, 풀이 ID, 정오답, 풀이 일시, 신규/복습 구분 |
| 복습 예정 | 회원 ID, 개념 ID, 문제 ID, 복습 예정 일시, 처리 여부 |
| 세션 | 필요한 경우 학습 세션 ID 및 시작/완료 일시 |

개념 학습 진행률: 완료한 서로 다른 개념 수 / 해당 과목의 공개 개념 수.
초기 DB 과목의 분모는 30이다.
학습 잔디: Asia/Seoul 날짜 기준. UTC 조회 범위를 날짜 경계에 맞춰 변환한다.
날짜별 활동 수: 최초 개념 완료 건수 + 채점 완료 풀이 건수.
정답률: 채점 완료 풀이의 정답 건수 / 전체 채점 완료 풀이 건수.
취약 개념 제안: 풀이 3건 이상, 정답률 60% 미만. 표본 수를 함께 표시한다.
복습 현황: 예정/기한 경과/완료를 구분하되 B의 복습 알고리즘은 변경하지 않는다.
데이터가 없으면 0 또는 빈 배열을 반환하며 임의 학습 기록을 만들지 않는다.

## 공동 검토 요청

1. 개념 테이블 및 ConceptService 응답 필드가 B의 퀴즈 연결에 충분한가?
2. 개념 학습 완료는 최초 완료 1건만 저장해도 되는가?
3. B의 풀이·복습 조회 인터페이스와 데이터 타입을 어떻게 제공할 것인가?
4. 통계의 날짜 기준·진행률 분모·취약 개념 기준에 동의하는가?

합의 전에는 B 도메인 테이블과 FK를 생성하거나 변경하지 않는다.
공통 UI의 현재 초록색/버튼 스타일도 검토 전 초안이다.

## GitHub 인증 로컬 구현의 추가 검토 항목

A가 github_identities를 별도 테이블로 구현했다. 기존 members 컬럼·MemberView·B 도메인 테이블은 변경하지 않는다.
member_id와 github_user_id를 각각 UNIQUE로 두고, username이 바뀌어도 고유 ID로 로그인한다.
GitHub 토큰은 확인 요청에만 사용하며 DB에 보관하지 않는다.
신규 GitHub 회원은 확인된 이메일에 서비스 비밀번호를 설정하므로 기존 자체 인증 경로를 그대로 쓴다.
이메일만 같다는 이유로 자동 연결하지 않으며 기존 계정에서 명시적으로 연결한다.
최종 공동 채택 전에 이 구조·계정 연결 정책과 MyCode 토큰 사용 방식을 B와 함께 검토한다.
