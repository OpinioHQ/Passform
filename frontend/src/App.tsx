import React from 'react';
import { Route, Routes, useNavigate } from 'react-router-dom';
import { ApiError, api, useLiveApi } from './api/client';
import { AppLayout, useNotice } from './components/AppLayout';
import { DemoDataProvider } from './demo/DemoDataContext';
import { scrollToLandingFeatures } from './landing/landingFeatures';
import { landingTargets } from './landing/landingTargets';
import { LandingPage } from './pages/LandingPage';
import { LoginPage } from './pages/LoginPage';
import { NotFoundPage } from './pages/NotFoundPage';
import {
  CreatedFormsRoute,
  EditFormRoute,
  FormExploreRoute,
  FormResponseDetailRoute,
  FormResultsRoute,
  NewFormRoute,
  NewQuickFormRoute,
  QuickFormRoute,
} from './routes/creatorRoutes';
import { paths, routePatterns } from './routes/paths';
import {
  FormResponseRoute,
  MyFormsRoute,
  MyProfileRoute,
  MyResponsesRoute,
  ResponseEditRoute,
} from './routes/respondentRoutes';
import { isTrialAccount, markTrialNotice } from './trial/trialAccount';

type TrialEntry = 'start' | 'continue' | null;

/**
 * 체험 스위치가 켜져 있으면 비로그인 방문자에게 "로그인 없이 체험"을 보인다(SPEC 4절, AC96).
 * 이미 체험 중이면 같은 버튼이 내가 만든 폼으로 간다. Google로 로그인했거나 확인하지 못하면 `null`이고 둘러보기를 그대로 둔다.
 */
function useTrialEntry(): TrialEntry {
  const [entry, setEntry] = React.useState<TrialEntry>(null);
  React.useEffect(() => {
    if (!useLiveApi) return;
    let active = true;
    api
      .trialStatus()
      .then(async (status) => {
        if (!status.enabled) return null;
        if (status.active) return 'continue' as const;
        try {
          const me = await api.me();
          return isTrialAccount(me) ? ('continue' as const) : null;
        } catch (e) {
          return e instanceof ApiError && e.status === 401 ? ('start' as const) : null;
        }
      })
      .then((next) => {
        if (active) setEntry(next);
      })
      .catch(() => undefined);
    return () => {
      active = false;
    };
  }, []);
  return entry;
}

function LandingRoute() {
  const navigate = useNavigate();
  const { setNotice } = useNotice();
  const targets = landingTargets(useLiveApi);
  const trial = useTrialEntry();
  const [starting, setStarting] = React.useState(false);
  /** 체험 사용자를 만들고 내가 만든 폼으로 간다. 로그인처럼 전체 페이지 이동이라 로그인 상태를 새로 읽는다. */
  async function startTrial() {
    if (starting) return;
    if (trial === 'continue') {
      navigate(paths.creator);
      return;
    }
    setStarting(true);
    try {
      await api.startTrial();
      markTrialNotice();
      window.location.assign(paths.creator);
    } catch (e) {
      setStarting(false);
      setNotice(
        e instanceof ApiError && e.status === 429
          ? '요청이 잠시 몰렸어요. 1분 뒤 다시 시도해 주세요.'
          : '체험을 시작하지 못했어요. 잠시 후 다시 시도해 주세요.',
      );
    }
  }
  return (
    <LandingPage
      onStart={() => navigate(paths.myForms)}
      onCreate={() => navigate(paths.newForm)}
      onTour={scrollToLandingFeatures}
      onExplore={() => navigate(targets.explore)}
      onTrial={trial ? () => void startTrial() : undefined}
    />
  );
}

export function App() {
  return (
    <DemoDataProvider>
      <Routes>
        <Route element={<AppLayout />}>
          <Route path={routePatterns.home} element={<LandingRoute />} />
          <Route path={routePatterns.login} element={<LoginPage />} />
          <Route path={routePatterns.myForms} element={<MyFormsRoute />} />
          <Route path={routePatterns.myResponses} element={<MyResponsesRoute />} />
          <Route path={routePatterns.myResponse} element={<MyResponsesRoute />} />
          <Route path={routePatterns.myResponseEdit} element={<ResponseEditRoute />} />
          <Route path={routePatterns.myProfile} element={<MyProfileRoute />} />
          <Route path={routePatterns.publicForm} element={<FormResponseRoute />} />
          <Route path={routePatterns.form} element={<FormResponseRoute />} />
          <Route path={routePatterns.creator} element={<CreatedFormsRoute />} />
          <Route path={routePatterns.newForm} element={<NewFormRoute />} />
          <Route path={routePatterns.editForm} element={<EditFormRoute />} />
          <Route path={routePatterns.newQuickForm} element={<NewQuickFormRoute />} />
          <Route path={routePatterns.quickForm} element={<QuickFormRoute />} />
          <Route path={routePatterns.formResults} element={<FormResultsRoute />} />
          <Route path={routePatterns.formResponse} element={<FormResponseDetailRoute />} />
          <Route path={routePatterns.formExplore} element={<FormExploreRoute />} />
          <Route path="*" element={<NotFoundPage />} />
        </Route>
      </Routes>
    </DemoDataProvider>
  );
}
