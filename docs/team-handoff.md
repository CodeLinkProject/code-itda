# 개발자 A 브랜치 전달

팀 저장소 `CodeLinkProject/code-itda`의 `feature/developer-a`는 지금까지 작성한 A 독립 구현 전체를 전달하는 브랜치다. 이번 전달은 기존 미커밋 작업을 모은 첫 업로드이며, 이후 기능 변경은 팀 규칙대로 기능별 feature 브랜치와 상호 PR 검토로 진행한다. main 병합이나 B 기능 통합은 이번 업로드에 포함하지 않는다.

## 팀장 PC에서 확인

기존에 미커밋 변경이 있으면 먼저 보존하고, 깨끗한 작업 폴더에서 아래를 실행한다.

```bash
git fetch origin
git switch --track origin/feature/developer-a
```

이미 로컬에 같은 브랜치가 있으면 `git switch feature/developer-a`로 전환한다. A 브랜치에서 확인 후 PR로 main과 비교·검토한다. 원격에 없는 로컬 변경을 덮어쓰거나 강제 push하지 않는다.

## 실행 준비

- Java 21, Node.js 24 LTS, 로컬 MySQL 8을 준비한다. 의존성·실행 명령은 [README](../README.md)를 따른다.
- 빈 DB의 SQL 적용 순서는 001→002→003→004→006→007→008→009→010이다. 005는 기존 초안 콘텐츠 보완용이다. SQL은 database 폴더에 있다.
- 기존 DB에 초기 CREATE SQL을 무조건 재실행하지 않는다. 010은 기존 UUID/해시 값을 별도 컬럼에 보존하면서 숫자 PK로 전환한다. 기존 DB는 백업 후 [010 안내](primary-key-alignment.md)를 따른다.
- DB 비밀번호·JWT Secret·GitHub Client Secret은 포함하지 않는다. 각 PC에서 로컬 환경변수나 실행 스크립트의 숨김 입력으로 설정한다. JWT Secret을 공유할 필요는 없다.
- GitHub OAuth는 서버에 설정한 앱의 callback이 실행 주소와 일치해야 한다. 로컬 기준은 `http://127.0.0.1:5173/api/v1/auth/github/callback`이다. 현재 실행 도우미는 Secret을 디스크에 저장하지 않는다.
- 로그인 상태·회원·학습 기록·개인 저장소 선택은 소스에 포함되지 않는다. Git clone은 개발자의 로컬 DB를 복사하지 않는다.
- 로컬 Swagger는 `http://127.0.0.1:8080/swagger-ui/index.html`이다. 운영 프로필에서는 기본 비활성화한다.

## 검증과 통합 범위

전달 전 백엔드 테스트 116개·프런트 빌드/린트·실제 Edge Swagger 34개 동작 렌더링이 통과했다. 실제 GitHub 연결·연결 로그인·공개 저장소 선택·범위 제한 분석·해제를 확인했다. 최초 소셜 회원가입의 실제 검증, 외부 SMTP 수신·HTTPS 배포·실기기 확인은 별도다.

B의 learning/quiz/review 구현, B 데이터로 계산하는 정답률·취약점·복습 통계, 문제 해설에서 MyCode 진입은 포함하지 않는다. 공통 UI·하단 메뉴·캐릭터·ERD 연결·API 계약·MyCode 최종 선정은 팀 검토 대상이다. [요구사항 대조표](requirements-audit.md)와 [공동 계약 제안](concept-learning-contract-proposal.md)을 참고한다. 콘텐츠는 사람의 최종 검토가 필요하다.

이 PC에서 확인한 결과이며 팀장 PC의 실행 성공을 미리 보장하는 기록은 아니다. 팀장 PC에서는 DB 준비 후 health→로그인→개념/통계/설정→GitHub/MyCode 순서로 확인한다.
