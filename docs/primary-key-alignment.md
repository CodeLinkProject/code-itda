# 기획 PK 규칙 정리

TXT의 `BIGINT AUTO_INCREMENT` 규칙에 맞춰 A 테이블 13개의 PK를 통일했다. 001~009는 기존 이력으로 유지하고 최종 물리 구조는 `database/010_primary_key_alignment.sql`까지 적용한 상태다. 기존 회원·개념 ID와 학습 완료 기록은 변경하지 않는다.

| 테이블 | 기존 구조 | 010 이후 구조 |
|---|---|---|
| auth_sessions | UUID id PK | BIGINT id 자동 증가 PK, 기존 UUID는 session_key UNIQUE |
| refresh_tokens | token_hash PK, UUID session_id FK | BIGINT id 자동 증가 PK, token_hash UNIQUE, 숫자 session_id FK |
| account_mail_tokens | hash PK | BIGINT id 자동 증가 PK, hash UNIQUE |
| member_email_verifications | member_id PK/FK | BIGINT id 자동 증가 PK, member_id UNIQUE/FK |
| member_settings | member_id PK/FK | BIGINT id 자동 증가 PK, member_id UNIQUE/FK |

인증 JWT의 sid는 기존 UUID인 session_key를 그대로 사용한다. PK를 클라이언트 인증값으로 노출하지 않으며 Refresh 토큰·메일 링크 원문도 DB에 저장하지 않는다. Refresh 행의 session_id는 기존 UUID로 부모를 찾아 새 숫자 PK에 연결한다. current_hash·이전 Refresh 해시·원래 만료/폐기 시각을 보존한다. 쿠키 경로·토큰 수명·회원 API 응답은 유지한다.

## 적용과 복구

백엔드를 중지한 뒤 최신 `start-account-mail.ps1` 또는 `start-github-oauth.ps1`로 시작한다. 기존 로컬 DB를 검사하고 필요한 경우 다음 순서로 처리한다.

1. 별도 난수 DB에서 기존 행을 넣어 010을 실행하고 값·참조 관계·재실행 시 ID 보존·새 행 자동 증가를 검증한다.
2. `mysqldump --single-transaction`으로 code_itda 전체를 `logs/backups/before-010-*.sql`에 백업한다. 성공하지 않으면 변경하지 않는다.
3. 서비스 DB에 010을 적용한다. 회원·과목·영역·단원·개념·학습 기록·GitHub 연결·저장소 선택의 CHECKSUM과 인증/메일/설정의 건수·업무 값 집계 검사를 전후 비교한다.
4. A 테이블 13개의 id가 BIGINT·PK·AUTO_INCREMENT인지 확인한 뒤 서버를 시작한다.

MySQL DDL은 문장별 커밋이므로 전체 마이그레이션이 하나의 트랜잭션으로 롤백되지는 않는다. 010은 완료된 단계를 검사해 재실행할 수 있도록 작성했다. 예상하지 않은 FK·스키마·없는 세션 참조가 있으면 중단한다. 실패한 경우 서버를 시작하거나 테이블을 삭제하지 말고 상태·백업을 확인한다. 백업 복원은 현재 DB를 덮어쓸 수 있으므로 별도 복구 작업으로 검토한다.

DB 백업에는 이메일·비밀번호 해시 등 개인 데이터가 포함된다. Git 제외 경로 logs/backups에만 보관하며 소스 스냅샷·실행 패키지에 포함하지 않는다. 비밀번호는 mysqldump 명령 인자나 로그에 넣지 않고 프로세스 환경으로만 전달한다.

## 검증 결과

2026-12-06: 격리 DB의 기존 회원/세션/Refresh/메일/설정 값을 비교하고 재실행 후 ID 유지·새 FK 연결을 확인했다. 실제 서비스 DB에서도 010과 데이터 보존 검사가 통과했다. 상태는 `logs/primary-key-fixture.result.txt`, `logs/primary-key-alignment.result.txt`에 기록한다.

변경 후 실제 HTTP로 로그인·Refresh 회전·문자열 session_key 유지·재사용 시 JWT 폐기·설정 저장/복원·30개 개념 조회·로그아웃을 확인했다. 로컬 메일 전체 흐름도 통과했다. Windows PowerShell은 원시 Cookie 헤더 전달 대신 CookieContainer를 사용하도록 확인 도우미를 보완했고 해당 전달 방식을 실제 서버와 확인했다. 변경 전 Refresh 쿠키를 보관해 재시작 전후 비교하는 도우미는 `start-compliance-check.ps1`이다. 최초 전후 HTTP 확인은 PowerShell 쿠키 전달 문제로 완료되지 않았으므로, 기존 값 보존의 직접 근거는 SQL 전후 비교와 격리 fixture다.

auth.mail은 MemberService를 통해 회원 행 잠금·이메일/자격 지문 조회·비밀번호 교체를 수행한다. BCrypt 검증·저장은 member에서 처리하고 원래 트랜잭션 안에서 세션 폐기를 함께 커밋한다. `ProjectContractTests`가 모든 엔티티의 숫자 생성 PK와 다른 top-level 도메인 Repository 직접 의존을 검사한다. github.oauth와 github.repository는 같은 github 도메인의 내부 패키지다.
