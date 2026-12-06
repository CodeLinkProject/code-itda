# 개발자 A 구현 문서

회원·인증, 과목·개념 학습, 개념 통계와 계정 설정의 현재 구현을 정리한다.
공통 데이터·인터페이스의 팀 합의 상태는 [공동 검토안](concept-learning-contract-proposal.md)에서 별도로 확인한다.

| 문서 | 용도 |
|---|---|
| [기능 명세](developer-a-features.md) | 구현 범위와 기능별 완료 조건 |
| [팀장 전달·실행](team-handoff.md) | A 전용 브랜치 확인·DB 준비·비밀 설정·통합 범위 |
| [ERD](developer-a-erd.md) | 실제 SQL 테이블·키·관계·제약조건 |
| [API 명세](api/README.md) | 인증 방법, 요청·응답 예시, API 목록 |
| [OpenAPI JSON](api/openapi.json) | Swagger Editor·Postman 등에 가져올 수 있는 명세 파일 |
| [콘텐츠 검토](concept-content-review.md) | 30개 개념의 검토 항목·보완 사항·근거 |
| [개념 학습](concept-learning.md) | 초기 데이터와 학습 완료 정책 |
| [개념 통계](concept-statistics.md) | 집계 기준·날짜 범위·화면 |
| [회원·설정](member-settings.md) | 회원정보 수정·비밀번호 변경 |
| [인증 보완](auth-hardening.md) | 로그인 제한·만료 기록 정리 |
| [MyCode A 실험](mycode-experiment-a.md) | 공개 저장소 수집·관련 코드 근거·비교 방법 |
| [GitHub OAuth](github-oauth.md) | 로그인·가입·연결·해제·OAuth App 준비 |
| [실제 GitHub 검증](github-live-verification.md) | Client 설정·사용자 승인·실제 연결/로그인/저장소 검사 |
| [공개 저장소 선택](github-repositories.md) | 연결 계정 목록·선택 저장·저장된 목록 분석 |
| [이메일·비밀번호 찾기](account-mail.md) | 이메일 소유권 인증·분실 비밀번호 재설정·로컬 메일함·SMTP |
| [A 독립 구현 마무리](independent-a-completion.md) | 학습 기본 설정·PWA·검증 명령·외부 설정 구분 |
| [배포 준비](deployment.md) | 실행 패키지·운영 프로필·HTTPS 프록시·DB 적용 |
| [TXT 요구사항 대조](requirements-audit.md) | 구현·검증·공동 합의·외부 작업·미완료 조건 구분 |
| [PK 규칙 정리](primary-key-alignment.md) | 숫자 PK·기존 값 보존·백업·010 적용과 검증 |
| [A 화면 와이어프레임](wireframes/README.md) | A 담당 6개 화면 SVG와 동작 기준 |

Notion에서 관리할 명세의 저장소 사본이다. 외부 Notion에는 업로드하지 않았다.
검토한 OpenAPI 파일과 같은 계약을 로컬 서버의 `/v3/api-docs`와 `/swagger-ui/index.html`로 제공한다. 운영 프로필에서는 기본 비활성화하며 토큰 영구 저장·외부 검증기 전송을 사용하지 않는다. [실행 안내](api/README.md)를 참고한다.

## 현재 검증 결과

2026-12-07 기준 백엔드 테스트 116개가 통과했다. 13개 엔티티의 생성형 숫자 PK·도메인 접근·404/405/500 공통 응답·공급자 비밀정보 진단 방어·Swagger 문서 일치/비활성화를 포함한다.
별도로 실제 Edge 브라우저 8개·PWA 캐시 정책 3개 검사와 격리 MySQL SQL 검사 38개가 통과했다. 브라우저 검사는 로그인 자동 갱신 중 늦게 도착한 설정 조회가 새 저장값을 덮어쓰지 않는 경우도 포함한다.
이메일 링크의 목적 구분·만료·재발급·실패 시 이전 링크 보존·동시 재설정·세션 폐기와 로컬 메일함 접근 제한을 포함한다.
콘텐츠 보완 SQL의 반복 적용·개별 수정 보호·완료 기록 보존을 포함한다.
로컬 MySQL의 8개 보완 콘텐츠 24개 필드가 원본 JSON과 일치하고, 개념·완료 기록 수가 유지되는 것을 확인했다.
MyCode 공개 저장소 수집·근거 반환·캐시 재사용·재분석을 실제 GitHub 서버와 확인했다.
OpenAPI 34개 동작·44개 스키마의 JSON 구조·내부 참조 170개·경로 파라미터·필수 속성과 문서 내부 링크를 점검했다.
별도 임시 H2 서버와 실제 Edge로 Swagger 화면 34개 동작 렌더링·JavaScript 오류 없음·외부 요청 없음·브라우저 저장소 미사용을 확인했다. 기존 MySQL 서버와 데이터를 사용하지 않았다.
런타임 명세와 저장소 계약의 경로·스키마·인증 일치, 실제 컨트롤러 34개 동작, Swagger 로컬 자산·비활성화·회원 API 인증을 검사한다. 별도 정식 OpenAPI 검증기는 추가하지 않았으며 콘텐츠는 사람의 최종 검토가 필요하다.
GitHub OAuth는 가짜 공급자 응답으로 요청 검증·가입·충돌·연결·해제를 확인했다. 2026-12-07 실제 GitHub 승인·연결·연결 로그인·저장소 조회/선택·범위 제한 분석·해제를 통과했다. 최초 소셜 회원가입은 별도 실제 검증 대상이다.
이메일은 로컬 메일함·실제 MySQL로 인증 상태 저장·재설정·세션 폐기·새 비밀번호 로그인·재사용 거절까지 확인했다. SMTP 프로토콜은 loopback 테스트 서버와 확인했고 실제 SMTP 계정 수신은 별도다.
