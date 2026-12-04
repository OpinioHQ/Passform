import { Link } from 'react-router-dom';
import { Panel } from '../components/UI';
import { paths } from '../routes/paths';
import { useTrialAccount } from './trialAccount';

/**
 * 체험 사용자의 배포 중 폼에는 공유 링크·QR이 없다(SPEC 4절, AC96, 사람 결정).
 * 그 자리에 자기 폼에 직접 응답해 보는 길과, 로그인하면 실제로 배포할 수 있다는 한 줄을 둔다.
 * 체험 계정이 아니거나 배포 중이 아니면 아무것도 그리지 않는다.
 */
export function TrialShare({
  formId,
  open,
  className,
}: {
  formId: string;
  open: boolean;
  /** 주면 그 클래스를 더한 공유 링크 패널로 감싼다(폼 편집 화면 위쪽 공유 링크 자리). */
  className?: string;
}) {
  const trial = useTrialAccount();
  if (!trial || !open) return null;
  const body = (
    <>
      <Link className="btn btn-secondary" to={paths.form(formId)}>
        응답해 보기
      </Link>
      <small className="muted">
        Google로 로그인하면 실제로 배포해 공유 링크·QR을 만들 수 있어요.
      </small>
    </>
  );
  // 위쪽은 Google 사용자의 공유 링크 패널과 같은 클래스로 간격을 맞춘다. 폼 설정 칸은 입력칸이 없어 위 간격을 따로 준다.
  if (className === undefined) return <div className="builder-share trial-share">{body}</div>;
  return <Panel className={`${className} builder-share`}>{body}</Panel>;
}

/** 내가 만든 폼 카드용: 공유 링크 줄 자리에 두는 안내 한 줄. */
export function TrialShareNote({ open }: { open: boolean }) {
  const trial = useTrialAccount();
  if (!trial || !open) return null;
  return (
    <p className="small muted builder-share-url">
      Google로 로그인하면 실제로 배포해 공유 링크·QR을 만들 수 있어요.
    </p>
  );
}

/** 내가 만든 폼 카드용: 폼 편집·복제·결과 보기와 같은 줄에 두는 버튼. */
export function TrialTryLink({
  formId,
  open,
  name,
}: {
  formId: string;
  open: boolean;
  name: string;
}) {
  const trial = useTrialAccount();
  if (!trial || !open) return null;
  return (
    <Link className="btn btn-secondary" to={paths.form(formId)} aria-label={`${name} 응답해 보기`}>
      응답해 보기
    </Link>
  );
}
