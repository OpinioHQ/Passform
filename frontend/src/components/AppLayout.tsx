import React from 'react';
import { Outlet, useLocation, useNavigate, useOutletContext } from 'react-router-dom';
import { useLiveApi } from '../api/client';
import { showsDemoValues } from '../demo/demoRoutes';
import { paths } from '../routes/paths';
import { clearTrialNotice, hasTrialNotice, useTrialAccount } from '../trial/trialAccount';
import { Header } from './Header';
import { Button } from './UI';

interface AppOutletContext {
  setNotice: (message: string) => void;
}

/** 모든 라우트가 공유하는 틀: 헤더, 가상 데이터 안내 띠, 상단 알림, 푸터. */
export function AppLayout() {
  const { pathname } = useLocation();
  const navigate = useNavigate();
  const [notice, setNotice] = React.useState('');
  // 체험을 시작하면 "닫기"를 누를 때까지 띄운다(SPEC 4절, AC96). 다른 화면으로 가거나 새로고침해도 남고,
  // 닫으면 그 탭에서 다시 띄우지 않는다. 체험 계정일 때만 보이므로 체험을 끝내면 함께 사라진다.
  const trial = useTrialAccount();
  const [trialNotice, setTrialNotice] = React.useState(() => useLiveApi && hasTrialNotice());
  function closeTrialNotice() {
    clearTrialNotice();
    setTrialNotice(false);
  }
  React.useEffect(() => {
    window.scrollTo(0, 0);
    setNotice('');
  }, [pathname]);
  const context: AppOutletContext = { setNotice };
  return (
    <div className="app">
      <Header />
      {!useLiveApi && (
        <div className="demo-ribbon">
          <span className="ribbon-dot" /> 디자인 프로토타입 · 가상 데이터 모드{' '}
          <span>— 실제 서비스 API 및 사용자 인증은 연결되지 않았습니다.</span>
        </div>
      )}
      {useLiveApi && showsDemoValues(pathname) && (
        <div className="demo-ribbon">
          <span className="ribbon-dot" /> 이 화면에는 가상 값이 남아 있습니다{' '}
          <span>— 실제 서버 값과 섞여 보일 수 있습니다.</span>
        </div>
      )}
      {trialNotice && trial && (
        <div className="top-notice" role="alert">
          체험 중이에요. 마지막으로 사용한 뒤 24시간이 지나면 만든 폼과 응답, 프로필 등 체험
          데이터가 모두 지워져요. 오른쪽 위 ‘체험 중’을 눌러 체험을 끝낼 수 있어요. 실제 개인정보는
          넣지 마세요.
          <Button variant="ghost" onClick={closeTrialNotice}>
            닫기
          </Button>
        </div>
      )}
      {notice && (
        <div className="top-notice" role="alert">
          {notice}
          <Button variant="ghost" onClick={() => setNotice('')}>
            닫기
          </Button>
        </div>
      )}
      <main>
        <Outlet context={context} />
      </main>
      <footer className="footer">
        <span>© 2026 Passform</span>
        <button onClick={() => navigate(paths.home)}>서비스 소개</button>
      </footer>
    </div>
  );
}

/** 라우트 안의 화면이 상단 알림을 띄울 때 쓴다. */
export function useNotice() {
  return useOutletContext<AppOutletContext>();
}
