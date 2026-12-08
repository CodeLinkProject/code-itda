# CodeItda 단일 EC2 배포

Ubuntu 24.04 LTS에서 Nginx가 HTTPS를 종료하고 React 정적 파일을 제공합니다. 같은 HTTPS 출처의 `/api/` 요청은 `127.0.0.1:8080`의 Spring Boot JAR로 전달합니다. MySQL 8.0은 같은 서버에서 실행합니다.

## 1. 로컬 빌드와 검사

Java 21 JDK, Node.js 24, npm, MySQL 8.0을 사용합니다. 새 로컬 DB에는 아래 DB 절차의 신규 설치 순서를 적용합니다. 로컬 앱 계정의 DB 접속값과 로컬용 JWT 키를 프로세스 환경에 주입합니다. 키는 32바이트 이상 난수의 Base64 값을 사용합니다.

저장소 루트에서 프런트 의존성을 설치합니다.

```powershell
npm.cmd --prefix frontend ci
```

백엔드 터미널은 `backend` 디렉터리에서 시작합니다.

```powershell
.\gradlew.bat bootRun
```

프런트 터미널은 `frontend` 디렉터리에서 시작합니다.

```powershell
npm.cmd run dev -- --host 127.0.0.1 --port 5173 --strictPort
```

기본 프록시는 `http://127.0.0.1:8080`입니다. 다른 백엔드 포트를 쓸 때는 프런트 프로세스에 `CODEITDA_API_TARGET`을 지정합니다. 로컬 OAuth를 설정했다면 프런트 주소와 callback에 동일한 호스트와 포트를 사용합니다.

```powershell
# 저장소 루트에서 실행
node database/learning/generate-seed.mjs --check
powershell -ExecutionPolicy Bypass -File scripts/build-release.ps1

# frontend 디렉터리에서 실행
npm.cmd run test:e2e
npm.cmd run verify:api-docs
# 회원을 생성하는 통합 검사는 전용 로컬 DB에서 실행
$env:CODEITDA_LIVE_E2E = '1'
npm.cmd run test:e2e -- integration-live.spec.ts
Remove-Item Env:CODEITDA_LIVE_E2E
```

릴리스는 JAR·정적 프런트·적용 대상 SQL·설정 예시·API 명세·리비전·SHA-256 목록을 `artifacts/release-*.zip`에 담습니다. 기본 실행에서 전체 백엔드 테스트, 프런트 lint/build, SW 단위 테스트를 실행합니다. Playwright는 Microsoft Edge를 사용합니다. 실제 MySQL 및 공개 GitHub를 호출하는 브라우저 테스트에는 별도 로컬 DB와 GitHub REST 호출 여유가 필요합니다. 릴리스 포장은 검증한 Git 커밋에서 실행합니다.

## 2. EC2 및 HTTPS 준비

1. Ubuntu 24.04 EC2에 관리용 SSH 경로를 확보하고 DNS를 해당 인스턴스의 공개 주소에 연결합니다. 보안 그룹은 80·443을 서비스에 개방하고 22는 관리자 접속 범위로 제한합니다. MySQL 3306과 Spring 8080은 루프백에서 사용합니다. [AWS 보안 그룹 규칙](https://docs.aws.amazon.com/AWSEC2/latest/UserGuide/security-group-rules-reference.html)
2. 인스턴스에 `sudo apt update` 후 `sudo apt install openjdk-21-jre-headless mysql-server nginx unzip`을 실행합니다. `java -version`과 `sudo mysql -N -e 'SELECT VERSION()'`로 설치 버전을 확인합니다. [Ubuntu 24.04 릴리스 노트](https://documentation.ubuntu.com/release-notes/24.04/)
3. 도메인의 TLS 인증서를 발급합니다. Certbot을 쓰면 먼저 인증서가 없는 HTTP 사이트를 구성한 뒤 발급하고, 인증서 경로가 생긴 다음 `deployment/nginx.conf.example`의 서버 이름·인증서·루트 경로를 교체합니다. 인증 갱신과 Nginx reload도 확인합니다. `sudo nginx -t`를 통과한 설정만 `sudo systemctl reload nginx`로 적용합니다. [Ubuntu TLS 인증서 안내](https://ubuntu.com/os/docs/latest/how-to/security/certificates/obtain-tls-certificates/)

## 3. DB 설치 또는 업그레이드

**신규 DB.** DBA 계정으로 utf8mb4 스키마를 만들고 패키지를 풀어 아래 순서대로 적용합니다. 셸은 ZIP 압축을 푼 디렉터리에서 실행합니다.

```bash
sudo mysql -e "CREATE DATABASE code_itda CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci"
set -e
for migration in database/00{1,2,3,4,6,7,8,9}_*.sql database/010_*.sql \
  database/learning/001-schema.sql database/learning/002-db-questions.sql database/mycode.sql; do
  sudo mysql --default-character-set=utf8mb4 code_itda < "$migration"
done
sudo mysql --default-character-set=utf8mb4 code_itda < database/learning/integration-check.sql
```

검증 결과는 미매핑 0건, 문항 90개와 개념 30개입니다. 앱 계정은 루프백에만 접속하고 `code_itda.*`에 `SELECT, INSERT, UPDATE, DELETE` 권한을 부여합니다. `ddl-auto=none`으로 실행합니다.

**기존 A 스키마.** 적용된 SQL을 확인하고 전체 백업을 확보합니다. 누락된 기존 마이그레이션만 적용합니다. `005`는 초안 콘텐츠 보완에 사용합니다. `010`이 필요하면 앱 중지 후 별도 절차를 따릅니다. 이후 SOL의 스키마·시드와 `database/mycode.sql`을 적용하고 매핑을 검사합니다. 실험용 MyCode DB·계정·벡터는 원래 환경에 보관합니다. [010 PK 마이그레이션](primary-key-alignment.md)

## 4. 릴리스 배치와 환경 변수

`sha256sum -c SHA256SUMS.txt`로 검증한 뒤 압축을 푼 버전을 `/opt/codeitda/releases/<릴리스>`에 배치합니다. `/opt/codeitda/current`가 해당 디렉터리를 가리키게 하고, Nginx 워커가 `frontend`를 읽을 수 있게 권한을 설정합니다. 서비스는 전용 OS 계정으로 실행합니다. 아래 유닛은 `/etc/systemd/system/codeitda.service`의 예시입니다.

```ini
[Unit]
Description=CodeItda backend
After=network.target mysql.service

[Service]
User=codeitda
Group=codeitda
EnvironmentFile=/etc/codeitda/production.env
WorkingDirectory=/opt/codeitda/current
ExecStart=/usr/bin/java -jar /opt/codeitda/current/backend.jar
Restart=on-failure

[Install]
WantedBy=multi-user.target
```

`deployment/environment.example`을 참고해 root 소유 및 권한 0600의 환경 파일을 채웁니다. 운영 JWT 키는 재시작 간 유지합니다.

| 환경 변수 | 적용 |
| --- | --- |
| `SPRING_PROFILES_ACTIVE=prod`, `FRONTEND_ORIGIN=https://<도메인>` | 필수. Secure 쿠키, 백엔드 루프백, 운영 Swagger 기본 비활성 |
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `JWT_SECRET` | 필수. JDBC 접속값에 `connectionTimeZone=UTC` 사용 가능 |
| `GITHUB_CLIENT_ID`, `GITHUB_CLIENT_SECRET`, `GITHUB_CALLBACK_URL` | OAuth 사용 시 GitHub OAuth App에 Homepage URL과 `https://<도메인>/api/v1/auth/github/callback` 등록. Client ID·Secret을 쌍으로 설정 |
| `GITHUB_TOKEN` | 공개 REST 호출 한도 확보용 선택 설정. OAuth 사용자 연결 정보와 별도 |
| `MAIL_MODE=smtp`, `SMTP_HOST`, `SMTP_PORT`, `SMTP_USERNAME`, `SMTP_PASSWORD`, `SMTP_FROM`, `SMTP_AUTH=true`, `SMTP_STARTTLS=true` | 메일 사용 시 발송자 검증과 STARTTLS 접속 준비. 미설정 시 `MAIL_MODE=disabled` |
| `MYCODE_AI_API_KEY` | 실제 AI 모드 활성화. 키가 비어 있으면 공개 코드 로컬 검색 사용 가능 |
| `MYCODE_GITHUB_MAX_FILES`, `MYCODE_GITHUB_MAX_BLOB_REQUESTS`, `MYCODE_ANALYSIS_REAL_MAX_CHUNKS`, `MYCODE_ANALYSIS_PARALLEL`, `MYCODE_AI_DAILY_CALL_LIMIT` | 초기 권장값 각각 15, 20, 20, 2, 80 |
| `MYCODE_AI_EMBEDDING_MODEL`, `MYCODE_AI_LLM_MODEL` | 기본 `text-embedding-3-small`, `gpt-4o-mini` |

`sudo systemctl daemon-reload` 후 `sudo systemctl enable --now codeitda`로 시작합니다. 새 릴리스 적용 시 심볼릭 링크를 바꾼 다음 서비스를 재시작합니다. Nginx 예시는 MyCode에만 135초 읽기 제한을 적용합니다. V1 분석 예산은 120초이고 검색 예산은 70초입니다.

## 5. 공개 URL 검증과 복구

- 외부 HTTPS 주소에서 health, 가입·로그인, 개념 완료, 문제 제출·해설·결과와 복습, MyCode 근거 링크, 통계, 로그아웃을 실행합니다. 새로고침 뒤 보호 경로와 기존 기록이 복원되는지 확인합니다.
- 인증을 활성화한 경우 실제 GitHub 신규 가입·연결·저장소 선택·재로그인·해제와 SMTP 메일 인증·재설정 링크를 확인합니다. 실제 AI는 동의 후 좁은 디렉터리에서 분석·검색하고 공급자 사용량과 애플리케이션 쿼터를 대조합니다.
- HTTPS에서 모바일 Safari와 Chrome의 홈 화면 추가·실행, 업데이트, 오프라인 안내를 확인합니다. 운영 JAR에는 Basic 로그인·샘플·baseline·benchmark·A 실험 API를 포함하지 않습니다.
- 앱 오류 시 동일 스키마와 호환되는 직전 릴리스로 링크를 되돌리고 서비스를 재시작합니다. 010 전후처럼 스키마가 달라지면 호환 JAR 또는 검증한 DB 복구 절차를 사용합니다.
