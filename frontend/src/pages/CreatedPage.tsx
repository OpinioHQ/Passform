import React from 'react';
import { googleLoginUrl } from '../api/client';
import { formatKst } from '../builder/deadline';
import { ShareQr } from '../builder/ShareQr';
import { statusLabel } from '../builder/messages';
import { Badge, Button, Heading, Icon, Panel } from '../components/UI';
import { displayTitle } from '../formTitle';
import { TrialShareNote, TrialTryLink } from '../trial/TrialShare';
import { trialLimitMessage } from '../trial/trialLimit';
import { createdOrders, viewCreated, type CreatedOrder } from '../inbox/createdView';
import { shownCount, useShowMore } from '../inbox/listTools';
import type { CreatorFormSummary, StorageUsage } from '../types/api';
import { type CleanupKind, FormCleanupActions } from './FormCleanupActions';

export type CreatedFormsLoad = 'loading' | 'failed' | 'ready' | 'login';

/** 한도가 500,000,000바이트라 화면도 1MB를 1,000,000바이트로 쓴다. */
const megabytes = (bytes: number) => `${Math.round(bytes / 100_000) / 10}MB`;

function StorageMeter({ usage }: { usage: StorageUsage }) {
  const percent = Math.min(100, Math.round((usage.used_bytes / usage.limit_bytes) * 100));
  return (
    <Panel className="storage-meter">
      <div className="storage-meter-text">
        <strong>저장 공간</strong>
        <span>
          {megabytes(usage.used_bytes)} / {megabytes(usage.limit_bytes)} 사용 중
        </span>
      </div>
      <div className="track" aria-hidden="true">
        <div style={{ width: `${percent}%` }} />
      </div>
    </Panel>
  );
}

/** 응답 탐색(E8 #46)은 결과 화면 상단 버튼으로 들어간다. */
export function CreatedPage({
  forms,
  load,
  onCreate,
  onEdit,
  onResults,
  storage,
  loadQr,
  onCopy,
  onCleaned,
}: {
  forms: CreatorFormSummary[];
  load: CreatedFormsLoad;
  /** 못 읽었으면 `null`이고 칸을 보이지 않는다. 폼 목록은 그대로 쓴다. */
  storage?: StorageUsage | null;
  onCreate: () => void;
  onEdit: (formId: string) => void;
  onResults: (formId: string) => void;
  /** 공유 링크가 있는 폼의 QR PNG(AC10). 없으면 QR 버튼을 보이지 않는다. */
  loadQr?: (formId: string) => Promise<Blob>;
  /** 폼 복사(AC40). 성공하면 부른 쪽이 새 초안 빌더로 이동한다. 실패하면 reject한다. */
  onCopy?: (formId: string) => Promise<void>;
  /** 정리 작업이 성공한 뒤 부른다. 서버에 연결된 화면만 넘겨서 없으면 정리 버튼을 보이지 않는다. */
  onCleaned?: (formId: string, kind: CleanupKind) => void;
}) {
  const now = Date.now();
  const [order, setOrder] = React.useState<CreatedOrder>('recent');
  const [filter, setFilter] = React.useState('');
  const [limit, more] = useShowMore(`${order}\n${filter}`);
  const shown = viewCreated(forms, order, filter, now);
  const count = shownCount(limit, shown.length);
  const [qrFor, setQrFor] = React.useState<string | null>(null);
  const [copying, setCopying] = React.useState<string | null>(null);
  const [copyFailed, setCopyFailed] = React.useState<{ formId: string; message: string } | null>(
    null,
  );
  async function copy(formId: string) {
    if (!onCopy) return;
    setCopying(formId);
    setCopyFailed(null);
    try {
      await onCopy(formId);
    } catch (error: unknown) {
      const message = trialLimitMessage(error) ?? '복제하지 못했어요. 잠시 뒤 다시 시도해 주세요.';
      setCopyFailed({ formId, message });
    } finally {
      setCopying(null);
    }
  }
  // ShareQr는 load가 바뀔 때만 다시 받는다. 열린 카드 하나의 함수만 만든다.
  const loadOpenQr = React.useCallback(
    () => (qrFor && loadQr ? loadQr(qrFor) : Promise.reject(new Error('QR 없음'))),
    [qrFor, loadQr],
  );
  return (
    <div className="page-shell">
      <Heading
        eyebrow="제작자 워크스페이스 / 내가 만든 폼"
        title="내가 만든 폼"
        desc="폼을 만들고 배포한 뒤, 모인 답변을 살펴보세요."
        action={
          load !== 'login' && (
            <Button onClick={onCreate}>
              <Icon name="plus" size={16} /> 새 폼 만들기
            </Button>
          )
        }
      />
      {load === 'login' && (
        <Panel className="login-prompt">
          <p className="muted">로그인하면 내가 만든 폼을 볼 수 있어요.</p>
          <a className="btn btn-primary" href={googleLoginUrl}>
            Google로 로그인
          </a>
        </Panel>
      )}
      {storage && <StorageMeter usage={storage} />}
      {load === 'loading' && <p className="muted">목록을 불러오는 중이에요.</p>}
      {load === 'failed' && (
        <p className="error" role="alert">
          목록을 불러오지 못했어요. 잠시 뒤 다시 시도해 주세요.
        </p>
      )}
      {load === 'ready' && forms.length === 0 && (
        <p className="muted">아직 만든 폼이 없어요. 새 폼을 만들어 보세요.</p>
      )}
      {load === 'ready' && forms.length > 0 && (
        <div className="list-tools">
          <label className="search-inline">
            <Icon name="search" size={16} />
            <input
              aria-label="폼 검색"
              placeholder="폼 이름 검색"
              value={filter}
              onChange={(e) => setFilter(e.target.value)}
            />
          </label>
          <select
            aria-label="정렬"
            value={order}
            onChange={(e) => setOrder(e.target.value as CreatedOrder)}
          >
            {createdOrders.map(([key, label]) => (
              <option key={key} value={key}>
                {label}
              </option>
            ))}
          </select>
        </div>
      )}
      {load === 'ready' && forms.length > 0 && shown.length === 0 && (
        <p className="muted">여기에 해당하는 폼이 없어요.</p>
      )}
      <div className="creator-grid">
        {shown.slice(0, count).map((form) => {
          const label = statusLabel(form.status, form.deadline, now);
          const name = displayTitle(form.title.trim());
          const showingQr = qrFor === form.form_id;
          return (
            <Panel className="creator-card" key={form.form_id}>
              <div className="creator-title">
                <Badge
                  tone={label === '배포 중' ? 'green' : label === '마감' ? 'amber' : 'neutral'}
                >
                  {label}
                </Badge>
                <h2>{displayTitle(form.title.trim())}</h2>
              </div>
              <div className="creator-metrics">
                <div>
                  <small>전체 응답</small>
                  <strong>{form.response_count}</strong>
                </div>
                <div>
                  <small>마감</small>
                  <strong>{form.deadline ? formatKst(form.deadline) : '없음'}</strong>
                </div>
              </div>
              {form.share_url && (
                <p className="small muted builder-share-url">
                  공유 링크: <a href={form.share_url}>{form.share_url}</a>
                  {loadQr && (
                    // 공유 링크가 있을 때만 링크 오른쪽에 둔다(사람 결정). 이동이 아니라 펼치기라 button이다.
                    <button
                      type="button"
                      className="text-button"
                      aria-label={`${name} QR ${showingQr ? '닫기' : '보기'}`}
                      aria-expanded={showingQr}
                      onClick={() => setQrFor(showingQr ? null : form.form_id)}
                    >
                      {showingQr ? 'QR 닫기' : 'QR 보기'}
                    </button>
                  )}
                </p>
              )}
              {!form.share_url && <TrialShareNote open={label === '배포 중'} />}
              <div className="button-row">
                <button
                  type="button"
                  className="btn btn-secondary"
                  aria-label={`${displayTitle(form.title.trim())} 편집`}
                  onClick={() => onEdit(form.form_id)}
                >
                  <Icon name="edit" size={16} /> 폼 편집
                </button>
                {onCopy && (
                  <button
                    type="button"
                    className="btn btn-secondary"
                    aria-label={`${name} 복제`}
                    disabled={copying !== null}
                    onClick={() => void copy(form.form_id)}
                  >
                    {copying === form.form_id ? '복제 중…' : '복제'}
                  </button>
                )}
                {!form.share_url && (
                  <TrialTryLink formId={form.form_id} open={label === '배포 중'} name={name} />
                )}
                <button
                  type="button"
                  className="btn btn-primary"
                  aria-label={`${displayTitle(form.title.trim())} 결과`}
                  onClick={() => onResults(form.form_id)}
                >
                  결과 보기 <Icon name="arrow" size={16} />
                </button>
              </div>
              {copyFailed?.formId === form.form_id && (
                <p className="error" role="alert">
                  {copyFailed.message}
                </p>
              )}
              {showingQr && <ShareQr load={loadOpenQr} label={name} />}
              {onCleaned && (
                <FormCleanupActions
                  formId={form.form_id}
                  name={name}
                  responseCount={form.response_count}
                  onCleaned={(kind) => onCleaned(form.form_id, kind)}
                />
              )}
            </Panel>
          );
        })}
        {/* 새 폼 상자: 가상 데이터 화면(demo/DemoCreatedPage.tsx)과 같은 모양이다(사람 결정). */}
        {load === 'ready' && (
          <Panel className="creator-card dashed-card">
            <div className="create-icon">
              <Icon name="plus" size={26} />
            </div>
            <h2>새로운 폼을 만들어보세요</h2>
            <p className="muted">기본 편집 화면에서 문항을 구성할 수 있어요.</p>
            <Button variant="secondary" onClick={onCreate}>
              폼 제작 시작
            </Button>
          </Panel>
        )}
      </div>
      {count < shown.length && (
        <div className="list-more">
          <Button variant="secondary" onClick={() => more(count)}>
            더 보기
          </Button>
        </div>
      )}
    </div>
  );
}
