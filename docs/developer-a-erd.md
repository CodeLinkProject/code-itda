# 개발자 A ERD

현재 SQL 001~003·006~010을 적용한 13개 테이블의 물리 구조다. 모든 PK는 BIGINT AUTO_INCREMENT다.
statistics는 기존 기록을 조회하며 settings는 member_settings에 화면 기본값을 저장한다.
도메인 간 공통 키의 팀 채택 상태는 [공동 검토안](concept-learning-contract-proposal.md)을 따른다.

```mermaid
erDiagram
    members ||--o{ auth_sessions : has
    members ||--o| github_identities : links
    github_identities ||--o{ github_repository_selections : selects
    auth_sessions ||--o{ refresh_tokens : retains
    members ||--o{ concept_learning_records : completes
    members ||--o| member_settings : configures
    members ||--o| member_email_verifications : verifies
    members ||--o{ account_mail_tokens : receives
    subjects ||--o{ subject_areas : contains
    subject_areas ||--o{ subject_units : contains
    subject_units ||--o{ concepts : contains
    concepts ||--o{ concept_learning_records : recorded_in

    member_settings {
        BIGINT id PK
        BIGINT member_id FK,UK
        VARCHAR12 concept_filter
        INT statistics_days
    }
    member_email_verifications {
        BIGINT id PK
        BIGINT member_id FK,UK
        VARCHAR254 email
        DATETIME6 verified_at
    }
    account_mail_tokens {
        BIGINT id PK
        CHAR64 hash UK
        BIGINT member_id FK
        VARCHAR20 purpose
        VARCHAR254 email
        CHAR64 credential_digest
        DATETIME6 expires_at
        BOOLEAN consumed
    }
    members {
        BIGINT id PK
        VARCHAR254 email UK
        VARCHAR100 password_hash
        VARCHAR30 nickname
        TIMESTAMP6 created_at
    }
    github_identities {
        BIGINT id PK
        BIGINT member_id FK,UK
        BIGINT github_user_id UK
        VARCHAR100 github_login
        TIMESTAMP6 linked_at
    }
    github_repository_selections {
        BIGINT id PK
        BIGINT identity_id FK
        BIGINT github_repository_id
        VARCHAR100 owner
        VARCHAR100 name
        TIMESTAMP6 selected_at
    }
    auth_sessions {
        BIGINT id PK
        VARCHAR36 session_key UK
        BIGINT member_id FK
        CHAR64 current_hash
        TIMESTAMP6 expires_at
        TIMESTAMP6 revoked_at "nullable"
    }
    refresh_tokens {
        BIGINT id PK
        CHAR64 token_hash UK
        BIGINT session_id FK
    }
    subjects {
        BIGINT id PK
        VARCHAR20 subject_code UK
        VARCHAR100 name
        INT display_order
    }
    subject_areas {
        BIGINT id PK
        BIGINT subject_id FK
        VARCHAR20 area_code UK
        VARCHAR100 name
        INT display_order
    }
    subject_units {
        BIGINT id PK
        BIGINT area_id FK
        VARCHAR20 unit_code UK
        VARCHAR100 name
        INT display_order
    }
    concepts {
        BIGINT id PK
        BIGINT unit_id FK
        VARCHAR20 concept_code UK
        VARCHAR100 title
        VARCHAR500 summary
        TEXT content
        TEXT example
        TEXT dialect_note
        INT display_order
    }
    concept_learning_records {
        BIGINT id PK
        BIGINT member_id FK
        BIGINT concept_id FK
        TIMESTAMP6 completed_at
    }
```

## 키와 제약조건

- members·subjects·subject_areas·subject_units·concepts·concept_learning_records의 PK는 BIGINT AUTO_INCREMENT다.
- github_identities의 PK도 BIGINT AUTO_INCREMENT이며 member_id·github_user_id는 각각 UNIQUE다. 사용자명은 식별 키로 사용하지 않는다.
- 010 이후 모든 테이블의 id는 BIGINT AUTO_INCREMENT다. auth_sessions.session_key는 JWT sid로 사용하는 UUID UNIQUE 값이며, Refresh·메일 토큰 해시는 별도 UNIQUE 컬럼이다. 회원별 인증 상태·학습 설정의 member_id도 UNIQUE/FK다.
- 이메일, 과목·영역·단원·개념 코드는 각각 UNIQUE다. 닉네임은 중복을 허용한다.
- concept_learning_records의 UNIQUE(member_id, concept_id)는 최초 완료를 한 건으로 제한한다.
- revoked_at만 NULL을 허용하고 나머지 컬럼은 NOT NULL이다.
- github_repository_selections의 UNIQUE(identity_id, github_repository_id)는 같은 연결의 중복 선택을 막는다. 최대 2개는 회원 행 잠금과 서비스 검증으로 제한한다.
- github_repository_selections.identity_id만 ON DELETE CASCADE를 사용하며, 나머지 명시된 외래키는 기본 삭제 제한을 사용한다.
- auth_sessions.member_id와 refresh_tokens.session_id에는 명시적인 인덱스가 있다. 다른 외래키 인덱스는 MySQL이 제약조건에 필요한 인덱스를 생성할 수 있다.
- TIMESTAMP(6)는 UTC 기준으로 저장하고 애플리케이션은 Instant로 다룬다. DB 세션 시간대·표시 변환과 논리 집계 시간대를 구분한다.

## 데이터 생명주기

회원은 여러 로그인 세션을 가질 수 있고, 한 세션에는 회전 전·후 Refresh 해시가 남는다.
쿠키 원문은 저장하지 않으며 소비된 해시를 재사용하면 세션을 폐기한다.
폐기된 세션도 원래 만료까지 보존한 뒤 토큰→세션 순서로 정리한다.

콘텐츠 수정은 concept_code로 대상을 찾고 기존 PK를 유지한다.
학습 완료 기록은 콘텐츠와 별도이므로 설명을 보완해도 사용자 학습 기록은 유지된다.
B의 문제 초기 데이터도 로컬마다 다를 수 있는 ID 대신 concept_code로 조회해 연결한다.

## SQL 적용 순서

1. `database/001_member_auth.sql`: 회원 테이블. 기존 테이블이 있으면 재실행하지 않는다.
2. `database/002_auth_sessions.sql`: 세션과 Refresh 해시.
3. `database/003_concept_schema.sql`: 과목·개념·완료 기록.
4. `database/004_concept_seed.sql`: 없는 코드의 초기 데이터만 추가.
5. `database/005_concept_content_review.sql`: 기존 초안과 일치하는 8개 개념의 텍스트 보완.
6. `database/006_github_identities.sql`: 회원의 GitHub 고유 ID 연결. 한 번만 생성한다.
7. `database/007_github_repository_selections.sql`: 연결별 공개 저장소 선택. 006 이후 한 번만 생성한다.

8. `database/008_account_mail.sql`: 이메일 인증 상태·일회용 인증/재설정 토큰. 기존 테이블·회원 데이터는 변경하지 않는다.
9. `database/009_member_settings.sql`: 계정별 개념맵 기본 필터·통계 기간. 회원당 최대 한 행, 허용 값 CHECK 제약.
10. `database/010_primary_key_alignment.sql`: 숫자 자동 증가 PK 통일. 기존 DB는 서버 중지·백업 후 적용하며 세션 UUID·해시·회원 연결을 보존한다.

001~003은 생성 SQL이며 멱등 마이그레이션이 아니다. 004는 반복 실행해도 기존 내용을 덮어쓰지 않고, 005는 변경 대상 필드가 원래 초안과 일치할 때만 갱신한다.

현재 총 13개 테이블이다. `member_email_verifications`는 자동 증가 id PK와 member_id UNIQUE/FK를 사용하고 email·verified_at을 저장한다. `account_mail_tokens`는 자동 증가 id를 PK, hash(CHAR64)를 UNIQUE, member_id를 FK로 사용하며 purpose·email·credential_digest(CHAR64)·expires_at·consumed를 저장한다. 두 테이블의 FK는 기본 삭제 제한이며 모든 컬럼이 NOT NULL이다. 신규 날짜 컬럼은 DATETIME(6)이며 JDBC UTC 설정과 Instant를 사용한다. 회원은 인증 상태를 최대 한 건, 토큰은 여러 건 가질 수 있다. 토큰의 회원+목적·만료일에 인덱스가 있다. 원문 토큰은 저장하지 않는다. 세부 생명주기는 [이메일 명세](account-mail.md)를 따른다.

`spring.jpa.hibernate.ddl-auto=none`은 유지한다. B 도메인의 테이블·외래키는 이 ERD에 추가하지 않았다.
006은 A의 로컬 인증 구현이며 공통 채택 전에 연결 계약을 팀에서 검토한다. GitHub Access Token·Client Secret은 테이블에 저장하지 않는다.
