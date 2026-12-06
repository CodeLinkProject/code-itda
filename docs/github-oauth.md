# GitHub 로그인과 계정 연결

자체 회원가입·로그인에 GitHub 인증을 추가한다. 기존 members 컬럼과 MemberView 응답은 변경하지 않는다.
GitHub의 변경 가능한 사용자명 대신 고유 사용자 ID로 연결한다. A의 로컬 구현이며 최종 GitHub 공통 인터페이스는 B와 검토한다.

## 계정 정책

- 기존 회원은 서비스 로그인 후 설정에서 GitHub 계정을 직접 연결한다.
- 서비스 회원 하나와 GitHub 사용자 ID 하나는 각각 한 번만 연결한다. 다른 회원의 연결을 옮기거나 덮어쓰지 않는다.
- GitHub 이메일이 기존 회원 이메일과 같아도 자동으로 합치지 않는다. 기존 이메일·비밀번호 로그인 후 설정에서 연결한다.
- 처음 방문한 GitHub 사용자는 확인된 이메일로 닉네임·서비스 비밀번호를 설정한다. 이후 자체 로그인과 GitHub 로그인 모두 가능하다.
- GitHub 비밀번호를 서비스에 입력하지 않는다. 가입할 때 설정하는 비밀번호는 서비스 자체 인증용이다.
- 신규 가입은 GitHub가 verified=true로 제공한 이메일만 사용한다. primary 이메일을 우선하고, 없으면 다른 확인된 이메일을 선택한다.
- GitHub에서 확인된 이메일이 없으면 신규 가입을 진행하지 않는다. 기존 서비스 계정에 연결하는 방식은 이메일 공개 여부와 무관하다.
- 사용자명이 바뀌어도 같은 GitHub ID이면 같은 회원으로 로그인하며 최신 사용자명을 저장한다.
- 연결 해제는 현재 서비스 비밀번호를 확인하고 연결을 삭제한 뒤 모든 본인 세션을 폐기한다. 이후 자체 로그인으로 다시 들어온다.
- 여기서 연결을 해제해도 GitHub 웹사이트의 OAuth App 승인 자체를 삭제하는 것은 아니다. GitHub 권한 목록 관리는 GitHub 설정에서 별도로 한다.

## 인증 흐름

```mermaid
sequenceDiagram
    participant B as 브라우저
    participant S as 코드잇다 서버
    participant G as GitHub
    B->>S: 로그인 또는 연결 시작 POST
    S-->>B: 승인 URL + HttpOnly 브라우저 확인 쿠키
    B->>G: state, PKCE challenge로 승인 요청
    G-->>B: callback으로 code와 state 전달
    B->>S: callback + Lax 확인 쿠키
    S->>S: state·브라우저·5분 만료·일회성 검증
    S->>G: code + 원래 PKCE verifier로 토큰 교환
    S->>G: 인증 사용자 고유 ID 확인
    alt 설정에서 연결
        S->>S: 시작한 회원의 세션이 유효한지 확인하고 연결
        S-->>B: 설정 결과 페이지로 이동
    else 이미 연결된 사용자
        S->>S: 기존 브라우저 세션 교체, 새 서비스 세션 생성
        S-->>B: Refresh 쿠키 설정 후 결과 페이지로 이동
    else 새 사용자
        S->>G: 확인된 이메일 조회
        S-->>B: 5분 가입 쿠키 + 추가 가입 화면
        B->>S: 닉네임·서비스 비밀번호 제출
        S->>S: 회원·GitHub 연결·세션을 함께 생성
    end
    B->>S: Refresh 또는 반환한 Access 토큰으로 본인 확인
```

OAuth 요청과 추가 가입 티켓은 서버 메모리에 각각 최대 1,000개·5분만 보관한다.
잘못된 브라우저의 callback은 정당한 요청을 소비하지 않으며, 올바른 요청은 한 번만 소비한다.
같은 브라우저에서 여러 OAuth 창을 시작하면 마지막 확인 쿠키가 적용되므로 한 흐름씩 완료한다.
서버가 재시작되면 진행 중이던 인증은 다시 시작해야 한다.

GitHub 인증용 쿠키만 SameSite=Lax로 설정해 GitHub에서 돌아오는 최상위 GET에 전달되게 한다.
기존 서비스 Refresh와 추가 가입 쿠키는 SameSite=Strict를 유지한다. 모두 HttpOnly이며 운영 HTTPS는 Secure=true가 필요하다.
state는 브라우저 확인 쿠키와 별도로 검증하며 PKCE는 S256을 사용한다.

최종 이동 주소는 서버에 설정된 frontend-origin으로 고정한다.
서비스 JWT, Refresh 토큰, GitHub 토큰, 이메일을 결과 URL에 넣지 않는다. callback code·state는 GitHub 프로토콜의 입력으로만 사용한다.
GitHub 토큰은 사용자·이메일 확인에 일시 사용하고 DB·파일·브라우저·가입 티켓에 저장하지 않는다.
따라서 이번 단계는 장기 GitHub API 토큰 보관·갱신을 제공하지 않는다.

## 로컬 OAuth App 생성

GitHub의 Settings → Developer settings → OAuth Apps → New OAuth App에서 생성한다.
개인 계정 또는 권한이 있는 Organization 소유로 만들 수 있다. 팀 소유권은 팀원과 정한다.

| 항목 | 로컬 값 |
|---|---|
| Application name | 예: CodeItda Local A |
| Homepage URL | http://127.0.0.1:5173 |
| Authorization callback URL | http://127.0.0.1:5173/api/v1/auth/github/callback |

Client ID와 Generate a new client secret으로 만든 Secret을 로컬 실행 환경에 설정한다.
Secret은 채팅·Git·문서·환경 파일에 넣지 않는다. OAuth 승인은 GitHub 화면에서 사용자가 직접 진행한다.
localhost와 127.0.0.1은 쿠키 호스트가 다르므로 브라우저·OAuth App·환경변수를 같은 호스트로 맞춘다.

## 실행

인증 연결 테이블은 `database/006_github_identities.sql`, 연결별 저장소 선택은 `database/007_github_repository_selections.sql`이다. members의 기존 컬럼·데이터는 변경하지 않는다.
생성 SQL은 한 번만 적용한다. 이미 테이블이 있으면 다시 만들지 않는다.

Windows 저장소 루트에서 다음 명령을 실행하면 Client ID·Secret·MySQL 비밀번호를 직접 입력하고 006·007 적용 여부를 확인한 후 서버를 실행한다.

```powershell
powershell -ExecutionPolicy Bypass -File scripts/start-github-oauth.ps1 -ConfigureOAuth
```

Secret과 MySQL 비밀번호는 숨김 입력한다. 스크립트는 설정 값을 파일에 저장하지 않는다.
MySQL 클라이언트에 필요한 비밀번호는 해당 실행의 프로세스 환경으로만 전달하며 명령 인자에 넣지 않는다.
OAuth App 준비 전에는 `-ConfigureOAuth` 없이 실행해 테이블만 준비하고 기존 인증 기능을 사용할 수 있다.
Client ID·Secret이 모두 없으면 OAuth 시작은 503으로 거절하고 화면에는 준비 중으로 표시한다.

| 환경변수 | 기본값·용도 |
|---|---|
| GITHUB_CLIENT_ID | OAuth App Client ID |
| GITHUB_CLIENT_SECRET | 서버 전용 Client Secret |
| GITHUB_CALLBACK_URL | http://127.0.0.1:5173/api/v1/auth/github/callback |
| FRONTEND_ORIGIN | http://127.0.0.1:5173 |
| AUTH_COOKIE_SECURE | 로컬 false, 운영 HTTPS true |

OAuth는 user:email 범위를 요청한다. private repo·쓰기 권한은 요청하지 않는다.
MyCode A 실험의 공개 코드 수집은 기존 방식으로 유지하며, OAuth 사용자 토큰을 재사용하지 않는다.

## API

성공 data·오류 code/message 규격은 유지한다. callback만 JSON 대신 고정된 프론트엔드로 302 이동한다.
모든 `/auth/` POST는 기존 `X-CodeItda-Request: web` 헤더가 필요하다.

| Method | 경로 | 인증·요청 | 결과 |
|---|---|---|---|
| GET | /api/v1/auth/github/status | 없음 | enabled |
| POST | /api/v1/auth/github/start | web 헤더, 기존 Refresh 쿠키 선택 | authorizationUrl, 확인 쿠키 |
| GET | /api/v1/auth/github/callback | GitHub code/state + 확인 쿠키 | 로그인·연결·가입 또는 오류 결과로 302 |
| GET | /api/v1/auth/github/registration | 추가 가입 쿠키 | email, githubLogin, expiresAt |
| POST | /api/v1/auth/github/registration | web 헤더 + 가입 쿠키, password/nickname | 201 서비스 토큰·Refresh 쿠키 |
| GET | /api/v1/members/me/github | Bearer | enabled, connected, githubUserId/login/profileUrl/linkedAt |
| POST | /api/v1/members/me/github/authorization | Bearer | authorizationUrl, 회원·세션에 바인딩된 확인 쿠키 |
| DELETE | /api/v1/members/me/github | Bearer, currentPassword | 204, 연결 삭제·전체 본인 세션 폐기 |

연결 정보가 없으면 connected=false이며 ID·사용자명·프로필 URL·시각은 null이다.
가입 POST의 이메일·GitHub ID는 클라이언트 입력을 사용하지 않고 서버의 확인된 티켓에서 가져온다.

| 코드 | 의미 |
|---|---|
| GITHUB_OAUTH_NOT_CONFIGURED | 앱 설정 없음, 503 |
| GITHUB_OAUTH_BUSY | 대기 요청 상한, 429 |
| GITHUB_OAUTH_STATE_INVALID | 만료·잘못된 브라우저·재사용, 400 또는 callback 오류 이동 |
| GITHUB_OAUTH_FAILED | 토큰 교환·GitHub 응답 실패, callback 오류 이동 |
| GITHUB_VERIFIED_EMAIL_REQUIRED | 신규 가입용 확인 이메일 없음 |
| GITHUB_EXISTING_EMAIL_REQUIRES_LINK | 기존 회원 이메일이므로 직접 연결 필요 |
| GITHUB_ALREADY_LINKED | 회원 또는 GitHub ID가 이미 연결됨, 409 또는 callback 오류 이동 |
| GITHUB_LINK_SESSION_EXPIRED | 연결 시작 후 서비스 세션이 폐기됨 |

기존 INVALID_REQUEST·EMAIL_ALREADY_EXISTS·INCORRECT_CURRENT_PASSWORD·UNAUTHORIZED도 적용한다.
GitHub 승인 취소는 GITHUB_AUTHORIZATION_DENIED로 이동하고 계정은 변경하지 않는다.

## 검증과 남은 확인

단위 테스트는 브라우저 바인딩·PKCE·일회성·만료·용량 제한과 GitHub HTTP 교환·확인된 이메일 선택·비정상 응답을 검증한다.
H2 API 통합 테스트는 회원 간 연결 충돌, 사용자명 변경, 이메일 자동 병합 금지, 신규 가입, 티켓 재사용,
세션 폐기 후 callback 거절, 연결 해제 및 기존 브라우저 세션 교체를 검증한다.
2026-12-07 실제 GitHub 승인·callback 왕복·연결 저장·연결된 계정 로그인·연결 해제 및 세션 폐기를 확인했다. 최초 소셜 회원가입의 실제 흐름은 별도 확인 대상이다. [실제 검증 결과](github-live-verification.md)를 참고한다.

2026-12-05: 기존 49개와 OAuth 17개(요청 저장소 4개·공급자 HTTP 4개·API 통합 9개)를 합쳐 66개 테스트 통과.
프론트엔드 프로덕션 빌드·ESLint 통과. OpenAPI 22개 동작과 내부 참조 82개·문서 링크를 점검했다.
로컬 MySQL에 006 테이블을 생성하고 컬럼 구성을 확인했다. 기존 회원·학습 테이블은 변경하지 않았다.
Client 미설정 상태에서 실제 상태 조회 enabled=false, 시작 요청 503, 기존 서버·프록시 연결을 확인했다.
위 2026-12-05 기록은 당시 미설정 상태의 검사다. 실제 App 승인·callback 검증은 2026-12-07 완료했다.

## 참고

- [GitHub OAuth App 생성](https://docs.github.com/en/apps/oauth-apps/building-oauth-apps/creating-an-oauth-app)
- [승인 흐름·state·PKCE](https://docs.github.com/en/apps/oauth-apps/building-oauth-apps/authorizing-oauth-apps)
- [인증 사용자](https://docs.github.com/en/rest/users/users#get-the-authenticated-user), [확인된 이메일](https://docs.github.com/en/rest/users/emails#list-email-addresses-for-the-authenticated-user)
