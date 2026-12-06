# 회원·인증 구현안

개발자 A의 로컬 구현이다. 공통 회원 PK와 인증 계약은 개발자 B와 검토한다.
B의 learning, quiz, review 스키마는 변경하지 않았다.

## 실행
Java 21, 로컬 MySQL과 DB_PASSWORD 환경변수를 준비한다.
JWT_SECRET은 32바이트 이상 암호학적 난수의 Base64 값이다. 코드나 Git에 저장하지 않는다.
PowerShell 생성 예:
    $bytes = New-Object byte[] 32
    $rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
    $rng.GetBytes($bytes)
    $rng.Dispose()
    $env:JWT_SECRET = [Convert]::ToBase64String($bytes)
    Remove-Variable bytes
기본 인증 이력은 database/001_member_auth.sql, 002_auth_sessions.sql이며 현재 코드는 전체 스키마와 010_primary_key_alignment.sql까지 필요하다. 신규/기존 DB 적용 순서는 docs/developer-a-erd.md를 따른다. 기존 DB는 서버 중지·백업 후 010을 적용한다.
기존 회원 테이블이 있으면 001을 재실행하지 않는다. ddl-auto=none을 유지한다.
backend에서 gradlew.bat bootRun, frontend에서 npm ci 후 npm run dev로 시작한다.
브라우저는 http://127.0.0.1:5173 에 접속한다.
localhost와 127.0.0.1은 별도 쿠키 영역이므로 한 주소로 통일한다.

## API
일반 성공 응답은 data에 담는다. logout은 204이며 본문이 없다.
모든 인증 POST에는 X-CodeItda-Request: web 헤더가 필요하다.

| Method | 경로 | 내용 |
|---|---|---|
| POST | /api/v1/auth/signup | email, password, nickname → 회원 정보, 201 |
| POST | /api/v1/auth/login | email, password → accessToken, tokenType, expiresIn, Refresh 쿠키 |
| POST | /api/v1/auth/refresh | Refresh 쿠키 → 새 Access Token과 회전된 Refresh 쿠키 |
| POST | /api/v1/auth/logout | Refresh 쿠키로 해당 세션 폐기, 쿠키 삭제, 204 |
| GET | /api/v1/members/me | Bearer Access Token → 회원 정보 |

이메일은 앞뒤 공백 제거 및 소문자로 정규화한다. UNIQUE로 중복 가입을 방지한다.
비밀번호는 10~64자 ASCII 출력 문자이며 BCrypt로 저장한다.
닉네임은 공백 제외 1~30자, 중복 허용이다.
members.id는 BIGINT AUTO_INCREMENT다. 도메인 간 조회는 MemberService.get을 이용한다.

## 인증 정책
Access Token은 HS256 JWT, issuer code-itda, subject 회원 ID, sid 세션 ID, 15분 유효다.
React 메모리에만 저장한다. localStorage/sessionStorage에 토큰을 저장하지 않는다.
Refresh Token은 SecureRandom 32바이트 난수이며 서버 DB에는 SHA-256 해시만 저장한다.
HttpOnly, SameSite=Strict, Path=/api/v1/auth 쿠키로 전달한다.
개발 HTTP에서는 Secure=false다. 운영 HTTPS에서는 AUTH_COOKIE_SECURE=true가 필수다.
로그인 후 세션의 절대 만료는 7일이다. 갱신해도 이 기한은 연장하지 않는다.
갱신 때마다 토큰을 회전하고 이전 해시를 남겨 재사용을 감지한다.
이미 소비한 토큰이 들어오면 세션 전체를 폐기한다. 재로그인이 필요하다.
세션 행 잠금으로 중복 갱신을 직렬화한다. 브라우저는 동일 요청을 합치고 Web Locks 지원 시 탭 간에도 직렬화한다.
Web Locks 미지원 환경의 탭 간 동시 갱신은 재사용 차단 정책에 따라 재로그인을 요구할 수 있다.
로그아웃은 현재 브라우저 세션만 폐기한다. 다른 장치의 세션은 유지한다.
서버는 JWT 검증 시 세션의 만료·폐기를 DB에서 확인하므로 로그아웃 후 Access Token도 차단된다.
완전히 stateless한 JWT보다 요청당 DB 조회가 하나 추가된다.
이전 브라우저 세션을 가진 상태에서 새로 로그인하면 그 세션을 폐기하고 새 세션을 만든다.
재시작으로 JWT 키가 바뀌어도 유효한 Refresh 세션이 있으면 새 Access Token으로 복원할 수 있다.

## 브라우저 및 CSRF
새로고침 시 Refresh 쿠키로 로그인 복원, Access Token 만료 1분 전에 자동 갱신한다.
쿠키 기반 인증 POST는 사용자 정의 헤더를 검사하며 외부 출처 CORS 허용을 설정하지 않는다.
SameSite만으로 보호하지 않는다. 배포 시 광범위한 CORS 허용을 추가하지 않는다.
GitHub OAuth를 도입할 때 SameSite 및 OAuth state 검증을 별도로 설계한다.
화면: /login, /signup, 로그인 후 / 내 계정. 공통 디자인은 합의 전 초안이다.

## DB 설계
members 1:N auth_sessions 1:N refresh_tokens.
auth_sessions: BIGINT AUTO_INCREMENT id PK, UUID session_key UNIQUE, member_id FK, current_hash, expires_at, revoked_at.
refresh_tokens: BIGINT AUTO_INCREMENT id PK, token_hash UNIQUE, BIGINT session_id FK.
최종 구조는 database/010_primary_key_alignment.sql 적용 기준이다. 기존 002 적용 DB는 서버 중지·백업 후 010으로 변경한다. JWT sid와 기존 Refresh 해시의 의미는 유지한다.
세션 만료까지 이전 해시를 보관해야 재사용을 감지할 수 있다.
만료 세션 및 연결된 토큰은 주기적으로 정리한다. 아직 원래 만료 전인 폐기 세션·이전 해시는 보존한다.

## 테스트
AuthIntegrationTests 9개:
기존 회원가입·중복·로그인·내 정보·입력 검증, 회전 및 재사용,
로그아웃 후 Access/Refresh 차단, 세션 만료와 해시 저장,
출처 헤더 누락 차단, 동시 갱신, JWT 만료·서명 위조.
로그인 제한의 429·Retry-After와 접속 주소 분리를 추가 검증한다.
별도 LoginAttemptLimiterTests 5개와 SessionCleanupIntegrationTests 2개가 있다.
H2는 MySQL과 별도다. 실제 MySQL 스키마 적용 및 API 흐름도 로컬에서 확인한다.
프론트엔드 TypeScript 검사와 프로덕션 빌드를 수행한다.
자동 브라우저 테스트는 아직 수행하지 않았다.

## 후속 작업
로그인 실패 제한과 만료 세션 정리를 구현했다. 세부 정책은 docs/auth-hardening.md를 참고한다.
현재 비밀번호 확인을 통한 변경은 설정 화면에서 제공한다.
GitHub OAuth·계정 연결을 구현했다. 006 스키마·Client 설정과 실제 승인 왕복 확인은 docs/github-oauth.md를 참고한다.
이메일 소유권 확인과 비밀번호 분실 재설정은 후속 작업이다.
공동 과목·개념·학습 기록 계약과 공통 UI는 B와 합의 후 채택한다.
