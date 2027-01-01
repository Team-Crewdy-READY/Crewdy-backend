-- 개발용 가짜 데이터 (docs#166). 원본은 docs 레포의 가상데이터.md이고 모두 지어낸 것이다 (D-010).
-- 표를 모두 비우고 처음 상태로 다시 넣는다. 넣는 방법은 README에 있다.
-- 앱 이미지에는 들어가지 않는다. 운영 DB에서 실행하지 않는다.

SET NAMES utf8mb4;

START TRANSACTION;

-- example.com이 아닌 계정이 하나라도 있으면 아무것도 지우지 않고 여기서 멈춘다
CREATE TEMPORARY TABLE seed_guard (
    other_accounts INT NOT NULL,
    CONSTRAINT only_example_com_accounts CHECK (other_accounts = 0)
);
INSERT INTO seed_guard SELECT COUNT(*) FROM account WHERE email NOT LIKE '%@example.com';
DROP TEMPORARY TABLE seed_guard;

-- 가상데이터의 오늘은 2027-01-13(수)이다. 요일이 바뀌지 않게 가장 최근 수요일로 7일 단위로 옮긴다.
-- 테스트는 @seed_today를 2027-01-13로 정해 옮기지 않는다.
SET @today = COALESCE(@seed_today, DATE(UTC_TIMESTAMP() + INTERVAL 9 HOUR));
SET @shift = FLOOR(DATEDIFF(@today, '2027-01-13') / 7) * 7;

-- 비우기 ---------------------------------------------------------------------

SET FOREIGN_KEY_CHECKS = 0;
DELETE FROM account;
DELETE FROM social_account;
DELETE FROM email_code;
DELETE FROM email_send_count;
DELETE FROM learning_goal;
DELETE FROM ai_consent_log;
DELETE FROM role_change_log;
DELETE FROM account_view_log;
DELETE FROM withdrawal_log;
DELETE FROM type_group;
DELETE FROM question_type;
DELETE FROM import_file;
DELETE FROM question_group;
DELETE FROM passage;
DELETE FROM media;
DELETE FROM question;
DELETE FROM question_choice;
DELETE FROM word;
DELETE FROM word_meaning;
DELETE FROM lesson;
DELETE FROM question_edit_log;
DELETE FROM content_status_log;
DELETE FROM question_report;
DELETE FROM study_plan;
DELETE FROM weekly_result;
DELETE FROM learner_level;
DELETE FROM study_set;
DELETE FROM study_item;
DELETE FROM group_draft;
DELETE FROM answer;
DELETE FROM answer_cause;
DELETE FROM review;
DELETE FROM today_review;
DELETE FROM review_answer;
DELETE FROM early_practice;
DELETE FROM word_set;
DELETE FROM word_item;
DELETE FROM word_review;
DELETE FROM pilot_weekly_metric;
DELETE FROM ai_report;
DELETE FROM SPRING_SESSION;
DELETE FROM SPRING_SESSION_ATTRIBUTES;
SET FOREIGN_KEY_CHECKS = 1;

-- 유형, 문제, 단어 -------------------------------------------------------------

INSERT INTO type_group (id, code, name, sort_order) VALUES
  (1, 'TG01', '품사·문장 구조', 1),
  (2, 'TG02', '동사·준동사', 2),
  (3, 'TG03', '전치사·접속사', 3),
  (4, 'TG04', '어휘·표현', 4);

INSERT INTO question_type (id, part, name, type_group_id, sort_order) VALUES
  (1, 5, '품사', 1, 1),
  (2, 5, '문장 구조', 1, 2),
  (3, 5, '시제', 2, 3),
  (4, 5, '준동사', 2, 4),
  (5, 5, '전치사', 3, 5),
  (6, 5, '접속사', 3, 6),
  (7, 5, '문맥 어휘', 4, 7),
  (8, 5, '관용 표현', 4, 8);

CREATE TEMPORARY TABLE seed_question (
    id INT, type_id INT, body TEXT, answer CHAR(1), difficulty INT, explanation TEXT, translation TEXT
);
INSERT INTO seed_question VALUES
  (1, 1, 'The technician inspected the elevator ------- before reopening it to visitors.', 'B', 2, '동사 inspected를 꾸미므로 부사가 온다.',
    '기술자는 엘리베이터를 방문객에게 다시 열기 전에 꼼꼼히 점검했다.'),
  (2, 1, 'Ms. Harlow''s ------- of the new filing system saved the office two hours a day.', 'C', 3, '소유격 뒤이고 of 앞이므로 명사가 온다.',
    '할로 씨가 새 문서 정리 방식을 도입해 사무실은 하루 두 시간을 아꼈다.'),
  (3, 1, 'The revised brochure is noticeably more ------- than the previous version.', 'B', 4, 'be동사의 보어이고 more와 함께 비교급이 되므로 형용사가 온다.',
    '고친 안내 책자는 이전 판보다 눈에 띄게 유익하다.'),
  (4, 2, 'Enclosed ------- the invoice for your March order.', 'A', 3, 'Enclosed가 앞으로 나와 주어와 동사가 뒤바뀌었다. 주어 the invoice가 단수라 is를 쓴다.',
    '3월 주문의 청구서를 함께 넣었습니다.'),
  (5, 2, 'Please let us know ------- by Friday.', 'D', 3, 'know의 목적어인 간접의문문은 의문사, 주어, 동사의 순서다.',
    '의자가 몇 개 필요한지 금요일까지 알려 주세요.'),
  (6, 2, 'The director found the second proposal -------.', 'C', 4, 'find 뒤에 목적어와 목적격 보어가 온다. 보어 자리이므로 형용사를 쓴다.',
    '이사는 두 번째 제안이 설득력 있다고 생각했다.'),
  (7, 3, 'The maintenance crew ------- the air filters every six months.', 'B', 2, 'every six months는 되풀이되는 일이므로 현재 시제를 쓴다.',
    '정비팀은 여섯 달마다 공기 필터를 교체한다.'),
  (8, 3, 'The contract ------- by both companies last Thursday.', 'D', 3, '계약서는 서명을 받는 쪽이고 last Thursday가 있으므로 과거 수동태다.',
    '그 계약서는 지난 목요일에 두 회사가 서명했다.'),
  (9, 3, 'By the time the auditors arrive next week, we ------- all of the receipts.', 'A', 4, '미래의 어느 때까지 끝날 일이므로 미래완료를 쓴다.',
    '다음 주에 감사관들이 도착할 때쯤이면 우리는 영수증을 모두 정리했을 것이다.'),
  (10, 4, 'The hotel plans ------- its rooftop garden in the spring.', 'B', 3, 'plan은 to부정사를 목적어로 쓴다.',
    '그 호텔은 봄에 옥상 정원을 열 계획이다.'),
  (11, 4, 'Visitors are asked to avoid ------- photographs inside the laboratory.', 'C', 3, 'avoid는 동명사를 목적어로 쓴다.',
    '방문객은 실험실 안에서 사진 찍는 것을 삼가 주시기 바랍니다.'),
  (12, 4, 'All packages ------- before noon will be shipped the same day.', 'D', 4, '소포는 받는 대상이므로 과거분사가 뒤에서 꾸민다.',
    '정오 전에 접수된 소포는 모두 당일에 발송된다.'),
  (13, 5, 'The training session will begin ------- 9 a.m. on Monday.', 'A', 2, '시각 앞에는 at을 쓴다.',
    '교육은 월요일 오전 9시에 시작한다.'),
  (14, 5, 'Expense reports must be submitted ------- the end of the month.', 'D', 3, '그때까지 한 번 끝내는 일의 기한에는 by를 쓴다.',
    '경비 보고서는 월말까지 제출해야 한다.'),
  (15, 5, 'The outdoor concert was held as scheduled ------- the light rain.', 'B', 4, '뒤에 명사구가 오고 "~에도 불구하고"의 뜻이 맞다.',
    '가벼운 비에도 야외 공연은 예정대로 열렸다.'),
  (16, 6, '------- the printer was repaired yesterday, it is still making a loud noise.', 'C', 3, '뒤에 절이 오고 두 내용이 서로 반대되므로 Although를 쓴다.',
    '프린터를 어제 수리했지만 아직도 큰 소리가 난다.'),
  (17, 6, 'Guests may pay ------- by credit card or in cash.', 'A', 3, 'or와 짝을 이루는 말은 either다.',
    '손님은 신용카드나 현금으로 결제할 수 있다.'),
  (18, 6, 'The consultant ------- designed our website has opened her own office.', 'D', 4, '사람을 받고 designed의 주어가 되는 관계대명사는 who다.',
    '우리 웹사이트를 디자인한 컨설턴트가 자기 사무실을 열었다.'),
  (19, 7, 'Because the meeting room was too small, the team moved to a more ------- one.', 'C', 2, '방이 좁아서 옮겼으므로 "넓은"이 맞다.',
    '회의실이 너무 좁아서 팀은 더 넓은 곳으로 옮겼다.'),
  (20, 7, 'The store will ------- your money if the item arrives damaged.', 'A', 3, '돈을 돌려준다는 뜻이 맞다.',
    '물건이 파손된 채 도착하면 가게가 돈을 돌려준다.'),
  (21, 7, 'Attendance at the workshop is -------, so employees may choose whether to join.', 'D', 4, '참석할지 고를 수 있으므로 "선택인"이 맞다.',
    '워크숍 참석은 선택이므로 직원들은 참여할지 고를 수 있다.'),
  (22, 8, 'The new policy will take ------- on the first of March.', 'C', 3, 'take effect는 "시행되다"라는 뜻이다.',
    '새 방침은 3월 1일에 시행된다.'),
  (23, 8, 'Staff members must comply ------- the building''s safety rules.', 'B', 3, 'comply with는 "~을 지키다"라는 뜻이다.',
    '직원들은 건물의 안전 규칙을 지켜야 한다.'),
  (24, 8, 'The manager asked Mr. Doyle to fill ------- for her while she was on leave.', 'A', 4, 'fill in for는 "~을 대신하다"라는 뜻이다.',
    '관리자는 휴가 동안 도일 씨에게 자기 일을 대신해 달라고 부탁했다.');

INSERT INTO question (id, question_no, part, type_id, body, answer, explanation, translation, difficulty,
                      source, provider, permission_status, status, version)
SELECT id, CONCAT('FAKE-', LPAD(id, 4, '0')), 5, type_id, body, answer, explanation, translation, difficulty,
       'PARTNER', '가짜 제공처', 'ALLOWED', 'PUBLISHED', 0
FROM seed_question;
DROP TEMPORARY TABLE seed_question;

-- 함정 코드는 목록(docs#172)이 정해질 때까지 모두 UNKNOWN이다
INSERT INTO question_choice (question_id, label, body, wrong_reason, choice_trap) VALUES
  (1, 'A', 'careful', '형용사는 동사를 꾸미지 못한다', 'UNKNOWN'),
  (1, 'B', 'carefully', NULL, 'UNKNOWN'),
  (1, 'C', 'care', '목적어가 이미 있어 명사가 올 자리가 없다', 'UNKNOWN'),
  (1, 'D', 'careless', '형용사이고 뜻도 반대다', 'UNKNOWN'),
  (2, 'A', 'adopt', '동사는 소유격 뒤에 올 수 없다', 'UNKNOWN'),
  (2, 'B', 'adopted', '뒤에 꾸밀 명사가 없다', 'UNKNOWN'),
  (2, 'C', 'adoption', NULL, 'UNKNOWN'),
  (2, 'D', 'adoptive', '뒤에 꾸밀 명사가 없다', 'UNKNOWN'),
  (3, 'A', 'inform', '동사는 be동사의 보어가 될 수 없다', 'UNKNOWN'),
  (3, 'B', 'informative', NULL, 'UNKNOWN'),
  (3, 'C', 'informatively', '부사는 보어가 될 수 없다', 'UNKNOWN'),
  (3, 'D', 'information', '책자가 "더 많은 정보"인 것은 아니다', 'UNKNOWN'),
  (4, 'A', 'is', NULL, 'UNKNOWN'),
  (4, 'B', 'are', '주어 the invoice가 단수다', 'UNKNOWN'),
  (4, 'C', 'be', '조동사 없이 원형을 쓸 수 없다', 'UNKNOWN'),
  (4, 'D', 'being', '문장에 동사가 없게 된다', 'UNKNOWN'),
  (5, 'A', 'how many chairs do you need', '직접 묻는 문장의 순서다', 'UNKNOWN'),
  (5, 'B', 'you need how many chairs', '의문사가 맨 앞에 와야 한다', 'UNKNOWN'),
  (5, 'C', 'how many you need chairs', 'how many와 chairs가 떨어질 수 없다', 'UNKNOWN'),
  (5, 'D', 'how many chairs you need', NULL, 'UNKNOWN'),
  (6, 'A', 'persuade', '동사는 보어가 될 수 없다', 'UNKNOWN'),
  (6, 'B', 'persuasively', '부사는 보어가 될 수 없다', 'UNKNOWN'),
  (6, 'C', 'persuasive', NULL, 'UNKNOWN'),
  (6, 'D', 'persuasion', '제안이 "설득" 그 자체는 아니다', 'UNKNOWN'),
  (7, 'A', 'replacing', '문장에 동사가 없게 된다', 'UNKNOWN'),
  (7, 'B', 'replaces', NULL, 'UNKNOWN'),
  (7, 'C', 'to replace', '문장에 동사가 없게 된다', 'UNKNOWN'),
  (7, 'D', 'was replaced', '뒤에 목적어가 있어 수동태를 쓸 수 없다', 'UNKNOWN'),
  (8, 'A', 'signed', '계약서가 스스로 서명할 수 없다', 'UNKNOWN'),
  (8, 'B', 'has signed', '능동태이고 last Thursday와 함께 쓰지 못한다', 'UNKNOWN'),
  (8, 'C', 'is signing', '능동태이고 과거의 때와 맞지 않는다', 'UNKNOWN'),
  (8, 'D', 'was signed', NULL, 'UNKNOWN'),
  (9, 'A', 'will have sorted', NULL, 'UNKNOWN'),
  (9, 'B', 'had sorted', '과거보다 앞선 일에 쓴다', 'UNKNOWN'),
  (9, 'C', 'sorted', 'next week와 맞지 않는다', 'UNKNOWN'),
  (9, 'D', 'have been sorted', '뒤에 목적어가 있어 수동태를 쓸 수 없다', 'UNKNOWN'),
  (10, 'A', 'opening', 'plan은 동명사를 목적어로 쓰지 않는다', 'UNKNOWN'),
  (10, 'B', 'to open', NULL, 'UNKNOWN'),
  (10, 'C', 'opened', '한 문장에 동사가 둘이 된다', 'UNKNOWN'),
  (10, 'D', 'open', '한 문장에 동사가 둘이 된다', 'UNKNOWN'),
  (11, 'A', 'take', '동사 뒤에 원형이 바로 올 수 없다', 'UNKNOWN'),
  (11, 'B', 'to take', 'avoid는 to부정사를 목적어로 쓰지 않는다', 'UNKNOWN'),
  (11, 'C', 'taking', NULL, 'UNKNOWN'),
  (11, 'D', 'taken', '뒤의 photographs를 목적어로 받지 못한다', 'UNKNOWN'),
  (12, 'A', 'receive', '뒤에 will be shipped가 있어 동사가 둘이 된다', 'UNKNOWN'),
  (12, 'B', 'receiving', '소포가 무엇을 받는 것이 아니다', 'UNKNOWN'),
  (12, 'C', 'to receive', '목적어가 없고 뜻도 맞지 않는다', 'UNKNOWN'),
  (12, 'D', 'received', NULL, 'UNKNOWN'),
  (13, 'A', 'at', NULL, 'UNKNOWN'),
  (13, 'B', 'in', '월, 계절, 연도 앞에 쓴다', 'UNKNOWN'),
  (13, 'C', 'on', '날짜와 요일 앞에 쓴다', 'UNKNOWN'),
  (13, 'D', 'of', '때를 나타내지 않는다', 'UNKNOWN'),
  (14, 'A', 'until', '그때까지 계속되는 일에 쓴다', 'UNKNOWN'),
  (14, 'B', 'among', '셋 이상의 사람이나 사물 사이에 쓴다', 'UNKNOWN'),
  (14, 'C', 'along', '길이나 선을 따라 움직일 때 쓴다', 'UNKNOWN'),
  (14, 'D', 'by', NULL, 'UNKNOWN'),
  (15, 'A', 'although', '접속사라서 뒤에 절이 와야 한다', 'UNKNOWN'),
  (15, 'B', 'despite', NULL, 'UNKNOWN'),
  (15, 'C', 'because', '접속사라서 뒤에 절이 와야 한다', 'UNKNOWN'),
  (15, 'D', 'toward', '방향을 나타내어 뜻이 맞지 않는다', 'UNKNOWN'),
  (16, 'A', 'Despite', '전치사라서 뒤에 절이 올 수 없다', 'UNKNOWN'),
  (16, 'B', 'Therefore', '부사라서 두 절을 잇지 못한다', 'UNKNOWN'),
  (16, 'C', 'Although', NULL, 'UNKNOWN'),
  (16, 'D', 'During', '전치사라서 뒤에 절이 올 수 없다', 'UNKNOWN'),
  (17, 'A', 'either', NULL, 'UNKNOWN'),
  (17, 'B', 'both', 'and와 짝을 이룬다', 'UNKNOWN'),
  (17, 'C', 'neither', 'nor와 짝을 이룬다', 'UNKNOWN'),
  (17, 'D', 'yet', '짝을 이루는 말이 아니다', 'UNKNOWN'),
  (18, 'A', 'whose', '뒤에 명사가 와야 한다', 'UNKNOWN'),
  (18, 'B', 'whom', '목적어 자리에 쓴다', 'UNKNOWN'),
  (18, 'C', 'which', '사물을 받을 때 쓴다', 'UNKNOWN'),
  (18, 'D', 'who', NULL, 'UNKNOWN'),
  (19, 'A', 'punctual', '"시간을 지키는"은 방에 쓰지 않는다', 'UNKNOWN'),
  (19, 'B', 'fluent', '"유창한"은 방에 쓰지 않는다', 'UNKNOWN'),
  (19, 'C', 'spacious', NULL, 'UNKNOWN'),
  (19, 'D', 'annual', '"해마다의"라는 뜻이라 맞지 않는다', 'UNKNOWN'),
  (20, 'A', 'refund', NULL, 'UNKNOWN'),
  (20, 'B', 'remind', '"다시 알려 주다"라는 뜻이다', 'UNKNOWN'),
  (20, 'C', 'resign', '"사임하다"라는 뜻이다', 'UNKNOWN'),
  (20, 'D', 'recruit', '"모집하다"라는 뜻이다', 'UNKNOWN'),
  (21, 'A', 'fragile', '"깨지기 쉬운"이라는 뜻이다', 'UNKNOWN'),
  (21, 'B', 'mandatory', '"의무인"이라는 뜻이라 뒤의 내용과 반대다', 'UNKNOWN'),
  (21, 'C', 'overdue', '"기한이 지난"이라는 뜻이다', 'UNKNOWN'),
  (21, 'D', 'optional', NULL, 'UNKNOWN'),
  (22, 'A', 'affect', '동사이고 effect와 모양만 비슷하다', 'UNKNOWN'),
  (22, 'B', 'part', 'take part는 "참여하다"라서 방침에 쓰지 않는다', 'UNKNOWN'),
  (22, 'C', 'effect', NULL, 'UNKNOWN'),
  (22, 'D', 'care', 'take care는 "돌보다"라서 방침에 쓰지 않는다', 'UNKNOWN'),
  (23, 'A', 'to', 'comply는 to와 함께 쓰지 않는다', 'UNKNOWN'),
  (23, 'B', 'with', NULL, 'UNKNOWN'),
  (23, 'C', 'for', 'comply는 for와 함께 쓰지 않는다', 'UNKNOWN'),
  (23, 'D', 'at', 'comply는 at과 함께 쓰지 않는다', 'UNKNOWN'),
  (24, 'A', 'in', NULL, 'UNKNOWN'),
  (24, 'B', 'out', 'fill out은 "서식을 채우다"라는 뜻이다', 'UNKNOWN'),
  (24, 'C', 'up', 'fill up은 "가득 채우다"라는 뜻이다', 'UNKNOWN'),
  (24, 'D', 'over', 'fill over라는 표현은 쓰지 않는다', 'UNKNOWN');

INSERT INTO word (id, word, provider, permission_status, status) VALUES
  (1, 'invoice', '가짜 제공처', 'ALLOWED', 'PUBLISHED'),
  (2, 'deadline', '가짜 제공처', 'ALLOWED', 'PUBLISHED'),
  (3, 'warehouse', '가짜 제공처', 'ALLOWED', 'PUBLISHED'),
  (4, 'applicant', '가짜 제공처', 'ALLOWED', 'PUBLISHED'),
  (5, 'venue', '가짜 제공처', 'ALLOWED', 'PUBLISHED'),
  (6, 'postpone', '가짜 제공처', 'ALLOWED', 'PUBLISHED'),
  (7, 'reimburse', '가짜 제공처', 'ALLOWED', 'PUBLISHED'),
  (8, 'renovate', '가짜 제공처', 'ALLOWED', 'PUBLISHED'),
  (9, 'inspect', '가짜 제공처', 'ALLOWED', 'PUBLISHED'),
  (10, 'negotiate', '가짜 제공처', 'ALLOWED', 'PUBLISHED'),
  (11, 'temporary', '가짜 제공처', 'ALLOWED', 'PUBLISHED'),
  (12, 'reliable', '가짜 제공처', 'ALLOWED', 'PUBLISHED'),
  (13, 'affordable', '가짜 제공처', 'ALLOWED', 'PUBLISHED'),
  (14, 'vacant', '가짜 제공처', 'ALLOWED', 'PUBLISHED'),
  (15, 'itinerary', '가짜 제공처', 'ALLOWED', 'PUBLISHED'),
  (16, 'inventory', '가짜 제공처', 'ALLOWED', 'PUBLISHED'),
  (17, 'shipment', '가짜 제공처', 'ALLOWED', 'PUBLISHED'),
  (18, 'colleague', '가짜 제공처', 'ALLOWED', 'PUBLISHED'),
  (19, 'promptly', '가짜 제공처', 'ALLOWED', 'PUBLISHED'),
  (20, 'frequently', '가짜 제공처', 'ALLOWED', 'PUBLISHED');

INSERT INTO word_meaning (word_id, seq, meaning, example, example_meaning) VALUES
  (1, 1, '청구서', 'Please send the invoice by email.', '청구서를 이메일로 보내 주세요.'),
  (2, 1, '마감 기한', 'The deadline is next Tuesday.', '마감 기한은 다음 주 화요일이다.'),
  (3, 1, '창고', 'The boxes are stored in the warehouse.', '상자들은 창고에 보관되어 있다.'),
  (4, 1, '지원자', 'Each applicant must bring a photo.', '지원자는 모두 사진을 가져와야 한다.'),
  (5, 1, '행사 장소', 'The venue holds two hundred people.', '그 행사 장소에는 200명이 들어간다.'),
  (6, 1, '미루다', 'We had to postpone the picnic.', '우리는 소풍을 미뤄야 했다.'),
  (7, 1, '비용을 돌려주다', 'The company will reimburse your taxi fare.', '회사가 택시비를 돌려줄 것이다.'),
  (8, 1, '개조하다', 'They plan to renovate the lobby.', '그들은 로비를 개조할 계획이다.'),
  (9, 1, '점검하다', 'Workers inspect the bridge every year.', '작업자들이 해마다 다리를 점검한다.'),
  (10, 1, '협상하다', 'Both sides agreed to negotiate.', '양쪽은 협상하기로 했다.'),
  (11, 1, '일시적인', 'This is only a temporary office.', '이곳은 일시적인 사무실일 뿐이다.'),
  (12, 1, '믿을 만한', 'She is a reliable coworker.', '그 사람은 믿을 만한 동료다.'),
  (13, 1, '가격이 알맞은', 'The cafe serves affordable lunches.', '그 카페는 가격이 알맞은 점심을 판다.'),
  (14, 1, '비어 있는', 'The third floor is still vacant.', '3층은 아직 비어 있다.'),
  (15, 1, '여행 일정표', 'Check your itinerary before you leave.', '떠나기 전에 여행 일정표를 확인하세요.'),
  (16, 1, '재고 목록', 'We update the inventory every month.', '우리는 매달 재고 목록을 고친다.'),
  (17, 1, '배송품', 'The shipment arrived this morning.', '배송품이 오늘 아침에 도착했다.'),
  (18, 1, '동료', 'My colleague answered the phone.', '동료가 전화를 받았다.'),
  (19, 1, '신속하게', 'He promptly replied to the letter.', '그는 편지에 신속하게 답했다.'),
  (20, 1, '자주', 'The bus runs frequently on weekdays.', '평일에는 버스가 자주 다닌다.');

-- 학습자 L1~L3. 비밀번호는 비어 있어 로그인할 수 없다 -----------------------------------

INSERT INTO account (id, email, name, role, consented_at, consent_version, ai_consented_at, last_active_on, created_at)
SELECT id, email, name, 'LEARNER', joined_at, '2026-12-v1', IF(ai, joined_at, NULL), active_on, joined_at
FROM (
    SELECT 1 AS id, 'l1@example.com' AS email, '김토익' AS name, TRUE AS ai,
           TIMESTAMP('2027-01-12 15:00:00') + INTERVAL @shift DAY AS joined_at, DATE('2027-01-13') + INTERVAL @shift DAY AS active_on
    UNION ALL SELECT 2, 'l2@example.com', '이연습', TRUE,
           TIMESTAMP('2027-01-07 10:00:00') + INTERVAL @shift DAY, DATE('2027-01-12') + INTERVAL @shift DAY
    UNION ALL SELECT 3, 'l3@example.com', '박하루', FALSE,
           TIMESTAMP('2027-01-11 10:00:00') + INTERVAL @shift DAY, DATE('2027-01-12') + INTERVAL @shift DAY
) learner;

INSERT INTO ai_consent_log (account_id, agreed, consent_version, changed_at)
SELECT id, TRUE, consent_version, ai_consented_at FROM account WHERE ai_consented_at IS NOT NULL;

-- L1은 아직 목표를 정하지 않았다. L2는 01-12 학습을 마친 뒤 시험일을 바꿨다
INSERT INTO learning_goal (account_id, target_score, exam_date, updated_at) VALUES
  (2, 700, DATE('2027-02-28') + INTERVAL @shift DAY, TIMESTAMP('2027-01-12 14:00:00') + INTERVAL @shift DAY),
  (3, 750, NULL, TIMESTAMP('2027-01-11 10:00:00') + INTERVAL @shift DAY);

-- focus_types는 유형 번호의 배열이다 (제안, 5 = 전치사)
INSERT INTO study_plan (account_id, week_start, plan_no, daily_count, is_custom, focus_types, created_at) VALUES
  (2, DATE('2027-01-04') + INTERVAL @shift DAY, 1, 20, FALSE, '[]', TIMESTAMP('2027-01-07 10:30:00') + INTERVAL @shift DAY),
  (2, DATE('2027-01-11') + INTERVAL @shift DAY, 1, 20, FALSE, '[]', TIMESTAMP('2027-01-11 10:30:00') + INTERVAL @shift DAY),
  (2, DATE('2027-01-11') + INTERVAL @shift DAY, 2, 20, FALSE, '[5]', TIMESTAMP('2027-01-12 14:00:00') + INTERVAL @shift DAY),
  (3, DATE('2027-01-11') + INTERVAL @shift DAY, 1, 20, FALSE, '[]', TIMESTAMP('2027-01-11 10:30:00') + INTERVAL @shift DAY);

INSERT INTO weekly_result (account_id, week_start, credited_count, weekly_target, confirmed_at) VALUES
  (2, DATE('2027-01-04') + INTERVAL @shift DAY, 40, 80, TIMESTAMP('2027-01-11 10:30:00') + INTERVAL @shift DAY);

INSERT INTO study_set (id, account_id, study_date, seq, free_part, free_type_id, requested_count, picked_by) VALUES
  (21, 2, DATE('2027-01-07') + INTERVAL @shift DAY, 0, NULL, NULL, 20, 'RULE'),
  (22, 2, DATE('2027-01-08') + INTERVAL @shift DAY, 0, NULL, NULL, 20, 'RULE'),
  (23, 2, DATE('2027-01-11') + INTERVAL @shift DAY, 0, NULL, NULL, 20, 'RULE'),
  (24, 2, DATE('2027-01-12') + INTERVAL @shift DAY, 0, NULL, NULL, 20, 'RULE'),
  (25, 2, DATE('2027-01-12') + INTERVAL @shift DAY, 1, 5, 3, 10, 'FREE'),
  (31, 3, DATE('2027-01-11') + INTERVAL @shift DAY, 0, NULL, NULL, 20, 'RULE'),
  (32, 3, DATE('2027-01-12') + INTERVAL @shift DAY, 0, NULL, NULL, 20, 'RULE');

-- 첫 풀이 (가상데이터 5장) --------------------------------------------------------
-- 결과는 한 글자가 한 문제다. O 맞힘, T 함정, V 어휘, G 문법, U 알 수 없음, D 모르겠어요.
-- R(서두름)과 C(개념 부족)는 서버가 "알 수 없음"을 붙인 뒤 학습자가 고른 것이다 (D-108).

CREATE TEMPORARY TABLE seed_run (
    account_id INT, set_id INT, day DATE, type_id INT, first_question INT, results VARCHAR(10)
);
INSERT INTO seed_run VALUES
  (2, 21, '2027-01-07', 1, 101, 'OOT'),
  (2, 21, '2027-01-07', 2, 104, 'OO'),
  (2, 21, '2027-01-07', 3, 106, 'OTR'),
  (2, 21, '2027-01-07', 4, 109, 'OO'),
  (2, 21, '2027-01-07', 5, 111, 'TOD'),
  (2, 21, '2027-01-07', 6, 114, 'OT'),
  (2, 21, '2027-01-07', 7, 116, 'OVO'),
  (2, 21, '2027-01-07', 8, 119, 'OO'),
  (2, 22, '2027-01-08', 1, 121, 'OO'),
  (2, 22, '2027-01-08', 2, 123, 'OUO'),
  (2, 22, '2027-01-08', 3, 126, 'OG'),
  (2, 22, '2027-01-08', 4, 128, 'OOT'),
  (2, 22, '2027-01-08', 5, 131, 'TO'),
  (2, 22, '2027-01-08', 6, 133, 'OOU'),
  (2, 22, '2027-01-08', 7, 136, 'OO'),
  (2, 22, '2027-01-08', 8, 138, 'OVO'),
  (2, 23, '2027-01-11', 1, 141, 'OU'),
  (2, 23, '2027-01-11', 2, 143, 'OO'),
  (2, 23, '2027-01-11', 3, 145, 'OOOOO'),
  (2, 23, '2027-01-11', 4, 150, 'O'),
  (2, 23, '2027-01-11', 5, 151, 'ODTOU'),
  (2, 23, '2027-01-11', 6, 156, 'U'),
  (2, 23, '2027-01-11', 7, 157, 'OO'),
  (2, 23, '2027-01-11', 8, 159, 'OO'),
  (2, 24, '2027-01-12', 1, 161, 'OO'),
  (2, 24, '2027-01-12', 2, 163, 'OO'),
  (2, 24, '2027-01-12', 4, 165, 'OO'),
  (2, 24, '2027-01-12', 5, 167, 'CTO'),
  (2, 24, '2027-01-12', 6, 170, 'TOU'),
  (2, 24, '2027-01-12', 7, 173, 'O'),
  (2, 24, '2027-01-12', 8, 174, 'O'),
  (2, 25, '2027-01-12', 3, 175, 'OOOROOOTOO'),
  (3, 31, '2027-01-11', 1, 101, 'OOT'),
  (3, 31, '2027-01-11', 2, 104, 'OU'),
  (3, 31, '2027-01-11', 3, 106, 'OOO'),
  (3, 31, '2027-01-11', 4, 109, 'OO'),
  (3, 31, '2027-01-11', 5, 111, 'OOR'),
  (3, 31, '2027-01-11', 6, 114, 'OO'),
  (3, 31, '2027-01-11', 7, 116, 'OVO'),
  (3, 31, '2027-01-11', 8, 119, 'OO'),
  (3, 32, '2027-01-12', 1, 121, 'OO'),
  (3, 32, '2027-01-12', 2, 123, 'OOG'),
  (3, 32, '2027-01-12', 3, 126, 'OT'),
  (3, 32, '2027-01-12', 4, 128, 'OOO'),
  (3, 32, '2027-01-12', 5, 131, 'OO'),
  (3, 32, '2027-01-12', 6, 133, 'ODO'),
  (3, 32, '2027-01-12', 7, 136, 'VO'),
  (3, 32, '2027-01-12', 8, 138, 'OOO');

CREATE TEMPORARY TABLE seed_answer (
    account_id INT, set_id INT, question_id INT, type_id INT, result CHAR(1), answer CHAR(1), wrong CHAR(1), answered_at DATETIME
);
-- 푼 순서는 문제 번호의 순서다. 저녁 8시(KST)부터 30초마다 하나씩 푼다
INSERT INTO seed_answer
SELECT account_id, set_id, question_id, type_id, result,
       ELT(question_id MOD 4 + 1, 'A', 'B', 'C', 'D'), ELT((question_id + 1) MOD 4 + 1, 'A', 'B', 'C', 'D'),
       TIMESTAMP(day, '11:00:00') + INTERVAL @shift DAY + INTERVAL (question_id MOD 100) * 30 SECOND
FROM (
    SELECT r.account_id, r.set_id, r.day, r.type_id, r.first_question + n.n AS question_id, SUBSTRING(r.results, n.n + 1, 1) AS result
    FROM seed_run r
    JOIN (SELECT 0 AS n UNION ALL SELECT 1 UNION ALL SELECT 2 UNION ALL SELECT 3 UNION ALL SELECT 4
          UNION ALL SELECT 5 UNION ALL SELECT 6 UNION ALL SELECT 7 UNION ALL SELECT 8 UNION ALL SELECT 9) n
      ON n.n < CHAR_LENGTH(r.results)
) one;
DROP TEMPORARY TABLE seed_run;

-- Q101부터는 원본에 본문이 없다. 누가 봐도 가짜인 글로 채운다. Q161부터 난이도가 4다
INSERT INTO question (id, question_no, part, type_id, body, answer, explanation, translation, difficulty,
                      source, provider, permission_status, status, version)
SELECT question_id, CONCAT('FAKE-', LPAD(question_id, 4, '0')), 5, type_id, CONCAT('가짜 문장 ', question_id, ' -------.'), answer,
       CONCAT('가짜 해설 ', question_id), CONCAT('가짜 해석 ', question_id), IF(question_id < 161, 3, 4),
       'PARTNER', '가짜 제공처', 'ALLOWED', IF(question_id = 152, 'HIDDEN', 'PUBLISHED'), IF(question_id = 152, 1, 0)
FROM seed_answer WHERE account_id = 2;

INSERT INTO question_choice (question_id, label, body, wrong_reason, choice_trap)
SELECT q.id, l.label, CONCAT('보기 ', l.label), IF(l.label = q.answer, NULL, '가짜 오답 이유'), 'UNKNOWN'
FROM question q
JOIN (SELECT 'A' AS label UNION ALL SELECT 'B' UNION ALL SELECT 'C' UNION ALL SELECT 'D') l
WHERE q.id > 100;

-- action의 값은 문서에 아직 없다 (제안). 관리자 계정이 아직 없어 처리한 사람을 processed_note에 임시로 적는다 (docs#180)
INSERT INTO content_status_log (question_id, action, reason_kind, reason, processed_note, acted_at) VALUES
  (152, 'HIDE', 'WRONG_ANSWER', '가짜 이유', 'fake-developer', TIMESTAMP('2027-01-12 13:00:00') + INTERVAL @shift DAY);

-- 문제 번호의 순서가 세트 안의 순서다. 01-12의 세트는 여섯 문제를 남기고 닫혔다
INSERT INTO study_item (id, study_set_id, question_id, item_order, type_id_at, difficulty_at)
SELECT a.account_id * 100000 + a.question_id, a.set_id, a.question_id,
       ROW_NUMBER() OVER (PARTITION BY a.set_id ORDER BY a.question_id), q.type_id, q.difficulty
FROM seed_answer a JOIN question q ON q.id = a.question_id;

INSERT INTO study_item (id, study_set_id, question_id, item_order, type_id_at, difficulty_at)
SELECT 200000 + id, 24, id, 14 + ROW_NUMBER() OVER (ORDER BY id), type_id, difficulty
FROM question WHERE id IN (12, 14, 15, 17, 18, 21);

-- 수준은 10문제마다 판정했다. L2는 50번째와 80번째, L3은 10번째와 20번째 문제에서 올랐다
INSERT INTO answer (id, account_id, question_id, study_item_id, choice, is_correct, elapsed_ms, cause, level_at, answered_at)
SELECT account_id * 100000 + question_id, account_id, question_id, account_id * 100000 + question_id,
       CASE result WHEN 'O' THEN answer WHEN 'D' THEN 'DONT_KNOW' ELSE wrong END,
       result = 'O',
       IF(result = 'R', 8000, 25000),
       CASE WHEN result IN ('O', 'D') THEN NULL WHEN result = 'T' THEN 'TRAP' WHEN result = 'V' THEN 'VOCA'
            WHEN result = 'G' THEN 'GRAMMAR' ELSE 'UNKNOWN' END,
       IF(account_id = 2, 3 + (question_id > 150) + (question_id > 180), 3 + (question_id > 110) + (question_id > 120)),
       answered_at
FROM seed_answer;

INSERT INTO answer_cause (answer_id, cause, picked_at)
SELECT account_id * 100000 + question_id, IF(result = 'R', 'RUSHED', 'CONCEPT'), answered_at + INTERVAL 5 SECOND
FROM seed_answer WHERE result IN ('R', 'C');
DROP TEMPORARY TABLE seed_answer;

INSERT INTO learner_level (account_id, part, level, leveled_at)
SELECT account_id, 5, 5, answered_at FROM answer WHERE id IN (200180, 300120);

-- 복습 (가상데이터 6-3). 단계는 1 = 1일, 2 = 3일, 3 = 7일이다. 숨긴 Q152의 복습도 지우지 않고 남긴다 --------

INSERT INTO review (id, account_id, question_id, stage, round, next_review_on)
SELECT account_id * 10000 + question_id, account_id, question_id, 1, 1,
       DATE(answered_at + INTERVAL 9 HOUR) + INTERVAL 1 DAY
FROM answer WHERE NOT is_correct;

CREATE TEMPORARY TABLE seed_review (
    account_id INT, day DATE, pick_order INT, question_id INT, stage INT, round INT, correct BOOLEAN
);
-- correct가 비어 있으면 그날 골랐지만 풀지 않은 복습이다
INSERT INTO seed_review VALUES
  (2, '2027-01-08', 1, 103, 1, 1, TRUE), (2, '2027-01-08', 2, 107, 1, 1, TRUE), (2, '2027-01-08', 3, 108, 1, 1, FALSE),
  (2, '2027-01-08', 4, 111, 1, 1, TRUE), (2, '2027-01-08', 5, 113, 1, 1, TRUE),
  (2, '2027-01-11', 1, 115, 1, 1, TRUE), (2, '2027-01-11', 2, 117, 1, 1, FALSE), (2, '2027-01-11', 3, 108, 1, 2, TRUE),
  (2, '2027-01-11', 4, 124, 1, 1, TRUE), (2, '2027-01-11', 5, 127, 1, 1, TRUE),
  (2, '2027-01-12', 1, 130, 1, 1, NULL), (2, '2027-01-12', 2, 131, 1, 1, NULL), (2, '2027-01-12', 3, 135, 1, 1, NULL),
  (2, '2027-01-12', 4, 139, 1, 1, NULL), (2, '2027-01-12', 5, 103, 2, 2, NULL),
  (3, '2027-01-12', 1, 103, 1, 1, TRUE), (3, '2027-01-12', 2, 105, 1, 1, TRUE), (3, '2027-01-12', 3, 113, 1, 1, TRUE),
  (3, '2027-01-12', 4, 117, 1, 1, FALSE);

INSERT INTO today_review (account_id, study_date, review_id, question_id, pick_order)
SELECT account_id, day + INTERVAL @shift DAY, account_id * 10000 + question_id, question_id, pick_order FROM seed_review;

INSERT INTO review_answer (review_id, question_id, stage, round, choice, is_correct, elapsed_ms, answered_at)
SELECT s.account_id * 10000 + s.question_id, s.question_id, s.stage, s.round,
       IF(s.correct, q.answer, ELT((s.question_id + 1) MOD 4 + 1, 'A', 'B', 'C', 'D')), s.correct, 15000,
       TIMESTAMP(s.day, '12:00:00') + INTERVAL @shift DAY + INTERVAL s.pick_order * 20 SECOND
FROM seed_review s JOIN question q ON q.id = s.question_id
WHERE s.correct IS NOT NULL;
DROP TEMPORARY TABLE seed_review;

-- 마지막으로 푼 복습의 결과를 반영한다
UPDATE review r
JOIN review_answer a ON a.review_id = r.id
JOIN (SELECT review_id, MAX(round) AS last_round FROM review_answer GROUP BY review_id) l
  ON l.review_id = a.review_id AND l.last_round = a.round
SET r.round = a.round + 1,
    r.stage = IF(a.is_correct, a.stage + 1, 1),
    r.next_review_on = DATE(a.answered_at + INTERVAL 9 HOUR) + INTERVAL IF(a.is_correct, 3, 1) DAY;

-- 어휘. L2가 01-12에 W01~W10을 풀었다 ----------------------------------------------

INSERT INTO word_set (id, account_id, study_date) VALUES (24, 2, DATE('2027-01-12') + INTERVAL @shift DAY);

CREATE TEMPORARY TABLE seed_word (word_id INT, answer CHAR(1), wrong CHAR(1), correct BOOLEAN, choices JSON);
INSERT INTO seed_word VALUES
  (1, 'B', 'C', TRUE, '{"A": "창고", "B": "청구서", "C": "미루다", "D": "일시적인"}'),
  (2, 'A', 'B', TRUE, '{"A": "마감 기한", "B": "지원자", "C": "비용을 돌려주다", "D": "믿을 만한"}'),
  (3, 'D', 'A', FALSE, '{"A": "행사 장소", "B": "개조하다", "C": "가격이 알맞은", "D": "창고"}'),
  (4, 'C', 'D', TRUE, '{"A": "미루다", "B": "점검하다", "C": "지원자", "D": "비어 있는"}'),
  (5, 'B', 'C', TRUE, '{"A": "비용을 돌려주다", "B": "행사 장소", "C": "협상하다", "D": "여행 일정표"}'),
  (6, 'A', 'B', FALSE, '{"A": "미루다", "B": "개조하다", "C": "일시적인", "D": "재고 목록"}'),
  (7, 'D', 'A', TRUE, '{"A": "점검하다", "B": "믿을 만한", "C": "배송품", "D": "비용을 돌려주다"}'),
  (8, 'C', 'D', FALSE, '{"A": "협상하다", "B": "가격이 알맞은", "C": "개조하다", "D": "동료"}'),
  (9, 'B', 'C', TRUE, '{"A": "일시적인", "B": "점검하다", "C": "비어 있는", "D": "신속하게"}'),
  (10, 'A', 'B', TRUE, '{"A": "협상하다", "B": "믿을 만한", "C": "여행 일정표", "D": "자주"}');

-- 처음에 맞힌 단어는 7일 뒤, 틀린 단어는 다음 날 다시 나온다
INSERT INTO word_item (word_set_id, word_id, question_kind, switched_to_meaning, choices, answer, choice, is_correct,
                       elapsed_ms, answered_at, next_review_on)
SELECT 24, word_id, 'MEANING', FALSE, choices, answer, IF(correct, answer, wrong), correct, 6000,
       TIMESTAMP('2027-01-12 12:30:00') + INTERVAL @shift DAY + INTERVAL word_id * 10 SECOND,
       DATE('2027-01-12') + INTERVAL @shift DAY + INTERVAL IF(correct, 7, 1) DAY
FROM seed_word;
DROP TEMPORARY TABLE seed_word;

-- "7일 뒤 확인"도 7일 단계(3)로 둔다 (제안)
INSERT INTO word_review (account_id, word_id, stage, next_review_on)
SELECT 2, word_id, IF(is_correct, 3, 1), next_review_on FROM word_item;

-- L3은 동의하지 않아 기본 분석이다 (가상데이터 6-5). L2의 분석은 앱을 처음 열 때 부탁하므로 없다.
-- fail_reason(미동의)에 적을 값은 아직 정하지 않아 비워 둔다 (docs#176)

INSERT INTO ai_report (account_id, kind, target_id, report_date, status, fixed_text_json, goal_changed_at_snapshot, created_at)
SELECT 3, 'ANALYSIS', 32, DATE('2027-01-12') + INTERVAL @shift DAY, 'FALLBACK',
       '{"summary": "문장 구조와 문맥 어휘는 더 확인해 볼 유형이에요.", "points": [{"part": 5, "type": "문장 구조", "finding": "5문제 중 3개를 맞혔어요.", "action": "틀린 문제의 해설부터 다시 읽어 보세요."}, {"part": 5, "type": "문맥 어휘", "finding": "5문제 중 3개를 맞혔어요.", "action": "틀린 문제의 해설부터 다시 읽어 보세요."}]}',
       updated_at, TIMESTAMP('2027-01-12 11:30:00') + INTERVAL @shift DAY
FROM learning_goal WHERE account_id = 3;

COMMIT;
