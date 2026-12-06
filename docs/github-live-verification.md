# 실제 GitHub 연동 검증

가짜 공급자 응답을 사용하는 단위/통합 테스트와 구분한 실제 OAuth 검증 절차다. Client ID·Client Secret을 준비하고 사용자가 브라우저에서 GitHub 로그인·MFA·승인을 직접 진행해야 실행할 수 있다. 도구 준비나 enabled=true만으로 실제 승인 성공으로 처리하지 않는다.

## OAuth App 준비

[GitHub OAuth App 등록](https://github.com/settings/applications/new)에서 다음 값을 사용한다.

| 항목 | 값 |
|---|---|
| Application name | CodeItda Local |
| Homepage URL | http://127.0.0.1:5173 |
| Authorization callback URL | http://127.0.0.1:5173/api/v1/auth/github/callback |

Client ID와 Client Secret은 로컬 PowerShell 창에서 입력한다. Secret·GitHub 비밀번호·MFA 코드를 채팅이나 파일에 남기지 않는다. Device Flow는 이 브라우저 승인 흐름에 사용하지 않는다. [GitHub 공식 생성 안내](https://docs.github.com/en/apps/oauth-apps/building-oauth-apps/creating-an-oauth-app), [승인 흐름](https://docs.github.com/en/apps/oauth-apps/building-oauth-apps/authorizing-oauth-apps)을 따른다.

`scripts/start-live-github.ps1`은 Client ID·숨김 Secret·숨김 DB 비밀번호를 먼저 받고, 지정한 Java PID와 8080 리스너를 확인한 뒤 서버를 교체한다. PID는 실행할 때 현재 값을 확인해야 한다. GitHub 설정 값은 자식 실행 환경에만 전달하고 구성 파일에 저장하지 않는다. 기존 코드·DB 스키마 확인은 일반 실행 도우미를 사용한다.

## 실제 브라우저 검사

서버의 `/api/v1/auth/github/status`가 enabled=true인 것을 확인한 뒤 frontend 폴더에서 다음을 실행한다.

```powershell
npm.cmd run verify:github-live
```

화면이 보이는 별도 Edge 창을 열며, 임시 브라우저 컨텍스트를 사용한다. API 모킹·비디오·스크린샷·trace·브라우저 저장 상태 내보내기를 사용하지 않는다. 로컬에 새 예약 도메인 example.invalid의 서비스 검사 계정을 만들고 해당 계정에만 아래 검사를 수행한다.

1. 설정의 GitHub 연결 → 실제 GitHub 로그인/MFA/사용자 승인 → callback → 연결 상태 저장.
2. 실제 연결 계정의 공개 저장소 조회.
3. 공개 저장소가 있으면 최대 2개 선택 저장·재조회·저장된 목록으로 MyCode 분석.
4. 서비스 로그아웃 → GitHub 로그인 → 원래 검사 회원과 GitHub 고유 ID 일치 확인.
5. 검사 계정의 서비스 비밀번호로 연결 해제 → 세션 폐기 → 자체 로그인 → 연결과 저장소 선택 삭제 확인.

GitHub 로그인·승인 버튼은 사용자가 직접 진행한다. 연결 시도는 요청마다 5분 안에 완료해야 한다. 도구가 단순 대기 시간 초과로 브라우저를 닫지는 않으며, 만료된 요청의 callback이면 같은 브라우저에서 최대 두 번 새 요청을 시작한다. 이미 다른 서비스 계정에 연결된 GitHub 계정이면 충돌을 보고하고 기존 연결을 옮기거나 삭제하지 않는다. 이 경우 기존 서비스 계정으로 수행하는 별도 검증이 필요하다.

검사 계정에 이번 실행이 연결한 ID만 정리한다. 연결 해제는 GitHub 웹사이트의 OAuth App 승인까지 회수하지 않는다. GitHub 쪽 승인 관리가 필요하면 본인 GitHub 설정에서 처리한다. 브라우저를 강제 종료해 정리를 완료하지 못하면 결과에 정리 필요를 표시한다. 새 로컬 검사 회원은 학습 기록을 만들지 않으며 회원 자체를 자동 삭제하지 않는다.

## 결과 판정

`logs/github-live-verification.result.json`에 고정 상태 코드·검사 통과 여부·건수만 저장한다. 서비스/공급자 토큰·코드·state·비밀번호·메일 주소·소스 코드 원문은 저장하지 않는다. 로그 경로는 Git과 소스/배포 백업에서 제외된다.

- passed: 연결·목록·선택·분석·연결된 계정 로그인·해제가 모두 성공.
- completed-with-unverified-items: 공개 저장소가 없거나 분석 중 외부 오류 등으로 일부 검사를 완료하지 못함.
- failed: 승인 취소·타임아웃·설정 오류·API 오류·검증 실패. 오류 식별자를 기록하고 성공으로 처리하지 않음.

이 검사는 기존 회원의 명시적 연결과 연결된 계정 로그인을 확인한다. GitHub 확인 이메일을 이용하는 최초 소셜 회원가입은 별도 사용자 흐름이며, 이 검사 하나로 완료했다고 기록하지 않는다. 실제 도구 실행 전에는 실제 GitHub 연동 검증 완료 상태가 아니다.

## 승인 페이지 404 확인

GitHub 로그인 이후 `/login/oauth/authorize`에서 404가 보이면 OAuth App 등록과 Client ID를 먼저 확인한다. Client ID는 GitHub 사용자명·레포지토리명·이메일이 아니라 해당 OAuth App 상세 설정의 발급 값이다. Client Secret도 GitHub 비밀번호가 아니라 App의 Generate a new client secret으로 생성한 값이다. callback은 위 표와 일치시킨다. 형식 점검은 오입력 단서일 뿐 실제 GitHub 승인 성공을 보장하지 않는다. 도구는 이 승인 페이지의 404를 GITHUB_AUTHORIZATION_APP_NOT_FOUND로 보고한다.

## 2026-12-07 실제 실행 상태

새 Secret 생성/입력 후 최신 실행(2026-12-06 16:07 UTC / 2026-12-07 01:07 KST)이 passed로 완료됐다. 실제 callback·연결 저장·공개 저장소 조회·2개 선택 저장·MyCode 분석 요청·연결 로그인·연결 해제 및 세션 폐기를 확인했다. 첫 페이지 공개 저장소는 7개였고 선택한 저장소별 12개 파일을 검사했다. 분석은 파일 제한으로 partial=true이며 검사 개념 일치 0건·외부 오류 없음이었다. passed는 이 제한된 범위의 연동 검증 성공이며 전체 저장소 분석이나 최초 소셜 회원가입 완료를 뜻하지 않는다. 검사 회원 ID 33의 연결은 마지막 단계에서 해제됐다.

이전 incorrect_client_credentials 실패 진단은 과거 기록이다. 최신 검증 보고서와 시간을 함께 확인한다. 실행 도우미는 임의의 무효 코드로 자격 증명을 직접 확인한 뒤 서버를 시작한다. 이 사전 확인은 실제 사용자 승인을 대체하지 않는다.

로컬 실행 도우미는 `GITHUB_OAUTH_DIAGNOSTICS_FILE`을 지정한다. 공급자 오류 진단은 단계·허용 목록의 오류명·HTTP 상태·시간만 `logs/github-oauth-diagnostics.result.json`에 기록한다. 요청/응답 원문·Secret·토큰·인증 코드는 기록하지 않는다. 일반 실행은 진단 파일 설정이 비어 있다. 공급자 진단 테스트 6개와 변경 후 백엔드 전체 테스트 116개가 통과했다.
