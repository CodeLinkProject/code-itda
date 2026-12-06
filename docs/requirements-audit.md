# 기획 TXT 요구사항 대조

기준은 저장소 상위 폴더의 `백엔드 계획 내용 요약.txt`와 `백엔드 팀플 추가내용.txt`다. 2026-12-07 현재 A 코드·SQL·문서를 해당 조건과 다시 대조했다. 이 표의 구현 완료는 A 코드의 상태를 뜻하며, 공동 합의·공개 배포·사람 검토의 완료를 뜻하지 않는다. GitHub 외부 계정 검증 결과는 항목별로 구분한다.

## 항목별 상태

| TXT 항목 | 요구사항 | 현재 처리와 근거 | 상태 |
|---|---|---|---|
| 1 프로젝트 | 모바일 중심 React 웹·PWA, 초기 DB 과목, 과목 확장 구조 | 반응형 A 화면·Manifest/Worker, subjects→areas→units→concepts | A 구현 완료 |
| 2 Must Have | 회원가입·로그인, 개념 학습, GitHub/MyCode | 자체 인증·30개 콘텐츠·키워드 MyCode A 실험. 실제 GitHub 연결·재로그인·저장소 선택·분석 요청·해제 통과 | A 구현/실제 검증 완료, 최초 소셜 가입 별도 |
| 2 Must Have | 문제풀이 | quiz/learning 도메인 | B 범위 보류 |
| 2 Should Have | 통계·개념맵·설정 | 개념 진행률·활동·잔디·설정. 정답률/취약점/복습은 B 데이터 대기 | A 구현 완료/통합 보류 |
| 2 Should Have | 자동 복습·대표 캐릭터 | 복습은 B 담당, 캐릭터 디자인/담당자는 공동 결정 | B/공동 보류 |
| 2 Could Have | 역방향 코드 학습·영어 학습 | 선택 기능으로 이번 범위에 추가하지 않음 | 선택 범위 제외 |
| 3 화면 | 로그인·가입·개념맵·개념 학습·통계·설정 | 구현 경로와 6개 SVG 구조 도면을 [화면 설계](wireframes/README.md)에 연결 | A 구현 완료 |
| 3 화면 | 문제 중심 메인·문제 개수 선택·해설 | 현재 `/`는 A 계정 진입 화면, `/quiz`는 준비 표시. 최종 메인은 B 화면과 연결 | B 통합 보류 |
| 3 화면 | 메인/개념맵/통계/설정 하단 내비게이션 | 현재 A 상단 메뉴. 공통 하단 메뉴를 최종 구현했다고 처리하지 않음 | 공동 UI 보류 |
| 4 역할 | A/B 도메인별 풀스택, B 스키마 임의 변경 금지 | A 담당 엔티티·API·UI·SQL만 수정. 회원/개념의 B 연결 계약은 제안 문서 유지 | 준수 |
| 5 기술 | React·TS·Vite·Tailwind·Router, Java 21·Boot·Gradle·JPA·Security·JWT·MySQL | 기존 package/lockfile·Gradle 유지. RN/Expo/벡터 DB/새 아키텍처 미도입 | 준수 |
| 5 외부 기술 | MyCode 기술 자유, Embedding/Qdrant 선택 | 공개 GitHub REST+키워드 방식. LLM 의미 분석을 구현했다고 처리하지 않음 | 허용된 독립 실험 |
| 6~8 환경 | 기존 모노레포 유지·health·도메인 패키지 | 재생성 없이 기존 프로젝트 확장, health 형식 유지 | 준수 |
| 9 콘텐츠 | 2영역·5단원·30개 코드/제목, DBMS 차이, 저장형 초기 데이터 | concepts-db.json·004/005 SQL, 콘텐츠 기술 검토·격리 MySQL 검사 | A 구현 완료 |
| 9 콘텐츠 | 사람이 검토 | AI 기술 재검토와 SQL 검증 기록 제공. 사람의 검토를 대체했다고 기록하지 않음 | 사람 검토 필요 |
| 9/13 PK | BIGINT AUTO_INCREMENT, concept_code 별도 UNIQUE | 010 SQL로 예외 5개 테이블을 정리. 13개 엔티티 생성형 Long PK 검사. UUID·해시는 별도 UNIQUE 값 | 수정/실제 DB 적용/검증 완료 |
| 10 인증 | 자체·GitHub 가입/로그인·연결·중복 정책·JWT·로그아웃 | 기능·정책 문서와 통합 테스트. 실제 OAuth 연결/로그인/해제 통과. GitHub 없이 일반 학습 가능 | 구현 완료, 최초 소셜 가입만 실제 검증 별도 |
| 11 MyCode | public만·복수 선택·수동 분석/재분석·빈 결과·개념 기반 | 최대 2개 저장소, 커밋 고정 근거·설명·부분 결과 표시. 개념 화면 진입 구현 | A 독립 구현 완료 |
| 11 MyCode | 해설 화면 진입·A/B 동일 조건 비교·최종 선정 | A 실험 결과 다운로드 제공. 해설 화면은 B 연결 후 구현 | 공동 통합 보류 |
| 12 통계 | 최초 개념 기록·날짜·분모·B 풀이/복습 정보 활용 | 한국 날짜·분모·최초 완료 기준 명시. B 조회 계약은 제안 | A 구현 완료/공동 합의 대기 |
| 13 DB | 담당 SQL·JPA·ddl-auto=none·초기 Flyway 미도입 | 001~010 수동 SQL·실행 도우미. 010 전 백업/격리 검증/변경 후 데이터 확인 | 준수 |
| 14 API | REST, /api/v1, camelCase JSON, UTC/ISO, data/code/message, 204 무본문 | 기존 성공 응답 유지. 404·405·500과 필수 파라미터 오류도 공통 형식으로 보완 | 구현/검사 완료 |
| 14 URL | 소문자·kebab-case·복수형 명사 | members/subjects/concepts/statistics/experiments 등 자원 이름 확인. auth/github는 기능 namespace이며 signup/login/refresh/logout/analyze 등의 POST 처리 경로는 기존 계약 유지 | 처리 경로 해석/계약은 공동 검토 대상 |
| 14 접근 | 다른 도메인의 Repository 직접 접근 지양, 통계 집계 쿼리 허용 | auth.mail→member Repository 의존 제거, MemberService로 잠금·자격 지문·비밀번호 변경 위임. top-level 도메인별 의존 검사 추가 | 수정/검사 완료 |
| 14 문서 | API 명세·Notion·Swagger/OpenAPI | 검토한 명세를 빌드에 포함하고 로컬 Swagger UI·/v3/api-docs 제공. 34개 동작의 컨트롤러 일치 검사. 운영 기본 비활성화 | 저장소·실행 문서 완료/Notion 등록 대기 |
| 15 Git | main+feature, experiment/github-a, 자체 검사→PR→상호 검토→main | 사용자가 첫 A 전체 전달을 전용 브랜치로 요청해 feature/developer-a 생성. main은 유지. 이후 기능별 브랜치·PR 검토로 진행 | 전용 브랜치 전달, PR/팀 검토·main 병합 별도 |
| 15 작업관리 | Notion·Issues·PR·Figma | 로컬 문서·SVG 준비. 외부 워크스페이스/팀 프로젝트에 임의 등록하지 않음 | 외부 작업 대기 |
| 16 UI | 모바일 반응형·Tailwind·Router·간단한 와이어프레임 | A 6개 화면 SVG, 모바일 폭/화면 동작 자동 검사 | A 구현/설계 완료 |
| 16 공통 UI | 색·글꼴·버튼·하단 메뉴·레이아웃 합의 | 현재 초록색 A 시안 유지. 합의 완료로 표시하지 않음 | 공동 결정 보류 |
| 16 PWA | Manifest·Worker·아이콘·설치·HTTPS·기기 호환·캐시 주의 | 설치/업데이트/오프라인 안내·개인 API 캐시 방어 구현. HTTPS 설정 예시·패키지 제공 | 로컬 검증 완료/실제 배포·기기 확인 대기 |
| 17 보안 | 비밀정보 Git 제외·명시적 공개 API·lockfile/Wrapper 관리 | 비밀값은 실행 환경만 사용. API 전체 permitAll 안 함. DB 복구 백업은 Git 제외 logs/backups 안에만 보관 | 준수 |
| 18~20 순서/지원 | 기존 코드 확인·A 위주·중요 로직 설명·실제 구현/검증 구분 | 저장소 명세·검증 기록·인계 문서 제공, B 코드/미확정 공통 정책 임의 확정 안 함 | 범위별 기록 |

## 이번에 바로 수정한 항목

인증·메일·설정 PK 예외를 숫자 자동 생성 키로 정리하고 기존 세션 UUID·토큰 해시·회원 연결을 보존한다. auth.mail의 회원 Repository 접근을 제거했다. 예상하지 못한 API 오류·없는 경로·미지원 메서드도 JSON 공통 형식으로 반환한다. 6개 A 화면 와이어프레임과 이 요구사항 대조표를 저장했다.

후속으로 실행 Swagger UI와 OpenAPI를 추가했다. 문서와 실제 컨트롤러 34개 동작 일치·nullable 스키마 보존·회원 인증 유지·문서 비활성화·실제 Edge 렌더링을 확인했다. 백엔드 전체 116개와 프런트 빌드/린트가 통과했다. 실제 GitHub 연결·로그인·저장소·해제 검증 기록도 현재 결과로 정리했다. 실제 서버 재시작 후에도 Swagger 200과 명세 34개 동작을 확인했다.

## 완료로 표시하지 않은 항목

B 기능·공통 UI/캐릭터/하단 메뉴·공통 데이터 채택·최종 MyCode 선정·기능 통합, 최초 GitHub 소셜 가입의 실제 검증·SMTP 수신·HTTPS 배포·실기기 확인, Notion/Figma/Issues/PR 등록, 사람의 콘텐츠 최종 검토는 별도다. 기존 auth 처리 URL을 한꺼번에 바꿔 공통 계약이 확정됐다고 처리하지 않는다. 이 표를 근거로 다음 최종 점검에서 미완료 조건을 유지한다.
