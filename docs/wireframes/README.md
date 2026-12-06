# 개발자 A 화면 와이어프레임

TXT 18장 3단계의 A 화면 설계를 현재 구현과 대조해 SVG로 정리했다. 모바일 375px 기준의 구조 도면이며 Figma에 가져와 편집할 수 있다. Figma 외부 파일 등록·공유는 아직 수행하지 않았다. 공동 색상·글꼴·하단 내비게이션·대표 캐릭터는 이 도면으로 확정하지 않는다.

| 화면 | 와이어프레임 | 주요 API와 처리 |
|---|---|---|
| 로그인 | [login.svg](login.svg) | 로그인·세션 갱신, 오류와 요청 제한, GitHub 승인 시작 |
| 회원가입 | [signup.svg](signup.svg) | 회원 생성, 이메일·닉네임·비밀번호 검증, 성공 후 로그인 |
| 개념맵 | [concept-map.svg](concept-map.svg) | 과목·개념맵·본인 설정 조회, 검색·완료 필터 |
| 개념 학습 | [concept-learning.svg](concept-learning.svg) | 개념 상세·멱등 완료, 현재 개념 MyCode 이동 |
| 통계 | [statistics.svg](statistics.svg) | 본인 개념 통계·기본 조회 기간, 한국 날짜 집계 |
| 설정 | [settings.svg](settings.svg) | 회원·비밀번호·이메일·GitHub·학습 기본값, PWA 설치·업데이트 |

인증된 A 화면은 로그인 복원 중 상태를 먼저 표시하고, 복원 실패 시 로그인으로 이동한다. 개념·통계는 로딩/빈 결과/오류/재시도를 구분한다. 이메일 링크 화면은 fragment를 메모리로 옮겨 주소에서 제거하고 확인 버튼을 누르기 전에는 소비하지 않는다. 해당 보조 화면은 [이메일 명세](../account-mail.md)를 따른다.

도면 재생성: 저장소 루트에서 `node scripts/generate-wireframes.mjs`. 원본 SVG는 벡터 파일로 보관하며 소스 스냅샷에 포함한다.
