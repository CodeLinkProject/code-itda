# 개발자 A API 명세

현재 서버의 46개 동작을 [OpenAPI 3.0.3 JSON](openapi.json)으로 제공한다.
Swagger Editor나 Postman에 파일을 가져와 요청·응답 구조를 확인할 수 있다.
로컬 서버를 새 빌드로 실행하면 [Swagger UI](http://127.0.0.1:8080/swagger-ui/index.html)와 [OpenAPI JSON](http://127.0.0.1:8080/v3/api-docs)을 사용할 수 있다. 검토한 이 JSON을 빌드에 포함해 동일한 계약을 제공하며, 46개 동작이 실제 컨트롤러와 일치하는지 자동 검사한다. OpenAPI 3.0 모드로 nullable 필드의 의미를 보존한다.

Swagger는 별도 외부 CDN 없이 로컬 자산으로 열고 외부 명세 검증기에 전송하지 않는다. Authorize에 입력한 토큰을 브라우저 저장소에 유지하지 않는다. `/auth/` POST에는 명세의 `X-CodeItda-Request: web`을 입력해야 한다. OAuth 승인과 쿠키 인증은 실제 프런트 흐름에서 검증한다.

운영 프로필에서는 기본적으로 문서·UI를 끈다. `API_DOCS_ENABLED=false`로 로컬에서도 끌 수 있다. Swagger를 열어도 회원·학습 API의 인증 규칙은 유지한다. Notion 업로드는 별도다.

## 공통 규격

- 기본 경로: `/api/v1`. 로컬 백엔드 `http://127.0.0.1:8080`, Vite 프록시 `http://127.0.0.1:5173`.
- JSON 필드명 camelCase, 날짜 ISO 8601, 서버 기록 UTC.
- 성공은 `{"data":...}`, 오류는 `{"code":"...","message":"..."}`. 204는 본문 없음.
- 없는 인증 API 경로는 RESOURCE_NOT_FOUND(404), 미지원 메서드는 METHOD_NOT_ALLOWED(405)+Allow, 예상하지 못한 서버 오류는 INTERNAL_ERROR(500)로 반환한다. 서버 내부 예외·SQL·외부 공급자 응답 원문은 노출하지 않는다.
- Health만 `{"status":"UP"}`를 반환하며 DB 쿼리를 수행하지 않는다.
- JWT 보호 API는 `Authorization: Bearer {accessToken}`을 사용한다.
- `/auth/` 하위 모든 POST는 `X-CodeItda-Request: web` 헤더가 필요하다.
- Refresh 쿠키는 HttpOnly, SameSite=Strict, Path=/api/v1/auth이며 HTTP 로컬에서는 Secure=false다. HTTPS 운영은 AUTH_COOKIE_SECURE=true.
- 브라우저 Access 토큰은 메모리에 보관한다. Swagger의 브라우저 쿠키 사용은 실행 출처·브라우저 정책에 영향을 받으므로 실제 프론트 흐름에서도 확인한다.

## 구현 API

| Method | 경로 | 요청 | 정상 응답 |
|---|---|---|---|
| GET | /health | 없음 | 200 status:UP |
| POST | /auth/signup | email, password, nickname | 201 회원정보 |
| POST | /auth/login | email, password | 200 accessToken/tokenType/expiresIn + Refresh 쿠키 |
| POST | /auth/refresh | Refresh 쿠키 | 200 새 토큰 + 회전된 쿠키 |
| POST | /auth/logout | Refresh 쿠키(선택) | 204, 쿠키 삭제 |
| GET | /members/me | Bearer | 200 본인 회원정보 |
| PATCH | /members/me | Bearer, nickname | 200 수정된 본인 정보 |
| PUT | /members/me/password | Bearer, currentPassword/newPassword | 204, 모든 본인 세션 폐기·쿠키 삭제 |
| GET | /subjects | Bearer | 200 과목 목록 |
| GET | /subjects/{subjectId}/concept-map | Bearer | 200 영역·단원·개념과 본인 완료 상태 |
| GET | /concepts/{conceptId} | Bearer | 200 콘텐츠·완료 여부·최초 시각 |
| PUT | /concepts/{conceptId}/completion | Bearer, 본문 없음 | 200 최초 완료 결과 |
| GET | /statistics/subjects/{subjectId} | Bearer, from/to(선택) | 200 개념 통계 |
| POST | /experiments/github-a/analyze | Bearer, conceptCode/repositories/refresh(선택) | 200 저장소별 코드 근거·부분 결과·오류 |
| GET | /auth/github/status | 없음 | 200 OAuth 준비 상태 |
| POST | /auth/github/start | web 헤더 | 200 승인 URL·확인 쿠키 |
| GET | /auth/github/callback | GitHub code/state·확인 쿠키 | 302 결과 또는 가입 화면 |
| GET | /auth/github/registration | 일회용 가입 쿠키 | 200 확인 이메일·GitHub 사용자명 |
| POST | /auth/github/registration | web 헤더·가입 쿠키, password/nickname | 201 서비스 토큰·쿠키 |
| GET | /members/me/github | Bearer | 200 연결 상태 |
| POST | /members/me/github/authorization | Bearer | 200 회원·세션에 바인딩한 승인 URL |
| DELETE | /members/me/github | Bearer, currentPassword | 204 연결 해제·전체 본인 세션 폐기 |
| GET | /members/me/github/repositories | Bearer, page(선택) | 200 연결 계정 소유 공개 저장소 목록 |
| GET | /members/me/github/repository-selections | Bearer | 200 본인의 저장된 선택 |
| PUT | /members/me/github/repository-selections | Bearer, repositories(0~2개) | 200 검증·저장한 선택 |
| POST | /experiments/github-a/analyze-saved | Bearer, conceptCode/refresh(선택) | 200 저장된 선택으로 MyCode 분석 |
| GET | /auth/mail/status | 없음 | 200 enabled/mode |
| GET | /members/me/email-verification | Bearer | 200 verified/verifiedAt/deliveryEnabled/deliveryMode |
| POST | /members/me/email-verification/request | Bearer, 본문 없음 | 204 인증 링크 발송 요청 |
| POST | /auth/email-verification/confirm | web 헤더, token | 204 이메일 인증 |
| POST | /auth/password-reset/request | web 헤더, email | 202 존재 여부 공통 안내 |
| POST | /auth/password-reset/confirm | web 헤더, token/newPassword | 204 비밀번호 재설정·본인 세션 폐기 |
| GET | /members/me/settings | Bearer | 200 conceptFilter/statisticsDays |
| PUT | /members/me/settings | Bearer, conceptFilter/statisticsDays | 200 저장된 기본값 |

## 요청과 응답 예시

### 회원가입

```http
POST /api/v1/auth/signup
Content-Type: application/json
X-CodeItda-Request: web

{"email":"student@example.com","password":"ExamplePassword123!","nickname":"학습자"}
```

```json
{"data":{"memberId":1,"email":"student@example.com","nickname":"학습자","createdAt":"2026-12-05T00:00:00Z"}}
```

이 비밀번호는 문서 예시다. 비밀번호는 ASCII 출력 문자 10~64자이며 공백만 입력할 수 없다.
닉네임은 1~30자이고 앞뒤 공백을 제거한다. 이메일은 요청 형식 검증 후 소문자로 정규화한다.

### 개념 완료

```http
PUT /api/v1/concepts/1/completion
Authorization: Bearer {accessToken}
```

```json
{"data":{"conceptId":1,"completed":true,"completedAt":"2026-12-05T00:00:00Z"}}
```

반복 요청은 같은 최초 시각을 반환한다. 상세 조회에서 미완료 상태면 completedAt은 null이다.
회원 ID는 JWT에서 추출하며 요청 body에 보내지 않는다.

### 개념 통계

```http
GET /api/v1/statistics/subjects/1?from=2026-12-01&to=2026-12-05
Authorization: Bearer {accessToken}
```

`progress`는 기간과 무관한 누적 전체·완료·미완료 수와 비율이다.
`areas[].units[]`는 영역·단원별 진행률이다. `days`는 선택 기간의 한국 날짜별 최초 완료 수다.
`periodCompletedConcepts`, `activeDays`, `inactiveDays`를 함께 반환한다.
기본 기간은 한국의 오늘까지 365일이고 화면은 최근 90일로 요청한다. 최대 366일, 양끝 포함, 미래 종료일 불가다.

## 주요 오류

| 상태 | 코드 | 의미 |
|---|---|---|
| 400 | INVALID_REQUEST | 입력 누락·형식·길이·경로 타입 오류 |
| 400 | INCORRECT_CURRENT_PASSWORD | 현재 비밀번호 불일치 |
| 400 | PASSWORD_UNCHANGED | 기존 비밀번호와 동일 |
| 400 | INVALID_STATISTICS_RANGE | 통계 기간 역순·초과·미래 종료일 |
| 401 | INVALID_CREDENTIALS | 이메일·비밀번호 불일치 |
| 401 | INVALID_REFRESH_TOKEN | Refresh 세션 무효 |
| 401 | UNAUTHORIZED | Access 토큰 미제공·만료·위조·폐기 |
| 401 | INVALID_MEMBER | 인증 회원이 존재하지 않음 |
| 403 | INVALID_BROWSER_REQUEST | 인증 POST의 web 헤더 누락 |
| 403 | ACCESS_DENIED | 접근 불가 |
| 404 | SUBJECT_NOT_FOUND / CONCEPT_NOT_FOUND | 없는 과목·개념 |
| 409 | EMAIL_ALREADY_EXISTS | 가입 이메일 중복 |
| 429 | LOGIN_RATE_LIMITED | 로그인 실패 제한, Retry-After 초 제공 |

비밀번호 변경과 토큰 정책은 [회원·설정](../member-settings.md), 실패 제한은 [인증 보완](../auth-hardening.md)을 따른다.
B의 퀴즈·복습 API는 명세에 추가하지 않았다. GitHub OAuth는 [설정·정책 명세](../github-oauth.md)를 따른다.
MyCode V1 일곱 동작은 `/api/v1/mycode/` 아래에 있다. 분석 요청에는 공개 저장소 주소 또는 회원이 저장한 `savedRepositoryId`를 사용한다. 검색은 회원의 분석 ID와 공통 `DB-…` 개념 코드를 사용한다.
연결 계정의 목록·선택 저장 정책과 오류는 [저장소 선택 명세](../github-repositories.md)를 따른다.
이메일 인증·분실 비밀번호 재설정의 API 6개, 로컬 메일함·SMTP 설정과 오류 정책은 [이메일 명세](../account-mail.md)를 따른다. 학습 설정 API는 [A 독립 구현 명세](../independent-a-completion.md)를 따른다. OpenAPI는 총 46개 동작을 포함한다.
