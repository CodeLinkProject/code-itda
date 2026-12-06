import { mkdir, writeFile } from 'node:fs/promises'

const output = new URL('../docs/wireframes/', import.meta.url)
await mkdir(output, { recursive: true })
const escape = value => value.replaceAll('&', '&amp;').replaceAll('<', '&lt;').replaceAll('>', '&gt;').replaceAll('"', '&quot;')
const screens = [
  ['login', '로그인', '/login', [['이메일', '이메일 입력'], ['비밀번호', '숨김 입력 · 보기 버튼'], ['로그인', '오류·요청 제한·대기 시간 안내'], ['비밀번호 찾기', '/forgot-password 이동'], ['GitHub 로그인', 'OAuth 준비 상태 · 승인 이동'], ['회원가입', '/signup 이동']]],
  ['signup', '회원가입', '/signup', [['닉네임', '1~30자 · 앞뒤 공백 제거'], ['이메일', '이메일 형식 · 중복 확인'], ['비밀번호', '영문·숫자·기호 10~64자'], ['비밀번호 확인', '불일치 안내'], ['회원가입', '처리 중 중복 제출 방지'], ['가입 완료', '로그인 화면으로 이동']]],
  ['concept-map', '개념맵', '/concepts', [['과목 선택', '데이터베이스'], ['누적 학습 진행률', '완료 개념 수 / 전체 30개'], ['개념 검색', '개념명 · 공통 코드'], ['보기 필터', '전체 / 미학습 / 완료 · 계정 기본값'], ['영역 → 단원 → 개념 카드', '2영역 · 5단원 · 30개 공통 코드'], ['상세 이동', '완료 상태 · 요약 표시']]],
  ['concept-learning', '개념 학습', '/concepts/:conceptId', [['학습 경로와 개념 제목', '과목 / 영역 / 단원 · 공통 코드'], ['개념 이해하기', '개념 설명 본문'], ['예시로 살펴보기', '가로 스크롤 SQL 코드 블록'], ['DBMS별 차이와 주의사항', 'MySQL 기준 · 다른 DBMS 구분'], ['학습 완료', '최초 완료 시각 보존 · 중복 방지'], ['MyCode A 실험', '현재 개념을 선택한 분석 화면으로 이동']]],
  ['statistics', '학습 통계', '/statistics', [['과목 · 조회 기간', '최근 30 / 90 / 365일 · 계정 기본값'], ['전체 진행률', '전체 / 완료 / 미완료 개념 수'], ['개념 학습 잔디', '한국 날짜별 최초 완료 수'], ['활동 요약과 날짜별 기록', '학습한 날 · 학습하지 않은 날'], ['영역·단원별 진행률', '완료 개념 수와 비율'], ['B 통합 범위', '정답률·취약 개념·복습 통계는 대기']]],
  ['settings', '설정', '/settings', [['계정 정보 · 닉네임', '이메일 / 가입일 · 닉네임 수정'], ['비밀번호 변경', '현재 비밀번호 · 변경 후 전체 로그아웃'], ['학습 화면 기본값', '개념맵 필터 · 통계 기간 저장'], ['이메일 인증', '인증 상태 · 링크 요청 · 새로고침'], ['GitHub 연결', '상태 / 명시적 연결 / 비밀번호 확인 해제'], ['앱 설치와 업데이트', '설치 안내 · 새 버전 명시적 적용']]],
]
for (const [name, title, route, blocks] of screens) {
  const height = 900
  const header = name === 'login' || name === 'signup' ? '코드잇다. · 계정 메뉴' : '코드잇다. · A 화면 상단 메뉴'
  const rects = blocks.map(([label, detail], i) => {
    const y = 174 + i * 102
    return `<g><rect x="24" y="${y}" width="327" height="84" rx="10" fill="#fff" stroke="#94a3b8"/><text x="40" y="${y + 29}" font-size="14" font-weight="700">${escape(label)}</text><text x="40" y="${y + 55}" font-size="11" fill="#475569">${escape(detail)}</text></g>`
  }).join('')
  const svg = `<svg xmlns="http://www.w3.org/2000/svg" width="375" height="${height}" viewBox="0 0 375 ${height}" role="img" aria-labelledby="title desc"><title id="title">${title} 모바일 와이어프레임</title><desc id="desc">현재 A 구현을 기준으로 한 화면 구조. 공통 하단 내비게이션은 팀 합의 대기.</desc><rect width="375" height="${height}" fill="#f8fafc"/><g font-family="system-ui, sans-serif" fill="#0f172a"><rect x="0" y="0" width="375" height="60" fill="#e2e8f0"/><text x="24" y="36" font-size="14" font-weight="700">${escape(header)}</text><text x="24" y="106" font-size="25" font-weight="700">${title}</text><text x="24" y="134" font-size="12" fill="#475569">${escape(route)}</text>${rects}<text x="24" y="831" font-size="11" fill="#475569">로딩 · 빈 결과 · 오류 · 재시도 상태를 별도 처리</text><text x="24" y="855" font-size="11" fill="#475569">공통 색·글꼴·하단 내비게이션은 공동 확정 대기</text></g></svg>`
  await writeFile(new URL(name + '.svg', output), svg)
}
console.log('wireframes=6; format=SVG; width=375')
