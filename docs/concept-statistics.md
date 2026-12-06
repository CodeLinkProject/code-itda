# 개념 학습 통계

## 범위와 집계 기준

개발자 A의 기존 개념 최초 완료 기록만 사용한다. B의 퀴즈·복습 테이블, 인터페이스와 공통 스키마는 변경하지 않는다.
한국 시간(Asia/Seoul) 기준이며, 향후 통합 활동 통계의 공동 확정 기준과는 구분한다.

- 전체·영역·단원 진행률: 완료한 개념 수 / 해당 범위의 전체 개념 수. 정수 반올림, 개념이 없으면 0%.
- 진행률은 조회 기간과 무관한 누적 값이다.
- 활동 수: 선택한 과목에서 현재 회원이 해당 날짜에 처음 완료한 개념 수.
- 학습한 날: 활동 수가 1 이상인 날. 학습하지 않은 날: 선택 기간 중 활동 수가 0인 날.
- 재열람·중복 완료는 추가 활동으로 세지 않는다. 개념을 모두 완료한 이후 재학습은 잔디에 추가되지 않는다.
- UTC 저장값을 한국 날짜로 변환한다. 시작일 00:00 포함, 종료 다음 날 00:00 미포함.
- 기록이 없는 날짜도 0으로 채운다. 새 테이블이나 SQL 적용은 필요 없다.

## API

GET `/api/v1/statistics/subjects/{subjectId}?from=2026-01-01&to=2026-01-31`

Authorization: Bearer accessToken. 회원 ID는 JWT에서만 추출한다.
날짜는 ISO 날짜(YYYY-MM-DD), 양끝 포함. 기본 종료일은 한국의 오늘, 기본 시작일은 종료일 364일 전.
최대 366일이며 역순·미래 종료일·과도한 범위는 400. 없는 과목은 404, 미인증은 401.

성공 응답은 `data`에 다음 필드를 제공한다.

| 필드 | 내용 |
|---|---|
| subjectId, subjectName | 과목 |
| timeZone, from, to | 집계 시간대와 기간 |
| progress | totalConcepts, completedConcepts, remainingConcepts, percentage |
| areas | areaId, name, progress, units(unitId, name, progress) |
| periodCompletedConcepts | 기간 내 최초 완료 수 |
| activeDays, inactiveDays | 기간 내 활동일·비활동일 수 |
| days | 날짜 오름차순 date, completedConcepts 목록 |

오류는 기존 `code/message` 형식이다. 범위 오류 코드는 `INVALID_STATISTICS_RANGE`.
과목·개념 구조는 ConceptService를 통해 조회하고, 활동 기록은 통계 전용 JPA 조회 쿼리로 회원·과목·UTC 범위를 제한한다.
Instant 매핑과 기존 Hibernate UTC 설정을 사용해 DB와 실행 환경의 기본 시간대 차이를 처리한다.

## 화면

로그인 후 `/statistics`에서 확인한다. 내 계정의 통계 버튼과 개념 학습 메뉴에서도 접근할 수 있다.
과목 선택, 최근 30/90/365일 선택, 새로고침, 전체 요약, 영역·단원별 진행률,
학습 잔디와 날짜별 기록 표를 제공한다. 기본 기간은 최근 90일.
잔디는 월요일부터 일요일 순으로 위에서 아래로 배치하며 0/1/2/3/4개 이상 색상을 구분한다.
모바일에서는 잔디 영역을 가로로 스크롤할 수 있다.

## 검증 범위

StatisticsIntegrationTests: 기록 없음, 날짜 0 채움, 한국 자정·마이크로초 경계,
회원·과목 분리, 기간과 누적 진행률 구분, 중복 완료, 기본 기간,
인증·날짜 입력·최대 범위·미래 날짜·없는 과목·빈 과목.
H2 기반 API 통합 테스트이며 실제 MySQL·브라우저 검증 결과와는 구분한다.

2026-12-05 현재 검증 결과: 전체 79개 테스트(통합 47개·단위 32개) 통과. 통계 통합 테스트는 4개다.
프론트엔드 `npm.cmd run build`, `npm.cmd run lint` 통과.
이번 변경의 실제 MySQL 및 자동 브라우저 검증은 수행하지 않았다.
