# 코드잇다 (CodeItda)

CS 개념과 GitHub 코드를 기반으로 학습하는 서비스입니다. 두 팀원이 하나의 모노레포에서 각자 맡은 도메인의 프론트엔드와 백엔드를 개발합니다. 프론트엔드는 React 웹 앱이며, PWA 기능은 추후 추가합니다.

## 기술 스택

| 구분 | 버전 및 구성 |
| --- | --- |
| 프론트엔드 | React 19.3.1, Vite 8.4.0, TypeScript 6.0.3, Tailwind CSS 4.3.5, React Router 8.5.3 |
| 프론트엔드 도구 | Node.js 24.21.0, npm 12.0.2 기준 |
| 백엔드 | Java 21, Spring Boot 4.1.3, Gradle Wrapper 9.9.2 (Groovy) |
| 백엔드 의존성 | Spring MVC, Spring Data JPA, Spring Security, OAuth2 Client, Validation, MySQL Connector/J |
| 데이터베이스 | 로컬 MySQL 8.0.44, `code_itda` |

## 디렉터리 구조

```text
code-itda/
├── frontend/
│   └── src/
│       ├── pages/
│       ├── components/
│       ├── api/
│       ├── hooks/
│       ├── types/
│       └── utils/
├── backend/
│   └── src/main/java/com/codeitda/
│       ├── member/      auth/        subject/    concept/
│       ├── statistics/  settings/    learning/   quiz/
│       └── review/      github/      mycode/     global/
└── database/            # 공통 스키마 SQL 파일 위치
```

## 로컬 실행

저장소를 클론한 뒤 루트에서 시작합니다. 프론트엔드와 백엔드는 각각 별도 터미널에서 실행합니다. 백엔드 실행과 빌드에는 Java 21 JDK와 저장소의 Gradle Wrapper를 사용합니다.

### 1. MySQL 데이터베이스 생성

로컬 MySQL을 시작한 뒤 MySQL CLI 또는 Workbench에서 다음 SQL을 실행합니다.

```sql
CREATE DATABASE IF NOT EXISTS code_itda CHARACTER SET utf8mb4;
```

각 팀원은 자신의 로컬 MySQL을 사용합니다. Hibernate의 `ddl-auto=none` 설정에 따라 스키마 변경은 `database/`에 SQL 파일로 추가하고 검토 후 각자 적용합니다. 현재 초기 스키마 파일은 없습니다.

### 2. 백엔드 환경변수 설정 및 실행

| 변수 | 값 |
| --- | --- |
| `DB_PASSWORD` | 필수. 로컬 MySQL 계정의 비밀번호 |
| `DB_USERNAME` | 기본값 `root`. 다른 계정을 쓰면 해당 사용자명 지정 |
| `DB_URL` | 기본값 `jdbc:mysql://localhost:3306/code_itda`. 포트나 접속 주소가 다를 때 지정 |

Windows PowerShell에서 비밀번호를 입력한 뒤 **같은 터미널**에서 백엔드를 실행합니다.

```powershell
cd backend
$dbPassword = Read-Host 'MySQL 비밀번호' -AsSecureString
$env:DB_PASSWORD = [System.Net.NetworkCredential]::new('', $dbPassword).Password
Remove-Variable dbPassword
.\gradlew.bat bootRun
```

macOS 또는 Linux의 Bash에서는 다음 명령을 사용합니다.

```bash
cd backend
read -rsp 'MySQL 비밀번호: ' DB_PASSWORD
printf '\n'
export DB_PASSWORD
sh ./gradlew bootRun
```

서버는 `http://localhost:8080`에서 실행됩니다. 비밀번호와 API 키는 로컬 환경변수로 관리하고 저장소에 커밋하지 않습니다.

### 3. 프론트엔드 설치 및 실행

다른 터미널에서 저장소 루트로 이동한 뒤 실행합니다.

```bash
cd frontend
npm ci
npm run dev
```

Vite가 출력한 주소의 `/health`를 열고 **연결 확인**을 누릅니다. 기본 주소는 `http://localhost:5173/health`입니다. Vite 개발 서버가 `/api` 요청을 Spring Boot 서버로 전달합니다.

`GET /api/v1/health`가 HTTP 200과 `{"status":"UP"}`을 반환하면 백엔드 HTTP 응답을 확인한 것입니다. Health Check는 DB 쿼리를 실행하지 않습니다. Spring Security는 해당 GET 요청을 인증 없이 허용하고 나머지 애플리케이션 요청에 인증을 요구합니다.

### 빌드 및 테스트

- `frontend/`에서 `npm run build`와 `npm run lint`를 실행합니다.
- `backend/`에서 `DB_PASSWORD`를 설정하고 Windows는 `.\gradlew.bat build`, macOS 또는 Linux는 `sh ./gradlew build`를 실행합니다. 기존 Spring Boot 컨텍스트 테스트는 로컬 MySQL 연결 설정을 사용합니다.

## 협업 규칙

1. `main`에서 `feature/<작업명>` 브랜치를 만들어 개발합니다.
2. GitHub 연동 실험은 `experiment` 브랜치에서 진행합니다.
3. `main`으로 PR을 열고 상대 팀원의 검토를 받은 후 병합합니다.
4. 백엔드 코드는 도메인 패키지에 배치합니다. 공통 코드는 `global`에 둡니다.
5. REST API 기본 경로는 `/api/v1`입니다. JSON 필드명은 `camelCase`, 날짜와 시간은 ISO 8601을 사용하고 서버에는 UTC 기준으로 저장합니다.
6. DB 스키마 SQL은 `database/`에서 공동 관리합니다. `frontend/package-lock.json`과 Gradle Wrapper 파일은 저장소에서 유지합니다.
