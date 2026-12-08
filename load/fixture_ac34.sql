-- AC34 부하 측정용 fixture (로컬 부하 측정 DB 전용, 예: passform_load_ac34). 운영 DB에는 넣지 않는다.
-- 제작자 5명이 배포된 폼을 하나씩 가진다(폼 5개, slug loadtest-ac34-1~5). 제출 줄은 제작자별이라 제작자를 나눈다.
-- 폼 정의는 load/fixture.sql(data/seed/forms/form_a_versions.json 버전 1의 form, 선택형 두 문항)에
-- 단답 "이름"(input_format name, profile_key name) 하나를 더한 것이다. 자동채우기가 실제 값을 돌려주게 하려는 문항이다.
-- 마감 없음, 선착순 인원 없음, consent_default. 배포 상태(OPEN, definition_version 1)를 직접 넣는다.
-- 이름·이메일은 지어낸 값이다(example.invalid).
BEGIN;

INSERT INTO users (user_id, name, email, deadline_reminder, oauth_provider, oauth_subject, created_at)
SELECT ('00000000-0000-4000-8000-0000000ac0a' || n)::uuid,
       'load-ac34 owner ' || n,
       'load-ac34-owner-' || n || '@example.invalid',
       false, 'google', 'load-ac34-owner-' || n, now()
FROM generate_series(1, 5) AS n;

CREATE TEMP TABLE load_ac34_def ON COMMIT DROP AS
SELECT $def${"title": "동아리 신입 부원 신청", "note": "신입 부원 신청 폼입니다.", "deadline": null, "settings": {"editable": false, "cancellable": false, "response_limit": null, "display": {"default_mode": "one_question"}}, "payment_link": null, "consent_template_id": "consent_default", "note_attachments": [], "sections": [{"section_id": "s1", "title": "기본 정보", "questions": [{"question_id": "q1", "template_id": null, "question_note": "학과", "question_type": "dropdown", "options": ["소프트웨어학과", "컴퓨터공학과"], "required": true, "profile_key": "department", "attachments": [], "branch_rules": []}, {"question_id": "q2", "template_id": null, "question_note": "학년", "question_type": "multiple_choice", "options": ["1학년", "2학년", "3학년", "4학년"], "required": true, "profile_key": null, "attachments": [], "branch_rules": []}, {"question_id": "q3", "template_id": null, "question_note": "이름", "question_type": "short_answer", "options": [], "required": true, "input_format": {"kind": "name"}, "profile_key": "name", "attachments": [], "branch_rules": []}]}]}$def$::jsonb AS definition;

INSERT INTO forms (form_id, owner_id, status, slug, definition_version, deadline, editable, cancellable,
                   response_limit, working_definition, ai_summary_notice, deleted_at, created_at, updated_at)
SELECT ('00000000-0000-4000-8000-0000000ac0f' || n)::uuid,
       ('00000000-0000-4000-8000-0000000ac0a' || n)::uuid,
       'OPEN', 'loadtest-ac34-' || n, 1, NULL, false, false,
       NULL, jsonb_set(d.definition, '{title}', to_jsonb('동아리 신입 부원 신청 ' || n)), NULL, NULL, now(), now()
FROM generate_series(1, 5) AS n, load_ac34_def AS d;

INSERT INTO form_versions (form_id, version, definition, created_at)
SELECT ('00000000-0000-4000-8000-0000000ac0f' || n)::uuid, 1,
       jsonb_set(d.definition, '{title}', to_jsonb('동아리 신입 부원 신청 ' || n)), now()
FROM generate_series(1, 5) AS n, load_ac34_def AS d;

COMMIT;
