# 이메일 인증·비밀번호 재설정

개발자 A의 auth/member/settings 범위다. `database/008_account_mail.sql`은 기존 회원·학습 데이터를 수정하지 않고 두 테이블만 추가한다. 기존 회원 가입·일반 로그인·GitHub 로그인은 이메일 인증 여부와 관계없이 유지한다. 인증 필수화는 팀의 별도 정책 결정이 필요하다. GitHub 가입·연결만으로 서비스 이메일 인증을 자동 완료하지 않는다.

## 실행과 화면

```powershell
.\scripts\start-account-mail.ps1
```

기존 서버를 종료한 후 실행하고 로컬 MySQL 비밀번호를 숨김 입력한다. 006·007·008 스키마를 준비하고 로컬 메일 모드로 서버를 시작한다. 실행 창의 `LOCAL DEVELOPMENT MAIL INBOX` 주소를 브라우저로 연다. 기본 포트는 8025이며 127.0.0.1에만 바인딩한다. 접근 키가 필요하고 메인 API에는 메일함 링크나 키를 반환하지 않는다. 메일함은 메모리에 최대 100건·1시간만 보관하고 서버 재시작 시 사라진다. 이 모드에서 외부 이메일은 발송되지 않는다.

1. 로그인 → 설정 → 이메일 인증 링크 요청 → 로컬 메일함 → 링크 열기 → 인증 완료 버튼 → 설정의 상태 새로고침.
2. 로그인 화면의 비밀번호 찾기 → 가입 이메일 입력 → 로컬 메일함 → 재설정 링크 → 새 비밀번호와 확인 입력 → 새 비밀번호로 로그인.

메일 링크를 열 때 토큰을 URL fragment에서 메모리로 읽고 주소창에서 제거한다. 자동 GET 확인은 하지 않으며 사용자의 확인 POST로만 소비한다. 링크를 지운 화면을 새로고침하면 메일함에서 링크를 다시 열어야 한다.

## SMTP 준비

기본 `MAIL_MODE=disabled`다. SMTP를 사용하려면 `start-account-mail.ps1 -ConfigureSmtp`에서 호스트·계정·발신 주소·숨김 비밀번호를 입력한다. 기본 587/STARTTLS이며 서버 시작만으로는 발송하지 않는다. 비밀번호나 링크 원문을 Git·문서·채팅에 저장하지 않는다.

| 환경변수 | 의미 |
|---|---|
| MAIL_MODE | disabled / local / smtp |
| MAIL_LOCAL_PREVIEW | local 모드 메일함 명시적 활성화, 기본 false |
| MAIL_LOCAL_PORT | 로컬 메일함 포트, 기본 8025 |
| MAIL_LOCAL_ACCESS_KEY | 선택적 32자 이상 개발 키. 미설정 시 매번 난수 생성 |
| SMTP_HOST / SMTP_PORT | SMTP 서버 / 기본 587 |
| SMTP_USERNAME / SMTP_PASSWORD | 서버 인증. 비밀번호는 환경변수로만 전달 |
| SMTP_FROM | 발신 주소 |
| SMTP_AUTH / SMTP_STARTTLS | 기본 true. 운영에서는 TLS 사용 |
| FRONTEND_ORIGIN | 링크의 프런트엔드 origin. 로컬 외에는 HTTPS 필수 |

연결·읽기·쓰기 타임아웃은 각각 5초다. 현재 발송은 회원 행 잠금 트랜잭션 안에서 동기 처리하므로 같은 회원 요청이 SMTP 응답을 기다릴 수 있다. 발송 실패 시 이전 링크 무효화를 롤백한다. 운영 다중 인스턴스·발송량 증가 시 작업 큐/outbox와 공유 요청 제한 저장소를 검토한다. 실제 SMTP 전송은 계정 설정 후 별도 확인이 필요하다.

## API

모든 경로는 `/api/v1` 기준이다. `/auth/` POST에는 기존 `X-CodeItda-Request: web` 헤더가 필요하다. 회원 경로는 Bearer 인증이 필요하다.

| 메서드·경로 | 요청 | 성공 |
|---|---|---|
| GET /auth/mail/status | 없음 | 200 data: enabled, mode |
| GET /members/me/email-verification | 없음 | 200 data: verified, verifiedAt, deliveryEnabled, deliveryMode |
| POST /members/me/email-verification/request | 없음 | 204 |
| POST /auth/email-verification/confirm | token | 204 |
| POST /auth/password-reset/request | email | 202 data.message |
| POST /auth/password-reset/confirm | token, newPassword | 204 + Refresh 쿠키 삭제 |

비밀번호 찾기는 등록 여부·SMTP 발송 실패에 관계없이 같은 202 본문을 반환한다. 메일 모드가 미설정이면 주소 조회 전에 공통 503을 반환한다. 응답 시간을 같게 만드는 구현은 아니며, 시간 차이에 의한 계정 추론까지 방지한다고 보장하지 않는다. 형식 오류 400, 인증 필요 401, 요청 제한 429+Retry-After, 인증 메일 발송 실패 503을 사용한다.

## 데이터·보호 정책

- `member_email_verifications`: 자동 증가 id PK, member_id UNIQUE/FK, email, verified_at. 회원의 현재 이메일과 일치할 때만 인증 완료로 취급한다.
- `account_mail_tokens`: 자동 증가 id PK, SHA-256 hash UNIQUE, member_id FK, purpose, email snapshot, credential_digest, expires_at, consumed. 원문 난수 32바이트/URL-safe 43자는 DB에 저장하지 않는다. credential_digest는 발급 당시 비밀번호 해시의 SHA-256이며 기존 비밀번호 변경 후 발급 링크를 거절하는 용도다. 최종 PK 구조는 010 적용 기준이다.
- 이메일 인증 30분, 재설정 15분. 목적 구분·한 번 사용·재발급 시 같은 목적의 이전 링크 무효화. 만료된 기록은 기존 인증 정리 스케줄에서 회당 최대 500건 삭제한다.
- 재설정은 회원 행 잠금 안에서 비밀번호 갱신·링크 소비·모든 해당 회원 세션 폐기를 함께 커밋한다. 다른 회원 세션은 유지한다. 기존 비밀번호 재사용은 거절하고 링크를 소비하지 않는다.
- 요청 제한은 메일 목적+정규화한 주소별 60초 간격/15분 5회, 직접 접속 IP별 15분 20회다. 존재하지 않는 주소도 동일하게 제한한다. 최대 20,000개 키의 단일 서버 메모리 방식이며 재시작 시 초기화된다.
- SMTP 발송 성공 후 DB 커밋이 실패하면 전달된 링크가 무효일 수 있다. 링크 재요청으로 복구한다. 비밀번호 재설정이 이메일 인증 상태를 자동 변경하지 않는다.

통합 테스트는 가짜 발송기로 검증하며 로컬 메일함 HTTP 테스트는 loopback 임시 포트에서만 실행한다. 실제 SMTP나 다른 사람에게 메일을 보내지 않는다.

## 2026-12-06 로컬 실행 확인

실제 MySQL에 008·009를 적용하고 적용 전후 회원·개념·학습 완료 건수 일치를 확인했다. 예약 도메인 `example.invalid`의 별도 계정으로 로컬 메일 수신·이메일 인증 상태 저장·재설정·이전 세션/비밀번호 거절·새 비밀번호 로그인·재사용 거절·로그아웃까지 모두 성공했다. 확인 스크립트가 폐기된 Authorization 헤더를 새 로그인에 재사용하던 문제도 수정 후 전체 흐름 재실행으로 확인했다. Edge 자동 검사는 링크 fragment 제거·명시적 확인·비밀번호 확인 불일치·설정 저장·모바일 화면을 확인한다. SMTP 프로토콜은 loopback 서버와 실제 JavaMailSender로 확인했고 외부 SMTP 계정 수신은 아직 확인하지 않았다.
