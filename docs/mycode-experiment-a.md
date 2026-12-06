# MyCode 개발자 A 독립 실험

공개 GitHub 저장소에서 DB 개념 관련 구문을 찾아 코드 줄과 설명을 제공하는 키워드 기반 구현이다.
GitHub OAuth·계정 연결은 [별도 기능](github-oauth.md)으로 구현했고, 이 문서는 공개 코드 수집·매칭을 다룬다. LLM 의미 분석은 포함하지 않는다. B의 독립 구현과 같은 저장소·커밋·개념으로 비교할 기준으로 사용한다.

## 사용 방법

1. 코드잇다에 로그인하고 개념 학습 화면의 MyCode 실험 시작을 누르거나 `/experiments/github-a`로 이동한다.
2. DB 개념과 공개 저장소 1~2개를 선택한다. 저장소는 `owner/repository` 또는 GitHub 기본 URL을 한 줄에 하나씩 입력한다.
3. 분석하기를 누르면 기본 브랜치의 커밋을 확인하고 파일을 수집한다.
4. 관련 코드, 실제 줄 번호, 구문 설명과 해당 커밋의 GitHub 원문을 확인한다.
5. 코드가 바뀌었다면 최신 코드로 재분석한다. 비교용 JSON 저장으로 결과를 내려받을 수 있다.

연결 계정이 있으면 [공개 저장소 선택](github-repositories.md)에서 저장한 목록을 사용해 분석할 수 있다. 직접 입력 방식도 유지한다.

예시 저장소는 `spring-guides/gs-accessing-data-jpa`, 개념은 엔터티(DB-01-01-02) 또는 식별자(DB-01-01-05)다.
예시의 실제 코드 구조·파일 수·응답은 저장소 변경과 GitHub 상태에 따라 달라질 수 있다.

## 수집 범위와 제한

- 공개 여부는 매 요청마다 GitHub 저장소 메타데이터로 확인한다. 비공개 저장소는 토큰 권한이 있어도 거절한다.
- 외부 요청 호스트는 api.github.com으로 고정하고 사용자 입력 URL을 직접 호출하지 않는다. 리다이렉트는 따르지 않는다.
- 기본 브랜치→커밋 SHA→트리 SHA→blob 순서로 읽어 수집 도중 브랜치가 변경돼도 결과 커밋을 일치시킨다.
- 저장소별 소스 파일 최대 12개, 파일별 32KiB. SQL·스키마·repository·entity·DAO 등의 경로를 우선한다.
- sql/java/kt/js/ts/py/rb/go/cs/php/rs/xml/prisma를 대상으로 한다. 숨김 파일, yaml/properties/json/pem/key 등 비대상 확장자, 파일명에 secret/credential/password/token/privatekey가 포함된 파일, 의존성·빌드 출력·테스트·바이너리는 제외한다.
- 심볼릭 링크와 서브모듈은 따라가지 않는다. UTF-8로 읽을 수 없는 파일은 제외한다.
- GitHub의 재귀 트리가 잘렸거나 파일 수·크기 제한이 적용되면 partial로 표시한다. 읽은 파일이 없어도 이를 숨기지 않는다.
- 외부 호출 사이에 30초 예산을 확인하며 개별 HTTP 호출 타임아웃은 5초다. 동시 분석은 서버 전체 2개로 제한한다.
- 코드 응답은 최대 8MiB를 읽고 JSON을 해석한다. 비정상 응답과 외부 오류는 원문 대신 제한된 안내로 반환한다.

## 분석과 설명

30개 개념 코드에 대응하는 정규식 규칙으로 줄 단위 단서를 찾는다. 문법 파서나 실행 결과 검증이 아니다.
시작 주석 줄을 제외하지만 인라인 주석·문자열·같은 이름의 다른 언어 구문 때문에 오탐이 있을 수 있다.
여러 줄에 나뉜 표현식은 누락될 수 있고, 저장소 전체를 분석하지 않으므로 빈 결과를 코드 부재로 단정하지 않는다.

결과에는 파일당 첫 매칭 줄 전후 최대 7줄, 매칭 줄 번호, 설명, 관련 구문 수를 제공한다.
관련 구문 수는 정렬용이며 정확도 확률이 아니다. 저장소별 최대 5개 파일을 반환한다.
데이터 모델·정규화 등 업무 의미가 필요한 개념은 indirect=true와 간접 단서 안내를 표시한다.
관계 선언만으로 정규형이나 업무 모델의 적절성을 판단하지 않는다.

비밀번호·토큰·API 키 대입문, 알려진 토큰 형식, 개인 키 블록은 줄 전체를 숨기면서 줄 번호를 유지한다.
이 탐지는 모든 종류의 비밀을 보장하여 검출하지는 않는다. 현재는 외부 LLM·Embedding API로 코드를 보내지 않으며 수집한 코드도 실행하지 않는다.

## 캐시와 재분석

필터링·민감 줄 숨김 이후의 공개 코드만 서버 메모리에 최대 16개 저장소·10분 보관한다. DB나 디스크에는 저장하지 않는다.
개념을 바꿀 때 동일 수집 결과를 재사용한다. 캐시를 사용할 때도 공개 여부를 다시 확인한다.
파일 수 제한 등 결정적인 부분 결과는 재사용할 수 있지만 HTTP 실패·시간 제한으로 중단된 결과는 캐시하지 않는다.
refresh=true는 기존 수집 결과를 버리고 다시 요청한다. 서버 재시작 시 캐시는 비워진다.

## API

POST `/api/v1/experiments/github-a/analyze`, Bearer 인증 필요.

```json
{
  "conceptCode": "DB-01-01-02",
  "repositories": [{"owner":"spring-guides","name":"gs-accessing-data-jpa"}],
  "refresh": false
}
```

성공은 data 아래 conceptCode/conceptTitle/method/elapsedMillis/repositories다.
저장소별 repository/commitSha/analyzedAt/scannedFiles/eligibleFiles/partial/cached/warning/errorCode/errorMessage/matches를 제공한다.
matches의 code는 path/startLine/endLine/evidenceLine/snippet/explanation/indirect/signalCount이고 url은 커밋 고정 원문 링크다.

| 처리 | 동작 |
|---|---|
| 미인증 | 401 UNAUTHORIZED |
| 잘못된 입력·중복 저장소 | 400 INVALID_REQUEST 또는 INVALID_REPOSITORY |
| 없는 개념 | 404 CONCEPT_NOT_FOUND, 외부 호출 없음 |
| 동시 분석 초과 | 429 MYCODE_BUSY |
| 저장소 조회 실패 | 200의 해당 저장소 errorCode/errorMessage, 다른 저장소는 계속 처리 |
| 수집 도중 실패 | 읽은 파일까지 분석, partial와 warning으로 범위 표시 |
| 관련 구문 없음 | matches 빈 배열, 수집 범위와 한계를 표시 |

GitHub 오류 코드는 GITHUB_REPOSITORY_NOT_FOUND, GITHUB_LIMIT_OR_FORBIDDEN, GITHUB_REPOSITORY_MOVED,
GITHUB_UNAVAILABLE, GITHUB_RESPONSE_TOO_LARGE, GITHUB_INVALID_RESPONSE다.
공개 조건 위반은 PUBLIC_REPOSITORIES_ONLY, 분석 예산 소진은 MYCODE_TIME_LIMIT로 구분한다.
OpenAPI의 experiment-a 태그에 별도로 정의하며 최종 공동 인터페이스로 확정하지 않는다.

## 실행과 비용

추가 SQL·의존성 설치·GitHub OAuth 앱 설정 없이 실행할 수 있다.
선택적으로 서버 환경변수 GITHUB_TOKEN을 설정해 GitHub API를 인증할 수 있으며 토큰을 브라우저나 저장소에 넣지 않는다.
토큰이 없으면 GitHub 공개 API의 IP 단위 기본 한도(시간당 60회)를 사용한다.
저장소 하나의 최초 수집은 메타데이터·커밋·트리 3회 + 읽은 파일 수만큼 요청하며, 캐시 사용은 공개 확인 1회다.
LLM 호출 비용은 발생하지 않는다. 실제 배포에서는 사용자별 요청 예산과 여러 서버의 캐시 전략을 추가 검토한다.

## B와 비교할 항목

같은 저장소·커밋 SHA·개념을 사용하고 캐시 여부·수집 파일 범위도 함께 기록한다.
사람이 관련 파일·줄을 정답 후보로 표시한 뒤 다음 항목을 비교한다. 전체 코드에 대한 정확도 수치를 임의로 만들지 않는다.

| 항목 | 기록 내용 |
|---|---|
| 코드 매칭 | 사람이 확인한 관련 결과/반환 결과, 누락된 알려진 파일·줄 |
| 설명 | 근거 줄과 일치하는지, 업무 의미를 과도하게 단정하는지 |
| 응답 속도 | elapsedMillis, 캐시 여부, 분석 파일 수 |
| 비용 | GitHub 요청 수, 외부 AI 호출 여부·비용 |
| 복잡도 | 규칙 수정, 지원 언어, 운영 설정 |

GitHub 계정 연결과 복수 저장소 선택 저장을 구현했다. 2026-12-07 실제 OAuth 연결·공개 저장소 선택·범위 제한 분석·재로그인·해제를 확인했다. LLM 분석은 선택 기술이며 구현하지 않았다. B의 문제 해설 화면 연결은 후속 범위다.
공통 데이터·인증 연동 계약은 B와 합의한 뒤 최종 구현에 반영한다.

## 참고 문서

- [GitHub 공개 저장소 조회](https://docs.github.com/en/rest/repos/repos#get-a-repository)
- [Git 트리](https://docs.github.com/en/rest/git/trees#get-a-tree), [blob](https://docs.github.com/en/rest/git/blobs#get-a-blob)
- [API 요청 한도](https://docs.github.com/en/rest/using-the-rest-api/rate-limits-for-the-rest-api)
- [API 버전](https://docs.github.com/en/rest/about-the-rest-api/api-versions): 2022-11-28로 고정하며 지원 종료 전 변경을 검토한다.

## 검증 결과

2026-12-05: 기존 31개와 MyCode 18개(매칭 6개·수집 5개·HTTP 클라이언트 3개·API 통합 4개)를 합쳐 49개 테스트 통과.
프론트엔드 프로덕션 빌드·ESLint, OpenAPI 구조·내부 참조, 문서 링크 점검 통과.
자동 브라우저 조작 검증은 수행하지 않았다.

실제 GitHub·로컬 MySQL 서버·Vite 프록시를 연결해 다음을 확인했다.

- 저장소 spring-guides/gs-accessing-data-jpa, 커밋 1f837fc6dc9b08bbe84df9785859bc08e2e6b544.
- 파일 10개 수집, 엔터티 2개·식별자 2개 근거 파일 반환. 최초 분석 4,531ms.
- 다른 개념으로 분석할 때 캐시 재사용, refresh=true에서 재수집 확인.
- 검증용 로컬 회원 1개를 생성하고 종료 시 로그아웃했다. 학습 완료 기록은 생성하지 않았다.

이 결과는 위 커밋과 소수 개념의 동작 확인이며 전체 30개 개념의 매칭 정확도 평가를 의미하지 않는다.
GitHub OAuth·계정 연동과 B 비교·채택은 아직 진행하지 않았다.
