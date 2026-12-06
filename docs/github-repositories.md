# GitHub 공개 저장소 선택

연결된 GitHub 계정의 공개 저장소를 페이지별로 조회하고, MyCode A 실험에서 사용할 저장소를 최대 2개 저장한다.
기존 공개 주소 직접 입력 분석도 유지한다. GitHub OAuth 토큰을 장기 저장하거나 비공개 코드를 읽지 않는다.

## 사용자 흐름

1. 설정에서 GitHub 계정을 연결한다. OAuth App 설정이 필요하면 [OAuth 안내](github-oauth.md)를 따른다.
2. 개념 학습 화면에서 MyCode 실험으로 이동한다.
3. 연결 계정의 공개 저장소 불러오기를 누르고 체크박스로 최대 2개를 선택한다.
4. 다른 페이지에서도 선택을 유지한다. 선택 저장하고 사용을 누르면 DB에 저장한다.
5. 저장한 저장소 모드에서 개념을 선택하고 분석한다. 최신 코드로 재분석도 같은 선택을 사용한다.
6. 새로고침하면 저장한 목록을 복원한다. 빈 목록을 저장하면 선택을 지운다.

GitHub 연결 전에도 주소 직접 입력으로 공개 코드를 분석할 수 있다.
저장 전 체크박스 변경은 분석에 반영되지 않는다. 화면은 저장한 목록과 편집 중인 선택을 구분한다.
GitHub 연결 해제 시 선택을 삭제하고, 나중에 다시 연결해도 자동으로 이전 목록을 복구하지 않는다.

## 조회와 검증

- 연결 레코드의 고유 GitHub 사용자 ID로 `/user/{account_id}`를 조회해 현재 사용자명을 찾는다.
- 예전 사용자명이 다른 사람에게 넘어가도 그 이름으로 대신 조회하지 않는다. 고유 ID가 사라지면 계정 조회 오류를 반환한다.
- `/users/{login}/repos?type=owner`를 30개씩 조회한다. 최대 100페이지이며 이후 결과가 있으면 limited=true를 표시한다.
- 다음 페이지는 GitHub Link 헤더의 rel=next 여부로 판단한다. 헤더의 URL 자체를 따라가지 않고 고정된 API 경로를 다시 구성한다.
- 연결 계정이 소유한 공개 저장소만 표시한다. 다른 사용자·Organization의 협업 저장소와 비공개·비활성 저장소는 제외한다.
- 보관된 저장소·포크는 읽기 분석이 가능하므로 표시하고 선택할 수 있다.
- 저장 요청의 owner/name을 그대로 신뢰하지 않고 저장소 메타데이터를 다시 조회해 공개 여부·소유자 ID·정규 이름·저장소 ID를 확인한다.
- 분석 시에도 저장된 저장소 ID·현재 소유자·공개 여부를 재검증한다. 이름이 재사용되거나 다른 계정으로 이전됐으면 분석을 시작하지 않는다.
- 이름 변경으로 GitHub가 301을 반환하면 최신 목록에서 다시 선택한다. 리다이렉트는 자동으로 따라가지 않는다.

저장소 목록 조회와 저장 검증은 각각 GitHub 요청을 사용한다. 일반 목록 조회는 사용자 ID 확인 1회 + 페이지 1회,
선택 저장은 선택한 저장소 수만큼 메타데이터를 확인한다. 저장한 목록 조회·선택 비우기는 GitHub를 호출하지 않는다.

## 저장 구조와 동시성

`database/007_github_repository_selections.sql`을 006 이후 한 번 적용한다.
`scripts/start-github-oauth.ps1`도 006·007의 존재와 컬럼 구성을 확인하고 없을 때만 생성한다.

| 컬럼 | 용도 |
|---|---|
| id | BIGINT AUTO_INCREMENT PK |
| identity_id | github_identities.id FK |
| github_repository_id | GitHub 고유 저장소 ID |
| owner, name | 마지막으로 확인·저장한 정규 이름 |
| selected_at | 최초 선택 시각, UTC 마이크로초 |

UNIQUE(identity_id, github_repository_id)로 중복을 막는다. 연결 FK는 ON DELETE CASCADE다.
애플리케이션에서도 연결 삭제 전에 선택을 명시적으로 지워 ORM 테스트와 실제 DB의 동작을 일치시킨다.
동일 저장소를 다시 저장하면 selected_at을 유지하고 이름만 갱신한다. 제거 후 다시 선택한 저장소에는 새 시각을 부여한다.

외부 GitHub 검증 동안 DB 잠금을 유지하지 않는다. 검증 후 짧은 트랜잭션에서 회원 행을 잠그고 연결 ID를 다시 확인한 뒤 변경한다.
두 요청이 동시에 저장해도 최종 목록은 한 요청의 최대 2개이며 섞여서 4개가 되지 않는다.
중간에 연결 해제·재연결이 발생하면 예전 요청은 거절한다. 검증 실패·GitHub 장애 시 기존 선택을 유지한다.

## API

모든 요청은 Bearer 인증이 필요하고 회원 ID는 JWT에서 추출한다.

| Method | 경로 | 동작 |
|---|---|---|
| GET | /api/v1/members/me/github/repositories?page=1 | 연결 계정의 공개 저장소 목록 |
| GET | /api/v1/members/me/github/repository-selections | 저장한 목록. 미연결이면 connected=false·빈 배열 |
| PUT | /api/v1/members/me/github/repository-selections | 선택 교체 또는 빈 배열로 비우기 |
| POST | /api/v1/experiments/github-a/analyze-saved | 서버에 저장된 선택으로 MyCode 분석 |

선택 저장 요청:

```json
{"repositories":[{"owner":"student","name":"project"}]}
```

저장한 목록으로 분석:

```json
{"conceptCode":"DB-01-01-02","refresh":false}
```

분석 요청의 회원 ID·저장소 경로는 클라이언트 입력으로 받지 않는다.
정상 응답은 data, 오류는 code/message이며 분석 응답은 기존 MyCodeResult와 같다.

| 코드 | 의미 |
|---|---|
| INVALID_REPOSITORY_PAGE | 400, 페이지 범위 오류 |
| INVALID_REPOSITORY_SELECTION | 400, 중복 또는 선택 개수 초과 |
| REPOSITORIES_NOT_SELECTED | 400, 저장한 선택 없이 분석 요청 |
| GITHUB_NOT_CONNECTED | 409, GitHub 연결 필요 |
| GITHUB_CONNECTION_CHANGED | 409, 검증 중 연결 변경 |
| GITHUB_SELECTION_UNAVAILABLE | 409, 비공개·소유자 변경·저장소 ID 불일치 |
| GITHUB_ACCOUNT_UNAVAILABLE | 502, 고유 ID로 GitHub 계정 조회 불가 |

INVALID_REQUEST·INVALID_REPOSITORY·CONCEPT_NOT_FOUND와 기존 GitHub 연결·한도·이동 오류도 적용한다.
저장 목록의 사전 검증이 실패하면 전체 분석을 시작하지 않고 오류를 반환한다.
검증 후 코드 수집 중 발생한 저장소별 오류는 기존 MyCode의 partial·errorCode 방식으로 표시한다.

## 검증

가짜 GitHub 응답으로 고유 ID·사용자명 변경·공개·소유자·페이지 상한·Link 헤더를 검증한다.
H2 API 테스트는 회원별 분리, 반복 저장 시 시각 보존, 실패 시 기존 목록 유지, 저장된 ID 재검증,
빈 목록·연결 해제 삭제, 동시 저장과 검증 중 연결 변경을 확인한다.
2026-12-07 실제 OAuth 계정으로 브라우저 목록 조회·2개 선택 저장·재조회·저장된 목록 분석을 확인했다. 첫 페이지 7개 저장소, 분석은 각 12개 파일 제한/일치 0건/외부 오류 없음이었다. [실제 검증 결과](github-live-verification.md)를 참고한다.
테스트용 연결 레코드를 실제 사용자 DB에 임의로 삽입하지 않는다.

2026-12-05: 기존 66개 + 목록·선택 관련 13개를 합쳐 79개 테스트 통과.
새 검증은 목록용 HTTP 1개·디렉터리 단위 4개·API 통합 8개다. 프론트엔드 빌드·ESLint도 통과했다.
로컬 MySQL에 007을 생성하고 컬럼 구성을 확인했다. 검증용 계정 1개로 미연결 빈 목록 조회·비우기 200과
목록 조회의 연결 필요 오류 409를 확인했다. 기존 직접 입력 분석도 실제 공개 저장소에서 10개 파일·엔터티 근거 2개를 반환했다.
위 2026-12-05 검증 계정은 종료 시 로그아웃했고 학습 완료 기록은 만들지 않았다. 당시 미완료였던 실제 OAuth 연결 계정의 목록 선택·저장은 2026-12-07 확인했다.

## 참고

- [GitHub 고유 ID로 사용자 조회](https://docs.github.com/en/rest/users/users#get-a-user-using-their-id)
- [사용자의 공개 저장소 목록](https://docs.github.com/en/rest/repos/repos#list-repositories-for-a-user)
