# A 독립 구현 배포 준비

이 문서는 A 기능을 실행 가능한 파일로 묶는 준비다. B 기능 통합·팀 최종 배포 도메인 결정·실제 공개 배포는 수행하지 않는다. Docker나 새로운 호스팅 서비스는 도입하지 않는다.

## 패키지 생성

저장소 루트에서 실행한다. Java 21·Node.js·설치된 npm 의존성이 필요하다.

```powershell
powershell -ExecutionPolicy Bypass -File scripts/build-release.ps1
```

backend 전체 테스트·실행 jar 생성, frontend 린트·빌드를 수행한다. `artifacts/release-<UTC시각>-<난수>.zip`에 backend.jar·frontend 정적 파일·database SQL·docs·deployment 설정 예시·SHA256SUMS.txt를 묶는다. Git·로그·사용자 DB 덤프·node_modules·실제 환경변수·키 파일은 포함하지 않는다. 이미 통과한 동일 소스의 검사 중복을 피하려면 `-SkipChecks`로 테스트/린트를 생략하고 빌드만 수행할 수 있다. 배포 전에는 해당 소스의 전체 검사 결과가 있어야 한다.

## 단일 서버 구성

1. Java 21, MySQL 8.0.44, Nginx와 유효한 TLS 인증서를 준비한다.
2. 프런트 파일을 `/opt/codeitda/current/frontend`, jar를 `/opt/codeitda/current/backend.jar`에 놓는다.
3. `deployment/nginx.conf.example`의 예시 도메인·인증서 경로를 실제 값으로 바꾸고 Nginx http 컨텍스트에서 포함한다. `nginx -t`로 확인한 뒤 적용한다.
4. `deployment/environment.example`의 변수명을 참고해 호스트의 보안 환경변수 관리 방법으로 값을 제공한다. 실제 값을 Git이나 패키지에 넣지 않는다. JWT_SECRET은 32바이트 이상 난수의 Base64다. 재시작해도 같은 키를 유지하며 임의로 교체하면 기존 Access 토큰이 무효화된다.
5. `SPRING_PROFILES_ACTIVE=prod`로 `java -jar backend.jar`를 실행한다. 서비스 계정과 DB 최소 권한 계정을 사용하고 생명주기는 서버의 프로세스 관리 도구로 관리한다.

prod 프로필은 백엔드를 127.0.0.1:8080에만 바인딩하고 Nginx를 통해 접근하도록 구성한다. Nginx가 클라이언트의 전달 헤더를 덮어쓰고 Spring은 loopback 프록시만 신뢰하므로 요청 제한에 실제 접속 IP를 사용할 수 있다. SQL 로그는 끄고 Secure 쿠키를 사용한다. localhost 개발 모드를 외부에 공개하지 않는다.

운영 설정은 HTTPS frontend origin·Secure 쿠키·GitHub 설정의 짝·동일 origin callback·로컬 메일함 비활성화·SMTP STARTTLS를 검사한다. 일부가 잘못되면 시작 시 설정 오류로 중단한다. SMTP·GitHub 기능은 준비된 경우에만 활성화하며 메일 미설정 상태에서는 관련 API가 503을 반환한다.

Nginx는 SPA 경로 새로고침과 `/api/` 프록시를 제공한다. 해시 자산만 장기 캐시하고 sw.js·HTML·Manifest는 재검증한다. API는 no-store다. 액세스 로그에서 OAuth query를 제외한다. Service Worker 설치·오프라인 안내는 실제 HTTPS 환경에서 다시 확인한다.

## DB 적용

신규 빈 DB: 001 → 002 → 003 → 004 → 006 → 007 → 008 → 009 → 010 순서로 검토해 적용한다. 005는 기존 초기 콘텐츠의 보완용이다. 이미 존재하는 001~003·006·007 테이블을 재생성하지 않는다. 기존 DB는 백업 후 없는 스키마와 필요한 ALTER를 적용한다. 특히 010은 서버 중지·백업 후 적용하고 기존 값·FK를 확인한다. [PK 변경 절차](primary-key-alignment.md)를 따른다. 앱은 `ddl-auto=none`을 유지한다. 운영 앱 계정에 스키마 변경 권한을 상시 부여하지 않는다.

`database/verification/`는 서비스 데이터 초기화용 SQL이 아니다. 전용 검증 스크립트 외에는 적용하지 않는다.

## 배포 후 확인

health → 가입/로그인 → 설정 저장 → 개념 학습 완료/통계 → 이메일 인증/분실 재설정 → 설정된 경우 실제 GitHub 승인 → 앱 설치/오프라인 안내 순서로 확인한다. 데이터 마이그레이션을 되돌리거나 테이블을 삭제하는 자동 롤백은 제공하지 않는다. 010 이후에는 문자 PK를 전제로 하는 이전 jar를 그대로 되돌리면 호환되지 않는다. 현재 스키마와 호환되는 빌드를 사용하거나 별도로 검토한 DB 복구 절차와 함께 복원한다.

이 저장소에서는 패키지 생성과 로컬 검사만 수행한다. 실제 서버의 Nginx 검사·TLS·공개 접속·메일 수신·OAuth 승인은 외부 설정 후 확인해야 한다.
