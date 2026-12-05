-- 공모전 기간 한정 로그인 없는 체험(SPEC 4절, AC96). 체험 사용자(oauth_provider = 'guest')의 마지막 요청 시각이다.
-- 이 시각에서 24시간이 지나면 삭제 스케줄러가 그 사용자와 데이터를 지운다. Google 사용자는 쓰지 않아 null이다.
-- 요청마다 쓰지 않고 몇 분에 한 번만 갱신하므로 실제 마지막 요청보다 그만큼 이를 수 있다.
ALTER TABLE users ADD COLUMN last_active_at timestamptz;
CREATE INDEX ix_users_guest_last_active ON users (last_active_at) WHERE oauth_provider = 'guest';
