# 개발자 A 작업 재개 기록

저장 기준은 2026-12-07 한국 시간이다. 사용자는 메모장 대조 후 수정과 최신 서버 재실행을 확인하고, 팀장 저장소의 main 이외 A 전용 브랜치 업로드를 요청했다. `feature/developer-a`를 최신 origin/main에서 만들고 기존 A 전체 작업을 보존했다. 실제 원격 업로드 결과는 Git 상태와 원격 브랜치로 확인한다. [팀장 전달 안내](team-handoff.md)를 추가했다.

## 오늘 종료 및 다음 재개 지점

사용자는 오늘 작업을 종료하고 팀장에게 쓰기 권한을 받은 뒤 업로드를 이어가기로 했다. 지금 원격 업로드를 재시도하지 않는다.

- 로컬 브랜치: `feature/developer-a`. A 전체 구현 커밋은 `c2ac999` (`feat: implement developer A learning and GitHub features`)이며 197개 파일을 포함한다. 종료 인계 문서는 별도 로컬 문서 커밋으로 보존한다.
- 원격 저장소: `https://github.com/CodeLinkProject/code-itda.git`. 최신 확인 main은 `7a22c6b`이며 main 직접 push/merge는 하지 않았다.
- `git push --set-upstream origin feature/developer-a`는 403 `Write access to repository not granted`로 실패했다. 원격 A 브랜치 업로드 완료로 처리하지 않는다.
- Git이 실제 인증한 계정은 `apophis1217`이고 GitHub API의 해당 저장소 `permissions.push=false`를 확인했다. Git 사용자명 설정만의 추측이 아니다. 인증 토큰은 출력하거나 파일에 저장하지 않았다.
- 팀장이 저장소 관리 설정에서 `apophis1217`에 Write 권한을 주고 필요한 초대를 사용자가 수락해야 한다. 사용자는 Settings 탭이 없으며 권한 부여는 팀장/관리자가 해야 한다.
- 다음에는 권한 부여/수락 여부 확인 → 원격 최신 상태와 로컬 변경 확인 → `git push --set-upstream origin feature/developer-a` → 원격 브랜치 커밋 일치 확인 순서로 진행한다. 현재 로컬 upstream이 origin/main으로 남아 있으므로 일반 `git push` 대신 위 브랜치를 명시한 명령을 사용한다. push 성공 시 upstream이 A 원격 브랜치로 바뀐다.
- GitHub Secret/DB 비밀번호 저장 방식을 바꾸지 말라는 사용자 결정을 유지한다. Windows 암호화 자동 저장은 제안했지만 사용자가 선택하지 않았다. 서버 재실행 시 로컬 숨김 입력을 사용하며 Secret을 채팅으로 받지 않는다.
- 최신 실제 서버 재시작과 Swagger·GitHub 준비 상태는 이미 확인했고 사용자가 최종 화면을 확인했다. 종료 시점 포트 조회에서는 5173 프런트가 실행 중이고 8080 백엔드는 리스너가 없었다. 다음 실행 때 PID/포트를 다시 확인하며 오늘 값을 가정하지 않는다.
- 소스·SQL·테스트·명세·실행 도우미는 로컬 Git에 보존돼 있다. logs/artifacts/실제 비밀번호·Secret/DB 복구 덤프는 Git에서 제외한다. 다음에 기존 코드를 재생성하거나 B 통합을 임의로 시작하지 않는다.

## 요구사항 후속 수정 완료

검토한 OpenAPI를 실행 jar에 포함하고 `/v3/api-docs`·`/swagger-ui/index.html`로 제공한다. springdoc 3.2.1을 사용하며 OpenAPI 3.0 모드로 nullable를 보존한다. 실제 컨트롤러 34개 동작과 문서의 경로/메서드가 정확히 일치한다. 로컬 자산만 사용하고 외부 검증기로 전송하지 않으며 토큰 영구 저장을 끈다. 운영 프로필에서는 문서가 기본 비활성화된다. `API_DOCS_ENABLED`로 제어한다.

백엔드 전체 테스트 116개·실행 jar 생성·프런트 빌드/린트가 통과했다. 격리된 임시 H2 서버의 실제 Edge에서도 34개 동작 렌더링·JS 오류 없음·외부 요청 없음·브라우저 저장소 미사용을 확인하고 임시 서버를 종료했다. 이후 사용자 숨김 입력으로 실제 서버도 재시작해 health UP·GitHub enabled·Swagger HTTP 200·OpenAPI 34개 동작·프런트 HTTP 200을 확인했다. 비밀정보는 메모리에만 보관하며 추출하거나 파일로 재저장하지 않았다.

API 기능·기존 데이터는 유지했다. GitHub 실제 검증 후 오래된 미검증 표기를 관련 문서에서 정리했다. 남은 조건은 최초 소셜 회원가입의 실제 검증, 팀 UI/캐릭터/인터페이스 합의와 B 통합, 외부 Notion/Figma/Issues/PR 등록, SMTP 수신·공개 HTTPS·실기기 확인, 사람 콘텐츠 검토다. 이를 코드 수정만으로 완료했다고 처리하지 않는다.

## 실제 GitHub 검증 요청 진행 상태

사용자가 실제 연동 검증을 요청했다. `scripts/start-live-github.ps1` 창에서 Client ID·숨김 Secret·숨김 DB 비밀번호 입력이 완료돼 서버 OAuth enabled=true를 확인했다. 설정 값은 파일·채팅에 남기지 않았다. 다음 세션에서는 실행 상태를 다시 확인한다. Client Secret은 채팅으로 받지 않는다.

2026-12-07 01:07 KST 실제 GitHub 검증이 passed로 완료됐다. callback·명시적 연결·소유 공개 저장소 조회(첫 페이지 7개)·2개 선택 저장·저장 목록 분석·GitHub 재로그인으로 동일 회원 확인·연결 해제 및 세션 폐기가 통과했다. 분석은 저장소별 12개 파일 제한으로 partial=true이며, 검사 개념 일치 0건·외부 오류 없음이었다. 전체 소스 분석이나 최초 소셜 회원가입을 검증한 것은 아니다. 검사 회원 ID 33의 연결은 해제됐다.

앞선 실행의 창 닫힘·Client ID 오입력·incorrect_client_credentials 실패는 새 Secret 생성/입력 후 해소됐다. 최신 결과는 logs/github-live-verification.result.json이다. 공급자 진단 파일에 이전 실패가 남아 있어도 시간과 최신 검증 보고서를 함께 확인한다. 비밀정보는 실행 환경 메모리에만 있으므로 서버를 새 창에서 재시작하면 로컬 숨김 입력이 다시 필요하다.

이 도구는 새 로컬 검사 회원에 한해 실제 연결/재로그인/저장소/분석/해제를 검사한다. GitHub 로그인·MFA·승인은 사용자가 직접 한다. 검사 회원은 로그의 testMemberId로 구분한다. [실제 검증 절차](github-live-verification.md)를 따른다. 실패 기록이나 OAuth enabled=true를 실제 승인 성공으로 처리하지 않으며 최초 소셜 회원가입도 별도 검증 대상이다.

## TXT 대조 후 추가 수정

사용자는 B를 제외한 모든 TXT 조건이 완전히 구현됐는지 재확인했고, A 주요 기능 구현 완료와 전체 기획 충족은 다르다고 정정했다. [요구사항 대조표](requirements-audit.md)에 구현·공동 합의·외부 환경·사람 검토·미완료 조건을 구분했다. 다음 세션에서도 전체 TXT 충족 완료라고 표현하지 않는다.

010을 실제 DB에 적용해 A 테이블 13개의 PK를 BIGINT AUTO_INCREMENT로 통일했다. 기존 세션 UUID는 session_key UNIQUE로, 토큰 해시는 별도 UNIQUE로 보존했고 Refresh FK는 새 숫자 PK로 연결했다. 회원·개념 ID와 학습 기록은 유지했다. auth.mail의 MemberRepository 직접 접근은 MemberService로 바꿨고, API 404/405/500 공통 응답·6개 A 화면 SVG 와이어프레임을 추가했다.

격리 마이그레이션 fixture의 기존 값·FK·반복 적용·새 키 생성 검사와 실제 DB 전후 체크가 통과했다. logs/backups/before-010-*.sql에 전체 DB 복구 백업과 SHA-256이 남아 있다. 이 백업은 개인 데이터를 포함하므로 Git·소스 스냅샷·배포 ZIP에 절대 포함하지 않는다. 기존과 달리 로컬 logs 아래에는 이 DB 덤프가 있다.

변경 후 실제 HTTP의 Refresh 회전·문자열 sid 유지·재사용 차단·설정 저장/복원·404/405·로그아웃 검사와 메일 전체 흐름이 통과했다. 최초 변경 전 쿠키를 보관해 비교하던 PowerShell 도우미는 Cookie 헤더 전달 문제로 중단됐고, CookieContainer 사용으로 보완해 실제 전송을 확인했다. 기존 값 보존의 근거는 SQL 전후 비교·격리 fixture이며 최초 전후 HTTP 검사가 성공했다고 기록하지 않는다. 상세는 [PK 정리 기록](primary-key-alignment.md)을 따른다.

## 유지할 작업 범위

- 개발자 A 담당은 member/auth/subject/concept/statistics/settings 및 GitHub·MyCode 독립 실험이다.
- B 담당 learning/quiz/review의 테이블·기능은 수정하지 않았다. B 통합 통계·전체 활동 집계·최종 MyCode 선정·공통 UI 합의는 나중에 진행한다.
- 기존 회원·콘텐츠·학습 기록을 삭제하거나 프로젝트를 재생성하지 않는다. SQL은 필요한 추가분만 검토해 적용한다.
- Git은 main + feature 전략이며 develop은 쓰지 않는다. 사용자가 A 전용 브랜치 업로드를 명시적으로 요청했다. 이번 첫 전달 브랜치는 feature/developer-a이며 main 직접 push/merge와 PR 생성은 포함하지 않는다.

## 현재 구현

| 영역 | 구현 상태 |
|---|---|
| 회원·인증 | 자체 가입/로그인/로그아웃, BCrypt, JWT Access 15분, HttpOnly Refresh 절대 7일, 회전·재사용 차단, 로그인 제한·만료 정리 |
| 회원·계정 | 내 정보·닉네임 수정, 현재 비밀번호 확인 후 변경, 변경 시 전체 본인 세션 폐기 |
| 이메일 | 인증 30분·재설정 15분 일회용 링크, 해시만 DB 저장, 재발급/만료/동시 소비 방어, 로컬 메일함·SMTP 발송 코드 |
| 과목·개념 | DB 1과목/2영역/5단원/30개 개념, 검색·완료 필터, 상세·예시·DBMS 주의사항, 최초 완료 기록 보존 |
| 통계 | 개념 진행률·영역/단원 집계·한국 날짜 활동/잔디·30/90/365일. 문제 정답률·취약 개념·복습 통계는 B 통합 대기 |
| 설정 | 계정 관리·이메일·GitHub 연결 상태, 계정별 개념맵 기본 필터와 통계 기간 저장. 로그인 자동 갱신 중 편집/저장 보호 |
| GitHub | OAuth 가입/로그인/연결/해제 코드, PKCE/state/브라우저 검증, 공개 저장소 조회·최대 2개 선택 저장 |
| MyCode A | 공개 코드 수집·30개 개념 키워드 근거·커밋 고정 링크·민감 줄 마스킹·캐시/수동 재분석·결과 다운로드 |
| PWA | Manifest·PNG 아이콘·설치 안내·명시적 업데이트·오프라인 연결 안내. 공개 정적 자산만 캐시 |
| 배포 준비 | 실행 jar·정적 빌드·SQL·문서 패키지, prod 설정 검증, 단일 호스트 HTTPS Nginx 예시 |

알림·다크 테마는 확정 요구사항이 아니므로 A 설정 범위에 추가하지 않았다. 관리자 콘텐츠 CRUD도 현재 범위가 아니다. 공통 members 응답 구조와 기존 컬럼은 유지한다.

## 검증 완료

- backend 전체 테스트 116개 통과. 숫자 생성 PK·도메인 의존·공통 API 오류·공급자 진단·실행 API 문서 검사 포함. 전체 테스트는 H2로 실행하며 실제 DB 비밀번호가 필요 없다.
- 실제 Edge 브라우저 검사 8개 통과: 비밀번호 찾기, fragment 제거·명시적 인증, 비밀번호 확인, 설정 저장/기본값 복원, 개념 필터, PWA 오프라인·캐시, 모바일 폭, 토큰 갱신 중 늦은 조회와 저장 경쟁.
- PWA 정책 검사 3개 통과. API·Authorization·POST·쿼리·다른 origin 우회와 명시적 업데이트를 확인했다.
- 실제 MySQL 격리 DB의 SQL 검사 38개 통과. 실행이 만든 난수 DB만 정리했다.
- 실제 로컬 메일함/DB에서 인증 → 재설정 → 기존 JWT/비밀번호 거절 → 새 비밀번호 로그인 → 링크 재사용 거절 → 로그아웃 성공.
- 실제 DB에서 학습 기본값 조회·저장·재조회·복원·30개 개념 조회·로그아웃 차단 성공. 기존 회원의 학습 기록을 검사에 사용하지 않았다.
- 프런트 빌드·린트, 실행 jar 생성, OpenAPI 34개 동작/44개 스키마/170개 내부 참조, 문서 링크·diff 공백 검사 통과.
- 배포·소스 스냅샷은 artifacts 폴더에서 최신 UTC 파일명을 확인한다. 010이 포함되지 않은 이전 패키지로 새 코드를 실행하지 않는다.

검사 상태 파일은 logs/ 아래에 있고 Git에서 제외된다. 회원·학습 기록은 로컬 MySQL에 있으며 010 전 복구 덤프는 logs/backups에만 있다. 소스 스냅샷·배포 ZIP에는 DB 덤프를 넣지 않는다. 실제 비밀번호·Client Secret·메일 접근 키는 문서나 Git에 저장하지 않는다.

## Git 상태

- 저장소: `C:/Users/dabae/Desktop/backendtp/code-itda`
- 원격: `https://github.com/CodeLinkProject/code-itda.git`
- 전달 브랜치: `feature/developer-a`
- 작업 시작 기준 main: `7a22c6b` / `chore: initialize CodeItda project`. 최신 커밋은 git log로 확인한다.
- 이번 첫 전달은 전체 A 소스·SQL·테스트·문서를 포함한다. 기존 작업을 reset/clean/stash 삭제 등으로 정리하지 않는다.
- main에 바로 push/merge하지 않는다. 이후 기능 변경은 팀 규칙의 기능별 feature 브랜치·실험 브랜치·상호 검토를 따른다.
- artifacts/logs/node_modules/build/dist/실제 비밀정보는 업로드하지 않는다. frontend/package-lock.json, Gradle Wrapper, SQL, 테스트, 문서는 포함 대상이다.

## 실행과 최종 점검

개발 화면은 `http://127.0.0.1:5173`이다. 저장 시 프런트/백엔드는 실행 중이고 GitHub OAuth는 enabled=false, 메일은 local 모드였다. 프로세스 ID나 실행 상태가 다음 날에도 같다고 가정하지 않는다. 로컬 JWT 키는 재시작 시 바뀔 수 있으므로 필요하면 다시 로그인한다.

```powershell
# 기존 백엔드와 포트 충돌이 없는지 확인한 후 저장소 루트에서 실행
powershell -ExecutionPolicy Bypass -File scripts/start-account-mail.ps1 -VerifyContent -VerifyLocal

# 실제 서버의 설정·조회·로그아웃 검사
node scripts/verify-independent-a.mjs

# backend 폴더
.\gradlew.bat test bootJar

# frontend 폴더
npm.cmd run lint
npm.cmd run build
npm.cmd run test:pwa
npm.cmd run test:e2e
```

PowerShell 실행 정책 때문에 npm은 `npm.cmd`를 사용한다. Playwright는 설치된 Microsoft Edge와 로컬 4173 preview를 사용하며 API 응답을 가짜로 제공하는 UI 검사다. UI 검사가 실제 OAuth 승인을 대신하지 않는다.

DB 스키마는 001~010이며 005는 기존 초안 보완이다. 신규 빈 DB 순서는 001→002→003→004→006→007→008→009→010다. 001~003·006·007은 기존 테이블에 재실행하지 않는다. 학습 기본값은 009 member_settings에 있다. ddl-auto=none을 유지한다.

## 외부 설정 후 남은 확인

실제 GitHub의 기존 회원 연결·목록·선택·범위 제한 분석·연결 로그인·해제는 위 최신 실행에서 통과했다. 최초 소셜 회원가입은 별도 확인 대상이다. 단계/허용 오류명만 기록하는 로컬 진단을 추가했으며 공급자 테스트 6개와 변경 후 전체 116개 테스트가 통과했다. 실행 도우미는 서버 교체 전에 임의의 무효 코드로 GitHub에 입력된 자격 증명을 직접 확인한다. 이 사전 검사는 실제 승인을 대신하지 않는다. 다음 실행 전 현재 PID/포트를 재확인한다. Secret은 채팅이나 파일로 받지 않는다.

실제 SMTP 계정의 메일 수신, 서버·도메인·TLS를 이용한 공개 배포도 아직 확인하지 않았다.

콘텐츠는 AI 기술 재검토와 SQL 검사를 완료했다. 기획의 사람 최종 검토는 별도로 유지한다. B 통합은 사용자가 나중에 하기로 했으므로 최종 점검 중 임의로 시작하지 않는다.

## 참고 파일

- [독립 구현 상세](independent-a-completion.md)
- [문서 전체 목록](README.md)
- [기능 명세](developer-a-features.md), [ERD](developer-a-erd.md), [API](api/README.md)
- [이메일](account-mail.md), [OAuth](github-oauth.md), [저장소 선택](github-repositories.md)
- [콘텐츠 검토](concept-content-review.md), [배포 준비](deployment.md)
- 최신 실행 패키지: `artifacts/release-*.zip` 중 최신 UTC 파일명. 010 SQL 포함 여부 확인.

실행 패키지는 전체 소스 백업이 아니다. 새로 생성한 소스 스냅샷과 원본 작업 폴더도 함께 보관한다. 소스 스냅샷에는 이 저장소의 Git 제외 대상이 아닌 코드·SQL·테스트·문서를 담고 .git·개인 IDE 설정·의존성·빌드 산출물·로그·DB 덤프·비밀정보는 포함하지 않는다.
