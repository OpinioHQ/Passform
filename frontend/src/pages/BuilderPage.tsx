import React from 'react';
import { api } from '../api/client';
import { AttachmentEditor } from '../builder/AttachmentEditor';
import { BranchFlowView } from '../builder/BranchFlowView';
import { branchPublishProblems } from '../builder/branchRules';
import { FormSettingsPanel } from '../builder/FormSettingsPanel';
import {
  addQuestion,
  addSection,
  duplicateQuestion,
  duplicateSection,
  moveQuestion,
  moveSection,
  publishProblems,
  removeQuestion,
  removeSection,
  replaceQuestion,
  saveProblems,
  toDefinition,
  toPreviewForm,
  updateSectionTitle,
  withAttachments,
} from '../builder/formDefinition';
import { friendlyError, statusLabel } from '../builder/messages';
import { QuestionEditor, RowButton } from '../builder/QuestionEditor';
import { ShareQr } from '../builder/ShareQr';
import { useCreatorAutosave, useLeaveWarning } from '../builder/creatorAutosave';
import { Badge, Button, Heading, Icon, Panel } from '../components/UI';
import { displayTitle } from '../formTitle';
import { TrialShare } from '../trial/TrialShare';
import { useTrialAccount } from '../trial/trialAccount';
import type {
  Attachment,
  ConsentTemplate,
  CreatorFormDefinition,
  FormDefinition,
  FormStateView,
  FormStatus,
} from '../types/api';
import { ResponsePage } from './ResponsePage';

type Pending = '' | 'save' | 'publish' | 'status';

const PENDING_TEXT: Record<Exclude<Pending, ''>, string> = {
  save: '저장 중…',
  publish: '배포 중…',
  status: '상태를 바꾸는 중…',
};

const STATUS_TONE: Record<FormStatus, 'neutral' | 'green' | 'amber'> = {
  draft: 'neutral',
  open: 'green',
  closed: 'amber',
};

export function BuilderPage({
  formId,
  initial,
  templates,
  onResults,
}: {
  formId: string;
  initial: CreatorFormDefinition;
  templates: ConsentTemplate[] | null;
  /** 배포된 폼(응답 받는 중·마감)에서 결과 대시보드로 간다(E8 #46). */
  onResults?: () => void;
}) {
  const [definition, setDefinition] = React.useState<FormDefinition>(() => toDefinition(initial));
  const [formState, setFormState] = React.useState<FormStateView>({
    status: initial.status,
    share_url: initial.share_url,
    definition_version: initial.definition_version,
  });
  const [dirty, setDirty] = React.useState(false);
  const [pending, setPending] = React.useState<Pending>('');
  const [outcome, setOutcome] = React.useState('');
  const [failure, setFailure] = React.useState('');
  const [problems, setProblems] = React.useState<string[]>([]);
  const [copyNote, setCopyNote] = React.useState('');
  const [previewing, setPreviewing] = React.useState(false);
  const [showingFlow, setShowingFlow] = React.useState(false);
  const [showingQr, setShowingQr] = React.useState(false);
  const loadQr = React.useCallback(() => api.formQr(formId), [formId]);
  // 체험 계정은 첨부·응답자 파일을 쓰지 못한다(SPEC 4절, AC96). 서버도 거절한다.
  const trialAccount = useTrialAccount();
  // 분기 흐름은 저장된 정의로 만든다(SPEC 135행). 문구를 보이려고 같은 때 저장된 정의도 읽는다.
  const loadFlow = React.useCallback(
    () =>
      Promise.all([api.branchGraph(formId), api.formDefinition(formId)]).then(([graph, saved]) => ({
        graph,
        definition: toDefinition(saved),
      })),
    [formId],
  );

  const { status, share_url: shareUrl, definition_version: version } = formState;
  const busy = pending !== '';
  const messagesRef = React.useRef<HTMLDivElement>(null);
  const pageRef = React.useRef<HTMLDivElement>(null);

  // draft만 자동 저장한다(SPEC 163행, AC84). open·closed는 지금처럼 명시적으로 저장한다.
  const autosaveRequest = React.useCallback(
    (def: FormDefinition) => api.updateForm(formId, def),
    [formId],
  );
  const markSaved = React.useCallback(() => setDirty(false), []);
  const autosave = useCreatorAutosave(autosaveRequest, markSaved);
  const { schedule } = autosave;
  React.useEffect(() => {
    if (status === 'draft' && dirty) schedule(definition);
  }, [status, dirty, definition, schedule]);
  // 저장이 끝나지 않았거나 실패한 편집이 있으면 나갈 때 경고한다.
  useLeaveWarning(
    status === 'draft' && dirty,
    pageRef,
    '저장되지 않은 변경이 있어요. 이 화면을 나갈까요?',
  );

  // 아래쪽 버튼을 눌러도 결과와 문제 목록(맨 위)이 보이게 한다. 이미 보이면 움직이지 않는다.
  React.useEffect(() => {
    if (outcome || failure || problems.length > 0) {
      messagesRef.current?.scrollIntoView?.({ block: 'nearest' });
    }
  }, [outcome, failure, problems]);

  function edit(change: (def: FormDefinition) => FormDefinition) {
    setDefinition(change);
    setDirty(true);
    setOutcome('');
    setFailure('');
    setProblems([]);
  }

  async function send(
    kind: Exclude<Pending, ''>,
    body: Partial<FormDefinition> & { status?: FormStatus },
    describe: (view: FormStateView) => string,
    failureText: string,
  ) {
    setPending(kind);
    setOutcome('');
    setFailure('');
    setProblems([]);
    // 기다리는 자동 저장을 버리고 보낸 것이 끝나길 기다린다. 이 요청이 현재 편집 전체를 보내므로 겹치지 않게만 한다.
    await autosave.cancel();
    try {
      const view = await api.updateForm(formId, body);
      setFormState(view);
      if (kind !== 'status') setDirty(false);
      setOutcome(describe(view));
    } catch (error) {
      setFailure(`${failureText} ${friendlyError(error)}`);
    } finally {
      setPending('');
    }
  }

  function save() {
    const found = saveProblems(definition);
    if (found.length > 0) {
      setOutcome('');
      setFailure('');
      setProblems(found);
      return;
    }
    void send(
      'save',
      definition,
      (view) =>
        view.definition_version !== version
          ? `저장됨 · 폼 버전 ${view.definition_version}이 되었어요.`
          : '저장됨',
      '저장하지 못했어요. 지금 편집 내용은 아직 저장되지 않았어요.',
    );
  }

  function publish() {
    const found = publishProblems(definition);
    if (found.length > 0) {
      setOutcome('');
      setFailure('');
      setProblems(found);
      return;
    }
    void send(
      'publish',
      { ...definition, status: 'open' },
      (view) => `배포했어요 · 폼 버전 ${view.definition_version}`,
      '배포하지 못했어요. 초안은 그대로예요.',
    );
  }

  /** 상태만 바꾼다. 저장하지 않은 편집 내용은 함께 보내지 않고 화면에 남긴다. */
  function changeStatus(next: 'open' | 'closed') {
    void send(
      'status',
      { status: next },
      () => (next === 'closed' ? '응답 받기를 껐어요.' : '다시 열었어요.'),
      '상태를 바꾸지 못했어요.',
    );
  }

  /**
   * 첨부 API는 서버에 바로 반영되므로 "저장하지 않은 변경"으로 치지 않는다.
   * 배포된 폼이면 서버가 새 버전을 만들었을 수 있어 표시할 버전 번호를 다시 읽는다. 못 읽어도 첨부는 이미 성공했다.
   * 업로드 중에 배포될 수 있으므로 시작 때의 상태로 건너뛰지 않고 항상 읽는다.
   */
  function attachmentsChanged(
    questionId: string | null,
    change: (files: Attachment[]) => Attachment[],
  ) {
    setDefinition((d) => withAttachments(d, questionId, change));
    api
      .formDefinition(formId)
      .then((latest) =>
        setFormState((state) => ({ ...state, definition_version: latest.definition_version })),
      )
      .catch(() => undefined);
  }

  async function copyShareUrl() {
    try {
      await navigator.clipboard.writeText(shareUrl ?? '');
      setCopyNote('복사했어요.');
    } catch {
      setCopyNote('복사하지 못했어요. 주소를 직접 복사해 주세요.');
    }
  }

  /** 분기·시작 방식에 문제가 있으면 서버가 허용하지 않을 경로를 보여 주게 되므로 미리보기를 열지 않는다(사람 결정). */
  function openPreview() {
    const found = branchPublishProblems(definition);
    if (found.length > 0) {
      setOutcome('');
      setFailure('');
      setProblems(['미리보기 전에 분기 설정을 고쳐 주세요.', ...found]);
      return;
    }
    setPreviewing(true);
  }

  /**
   * 맨 위와 맨 아래에 같은 작업 버튼을 둔다(사람 요청). 아래쪽은 화면 글자는 같고, 화면 읽기 프로그램이
   * 위쪽과 구분하도록 이름에 "(아래)"를 붙인다.
   */
  function actions(placement: 'top' | 'bottom') {
    // 공통 Button은 이름을 따로 받지 않아 같은 클래스의 버튼을 쓴다.
    const action = (text: string, onClick: () => void, primary = false, blocked = false) => (
      <button
        type="button"
        className={`btn btn-${primary ? 'primary' : 'secondary'}`}
        onClick={onClick}
        disabled={busy || blocked}
        aria-label={placement === 'bottom' ? `${text} (아래)` : undefined}
      >
        {text}
      </button>
    );
    // 저장하지 않은 편집이 있으면 결과로 가지 않게 막는다(나가면 편집이 사라진다). 저장하면 다시 열린다.
    const showResults = status !== 'draft' && onResults;
    const row = (
      <div className="button-row">
        {action('미리보기', openPreview)}
        {action(status === 'draft' ? '초안 저장' : '변경 저장', save)}
        {status === 'draft' && action('배포', publish, true)}
        {status === 'open' && action('응답 받기 끄기', () => changeStatus('closed'))}
        {status === 'closed' && action('다시 열기', () => changeStatus('open'), true)}
        {showResults && action('결과 보기', onResults, true, dirty)}
      </div>
    );
    const hint = showResults && dirty && (
      <p className="muted small builder-results-hint">변경을 저장한 뒤 결과를 볼 수 있어요.</p>
    );
    // 위쪽은 제목 줄의 한 칸이라 묶고, 아래쪽은 오른쪽 칸 격자(.builder-add-section > .button-row)를 그대로 쓴다.
    return placement === 'top' ? (
      <div>
        {row}
        {hint}
      </div>
    ) : (
      <>
        {row}
        {hint}
      </>
    );
  }

  if (previewing) {
    const consent =
      templates?.find((t) => t.consent_template_id === definition.consent_template_id) ?? null;
    return (
      <ResponsePage
        preview
        form={{ ...toPreviewForm(definition, consent), form_id: formId }}
        onBack={() => setPreviewing(false)}
        onSubmit={() => Promise.resolve()}
        saving={false}
      />
    );
  }

  // 자동 저장 중·완료·실패를 구분한다. 실패는 "저장됨"으로 바뀌지 않는다(AC84). 기다리는 중은 기존 안내를 쓴다.
  const autosaveText =
    status !== 'draft'
      ? null
      : autosave.status === 'saving'
        ? PENDING_TEXT.save
        : autosave.status === 'saved'
          ? '저장됨'
          : autosave.status === 'failed'
            ? '저장 실패 · 지금 편집 내용은 아직 저장되지 않았어요.'
            : null;

  const questionsBefore = (sectionIndex: number) =>
    definition.sections.slice(0, sectionIndex).reduce((sum, s) => sum + s.questions.length, 0);

  return (
    <div className="page-shell builder-page" ref={pageRef}>
      <Heading
        eyebrow="제작자 워크스페이스 / 폼 편집"
        title="폼 편집"
        action={actions('top')}
      />
      <div ref={messagesRef}>
        <div className="builder-tools">
          <div className="button-row">
            <Badge tone={STATUS_TONE[status]}>
              {statusLabel(status, definition.deadline, Date.now())}
              {version !== null && ` · 폼 버전 ${version}`}
            </Badge>
            <span className="small muted" role="status">
              {busy ? (
                PENDING_TEXT[pending as Exclude<Pending, ''>]
              ) : autosaveText ? (
                <span className={autosave.status === 'failed' ? 'error' : undefined}>
                  {autosaveText}
                </span>
              ) : (
                <>
                  {outcome}
                  {dirty && !failure && (outcome ? ' · ' : '') + '저장하지 않은 변경이 있어요.'}
                </>
              )}
            </span>
            <button
              type="button"
              className="btn btn-secondary"
              aria-expanded={showingFlow}
              onClick={() => setShowingFlow((open) => !open)}
            >
              분기 흐름 보기
            </button>
          </div>
        </div>
        {failure && (
          <p className="error" role="alert">
            {failure}
          </p>
        )}
        {problems.length > 0 && (
          <div className="error" role="alert">
            {problems.map((problem) => (
              <p key={problem}>{problem}</p>
            ))}
          </div>
        )}
      </div>
      {showingFlow && <BranchFlowView load={loadFlow} onClose={() => setShowingFlow(false)} />}
      {status !== 'draft' && (
        <p className="small muted">
          변경은 저장해야 반영돼요. 응답자가 보는 내용이 바뀌면 새 폼 버전이 되고, 공유 링크는
          그대로예요.
        </p>
      )}
      {shareUrl && (
        <Panel className="builder-section builder-share">
          <label className="builder-field">
            <span>공유 링크</span>
            <input readOnly value={shareUrl} />
          </label>
          <Button variant="secondary" onClick={copyShareUrl}>
            링크 복사
          </Button>
          <button
            type="button"
            className="btn btn-secondary"
            aria-expanded={showingQr}
            onClick={() => setShowingQr((open) => !open)}
          >
            {showingQr ? 'QR 닫기' : 'QR 보기'}
          </button>
          {copyNote && <small className="muted">{copyNote}</small>}
          {showingQr && <ShareQr load={loadQr} label={displayTitle(definition.title.trim())} />}
        </Panel>
      )}
      {!shareUrl && (
        <TrialShare formId={formId} open={status === 'open'} className="builder-section" />
      )}
      <fieldset className="builder-fieldset" disabled={busy}>
        <div className="builder-main">
          <Panel className="builder-intro">
            <input
              className="builder-title"
              value={definition.title}
              aria-label="폼 제목"
              placeholder="폼 제목을 입력해 주세요"
              onChange={(e) => {
                const title = e.target.value;
                edit((d) => ({ ...d, title }));
              }}
            />
            <textarea
              aria-label="폼 설명"
              value={definition.note}
              rows={5}
              placeholder="폼 설명을 입력해 주세요"
              onChange={(e) => {
                const note = e.target.value;
                edit((d) => ({ ...d, note }));
              }}
            />
            {!trialAccount && (
              <AttachmentEditor
                formId={formId}
                questionId={null}
                label="폼 설명"
                files={definition.note_attachments}
                locked={dirty}
                onChange={(change) => attachmentsChanged(null, change)}
              />
            )}
          </Panel>
          {definition.sections.map((section, sectionIndex) => {
            const sectionId = section.section_id;
            const sectionName = `섹션 ${sectionIndex + 1}`;
            return (
              <Panel className="builder-section section-block" key={sectionId}>
                <div className="section-head">
                  <span className="overline section-head-count">
                    {`${sectionName} · 문항 ${section.questions.length}개`}
                  </span>
                  <div className="section-title">
                    <input
                      className="builder-section-title"
                      value={section.title}
                      aria-label={`${sectionName} 제목`}
                      placeholder={`${sectionName} 제목`}
                      onChange={(e) => {
                        const title = e.target.value;
                        edit((d) => updateSectionTitle(d, sectionId, title));
                      }}
                    />
                    <div className="button-row builder-actions">
                      <RowButton
                        label={`${sectionName} 위로`}
                        text="위로"
                        disabled={sectionIndex === 0}
                        onClick={() => edit((d) => moveSection(d, sectionId, -1))}
                      />
                      <RowButton
                        label={`${sectionName} 아래로`}
                        text="아래로"
                        disabled={sectionIndex === definition.sections.length - 1}
                        onClick={() => edit((d) => moveSection(d, sectionId, 1))}
                      />
                      <RowButton
                        label={`${sectionName} 복제`}
                        text="복제"
                        onClick={() => edit((d) => duplicateSection(d, sectionId))}
                      />
                      <RowButton
                        label={`${sectionName} 삭제`}
                        text="삭제"
                        onClick={() => edit((d) => removeSection(d, sectionId))}
                      />
                    </div>
                  </div>
                </div>
                {section.questions.map((question, questionIndex) => {
                  const questionId = question.question_id;
                  return (
                    <QuestionEditor
                      key={questionId}
                      definition={definition}
                      question={question}
                      number={questionsBefore(sectionIndex) + questionIndex + 1}
                      canMoveUp={questionIndex > 0}
                      canMoveDown={questionIndex < section.questions.length - 1}
                      onChange={(next) => edit((d) => replaceQuestion(d, sectionId, next))}
                      onEdit={edit}
                      onMove={(delta) => edit((d) => moveQuestion(d, sectionId, questionId, delta))}
                      onDuplicate={() => edit((d) => duplicateQuestion(d, sectionId, questionId))}
                      onRemove={() => edit((d) => removeQuestion(d, sectionId, questionId))}
                      responseFileToggle={!trialAccount}
                      attachments={
                        !trialAccount && (
                          <AttachmentEditor
                            formId={formId}
                            questionId={questionId}
                            label={`질문 ${questionsBefore(sectionIndex) + questionIndex + 1}`}
                            files={question.attachments}
                            locked={dirty}
                            onChange={(change) => attachmentsChanged(questionId, change)}
                          />
                        )
                      }
                    />
                  );
                })}
                <div className="button-row">
                  <RowButton
                    label={`${sectionName}에 문항 추가`}
                    text="문항 추가"
                    onClick={() => edit((d) => addQuestion(d, sectionId))}
                  />
                </div>
              </Panel>
            );
          })}
          <div className="button-row builder-add-section">
            <Button variant="secondary" onClick={() => edit(addSection)}>
              <Icon name="plus" size={15} /> 섹션 추가
            </Button>
          </div>
        </div>
        <div className="builder-side">
          <FormSettingsPanel
            definition={definition}
            firstPublished={version !== null}
            templates={templates}
            onChange={edit}
            share={
              shareUrl ? (
                // 위쪽 공유 링크와 같은 칸을 하나 더 둔다(사람 결정, #83). 화면 글자는 같고,
                // 화면 읽기 프로그램이 구분하도록 접근성 이름에 "(폼 설정)"을 붙인다.
                <div className="builder-share">
                  <div className="builder-field">
                    <span aria-hidden="true">공유 링크</span>
                    <input readOnly value={shareUrl} aria-label="공유 링크 (폼 설정)" />
                  </div>
                  <button
                    type="button"
                    className="btn btn-secondary"
                    onClick={copyShareUrl}
                    aria-label="링크 복사 (폼 설정)"
                  >
                    링크 복사
                  </button>
                  {copyNote && <small className="muted">{copyNote}</small>}
                </div>
              ) : (
                <TrialShare formId={formId} open={status === 'open'} />
              )
            }
          />
          <div className="builder-add-section">{actions('bottom')}</div>
        </div>
      </fieldset>
    </div>
  );
}
