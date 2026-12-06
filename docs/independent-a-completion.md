# 개발자 A 독립 구현 마무리

2026-12-06 기준이다. B의 풀이·복습 데이터 연결, 전체 활동 집계, A/B MyCode 채택, 공통 UI 합의와 전체 서비스 통합은 이번 범위에서 보류한다. 기존 main/feature 규칙과 브랜치 생성을 미룬 요청을 유지하며 Git 커밋·push·PR·배포 공개는 수행하지 않는다.

## 설정 범위 확정

기획에서 A가 설정 세부 항목을 결정하도록 위임했다. 현재 계정 정보·닉네임·비밀번호·이메일 인증·GitHub 연결에 학습 기본값과 앱 설치 안내를 추가한다. 알림·다크 테마는 요구사항으로 확정되지 않았으므로 이번 A 범위에 추가하지 않는다.

| 설정 | 허용 값 | 기본값 |
|---|---|---|
| 개념맵 기본 필터 | all / remaining / completed | all |
| 통계 기본 활동 기간 | 30 / 90 / 365 | 90 |

`member_settings`는 010 적용 후 자동 증가 id PK, member_id UNIQUE/FK, concept_filter VARCHAR(12), statistics_days INT를 저장한다. SQL 009는 테이블만 추가하고 기존 회원·콘텐츠·학습 기록을 변경하지 않는다. 회원별 행이 없으면 기본값을 반환하며 GET에서 행을 만들지 않는다. PUT은 회원 행 잠금으로 직렬화하고 JWT 본인의 설정만 저장한다. 다른 기기에서도 같은 기본값을 조회한다.

`GET /api/v1/members/me/settings`, `PUT /api/v1/members/me/settings`는 Bearer 인증을 요구한다. 요청과 응답의 data는 `conceptFilter`, `statisticsDays`다. 누락·허용하지 않은 값은 400, 인증 실패는 401이다. 현재 화면의 임시 선택은 저장하지 않으며 설정 화면에서 저장한 기본값은 해당 학습 화면에 다시 진입할 때 적용된다. JWT 갱신 중에도 사용자의 화면 선택·설정 편집을 보존한다. 설정 조회 실패가 기존 개념 학습을 막지 않도록 기존 기본값을 사용한다.

## PWA

배포용 빌드에 Manifest·192/512 PNG 아이콘·Service Worker를 포함한다. 설치 버튼은 지원 브라우저가 설치 이벤트를 제공할 때 설정 화면에 표시한다. 미지원 환경에서는 브라우저 메뉴의 설치·홈 화면 추가 안내를 제공한다. 개발 Vite 서버에서는 Service Worker를 등록하지 않는다.

캐시 대상은 빌드 해시가 붙은 JS/CSS와 공개 아이콘·Manifest·고정 offline.html뿐이다. 페이지 HTML·인증 API·회원 정보·통계·메일 링크·코드 분석 결과는 저장하지 않는다. POST, Authorization이 있는 요청, 쿼리 문자열·다른 origin·/api·/auth 요청은 Service Worker가 처리하지 않는다. 일반 화면을 오프라인에서 열면 고정된 연결 안내를 표시하며, 오프라인 학습 저장이나 동기화는 제공하지 않는다.

새 빌드의 Worker는 기존 입력을 보호하기 위해 자동 활성화하지 않는다. 설정의 업데이트 버튼을 누르면 활성화 후 해당 창을 다시 연다. 앱 코드는 로그인 정보를 메모리로만 다루므로 캐시된 정적 JS만으로 다른 회원의 데이터를 볼 수 없다.

참고: [MDN 설치 조건](https://developer.mozilla.org/en-US/docs/Web/Progressive_web_apps/Guides/Making_PWAs_installable), [Service Worker 생명주기](https://developer.mozilla.org/en-US/docs/Web/API/Service_Worker_API/Using_Service_Workers).

## 검증 명령

```powershell
# backend: 로컬 MySQL/비밀번호 없이 H2 테스트와 실행 jar 생성
.\gradlew.bat test bootJar

# frontend: 먼저 의존성 설치, 그 다음 빌드와 검사
npm.cmd ci
npm.cmd run lint
npm.cmd run build
npm.cmd run test:pwa
npm.cmd run test:e2e
```

브라우저 검사는 설치된 Microsoft Edge를 사용하고 4173 포트에 배포용 preview 서버를 띄운다. 가짜 API 응답을 사용하는 UI 검사이며 실제 OAuth 승인이나 SMTP 계정 수신 검증을 대신하지 않는다. 실제 로컬 확인은 다음 명령을 사용한다.

```powershell
powershell -ExecutionPolicy Bypass -File scripts/start-account-mail.ps1 -VerifyContent -VerifyLocal
```

MySQL 비밀번호를 한 번 숨김 입력한다. SQL 예시는 매번 새로운 `code_itda_verify_<GUID>` DB에서만 실행하고 그 실행이 만든 DB만 정리한다. 009 적용 전후 기존 회원·개념·완료 기록 수를 확인한다. 서버 시작 후 예약 도메인 example.invalid의 새 계정으로 이메일 인증·재설정·세션 폐기·새 비밀번호 로그인·재사용 거절을 검사한다. 실제 이메일은 보내지 않는다. 결과는 `logs/content-check.result.txt`, `logs/account-mail-smoke.result.txt`에 상태만 남기고 토큰·비밀번호는 기록하지 않는다.

이번 실행에서 SQL 38개·메일 전체 흐름이 모두 통과했다. 추가로 `node scripts/verify-independent-a.mjs`로 실제 MySQL의 기본 설정 조회·설정 저장/재조회·기본값 복원·30개 개념 조회·로그아웃 후 토큰 차단을 확인했다. 기존 회원의 학습 기록은 사용하지 않았으며 결과는 `logs/independent-a-smoke.result.txt`에 남긴다.

## 외부 설정이 필요한 최종 확인

- 실제 SMTP 수신: 본인 SMTP 호스트·발신 계정·비밀번호가 필요하다. 코드와 loopback SMTP 전송 검사는 제공하지만 실제 계정이 없으면 수신 성공을 확인할 수 없다.
- 실제 GitHub OAuth: 2026-12-07 실제 승인·명시적 연결·연결 로그인·공개 저장소 조회/선택·범위 제한 분석·해제를 통과했다. 최초 소셜 회원가입은 별도 실제 검증 대상이다. Secret은 로컬 숨김 입력을 사용한다.
- 공개 배포: 서버·도메인·TLS 인증서와 배포 대상에 대한 승인이 필요하다. [배포 준비](deployment.md)의 패키지·설정은 제공한다.
- 콘텐츠의 사람 검토: AI 기술 재검토와 격리 DB 실행 결과를 제공한다. 기획의 사람 최종 검토를 AI가 완료했다고 기록하지 않는다.
