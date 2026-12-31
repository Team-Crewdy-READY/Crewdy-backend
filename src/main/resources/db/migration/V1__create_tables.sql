-- M1의 표 (docs#166). 뜻과 규칙은 docs 레포의 DB설계에 있다.
-- 시각은 UTC, 날짜는 한국 날짜다. 외래키에 ON DELETE를 걸지 않는다. 탈퇴는 도메인마다 자기 표를 지운다.

-- D01 account ---------------------------------------------------------------

CREATE TABLE account (
    id                   BIGINT       NOT NULL AUTO_INCREMENT,
    email                VARCHAR(254) NOT NULL,
    password_hash        VARCHAR(255) NULL,
    name                 VARCHAR(30)  NOT NULL,
    role                 VARCHAR(30)  NOT NULL,
    consented_at         DATETIME(6)  NULL,
    consent_version      VARCHAR(30)  NULL,
    ai_consented_at      DATETIME(6)  NULL,
    last_active_on       DATE         NULL,
    deletion_notified_at DATETIME(6)  NULL,
    created_at           DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_account_email (email)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_as_ci;

CREATE TABLE social_account (
    id               BIGINT       NOT NULL AUTO_INCREMENT,
    account_id       BIGINT       NOT NULL,
    provider         VARCHAR(30)  NOT NULL,
    -- 회사가 준 번호는 대소문자를 구분한다 (D-093)
    provider_user_id VARCHAR(255) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    linked_at        DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_social_account_provider_user (provider, provider_user_id),
    UNIQUE KEY uk_social_account_account_provider (account_id, provider),
    CONSTRAINT fk_social_account_account FOREIGN KEY (account_id) REFERENCES account (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_as_ci;

CREATE TABLE email_code (
    id         BIGINT       NOT NULL AUTO_INCREMENT,
    email      VARCHAR(254) NOT NULL,
    purpose    VARCHAR(30)  NOT NULL,
    code_hash  VARCHAR(255) NOT NULL,
    expires_at DATETIME(6)  NOT NULL,
    fail_count INT          NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_email_code_email_purpose (email, purpose)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_as_ci;

CREATE TABLE email_send_count (
    id         BIGINT      NOT NULL AUTO_INCREMENT,
    count_date DATE        NOT NULL,
    kind       VARCHAR(30) NOT NULL,
    -- 종류가 IP가 아니면 빈 글자. NULL은 UNIQUE가 막지 못한다
    ip         VARCHAR(45) NOT NULL,
    sent_count INT         NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_email_send_count_date_kind_ip (count_date, kind, ip)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_as_ci;

CREATE TABLE learning_goal (
    id           BIGINT      NOT NULL AUTO_INCREMENT,
    account_id   BIGINT      NOT NULL,
    target_score INT         NULL,
    exam_date    DATE        NULL,
    daily_count  INT         NULL,
    updated_at   DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_learning_goal_account (account_id),
    CONSTRAINT fk_learning_goal_account FOREIGN KEY (account_id) REFERENCES account (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_as_ci;

CREATE TABLE ai_consent_log (
    id              BIGINT      NOT NULL AUTO_INCREMENT,
    account_id      BIGINT      NOT NULL,
    agreed          BOOLEAN     NOT NULL,
    -- 끌 때는 문구 버전을 받지 않는다
    consent_version VARCHAR(30) NULL,
    changed_at      DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_ai_consent_log_account FOREIGN KEY (account_id) REFERENCES account (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_as_ci;

-- 아래 세 기록은 탈퇴한 뒤에도 남아 계정에 외래키를 걸지 않는다 (D-082, D-109)
CREATE TABLE role_change_log (
    id                BIGINT       NOT NULL AUTO_INCREMENT,
    target_account_id BIGINT       NOT NULL,
    before_role       VARCHAR(30)  NOT NULL,
    after_role        VARCHAR(30)  NOT NULL,
    reason            VARCHAR(200) NOT NULL,
    changed_by        BIGINT       NULL,
    processed_note    VARCHAR(100) NULL,
    changed_at        DATETIME(6)  NOT NULL,
    PRIMARY KEY (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_as_ci;

CREATE TABLE account_view_log (
    id                BIGINT       NOT NULL AUTO_INCREMENT,
    target_account_id BIGINT       NOT NULL,
    viewed_by         BIGINT       NULL,
    processed_note    VARCHAR(100) NULL,
    viewed_at         DATETIME(6)  NOT NULL,
    PRIMARY KEY (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_as_ci;

CREATE TABLE withdrawal_log (
    id             BIGINT       NOT NULL AUTO_INCREMENT,
    processed_by   BIGINT       NULL,
    processed_note VARCHAR(100) NULL,
    processed_on   DATE         NOT NULL,
    PRIMARY KEY (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_as_ci;

-- D02 content ---------------------------------------------------------------

CREATE TABLE type_group (
    id         BIGINT       NOT NULL AUTO_INCREMENT,
    code       VARCHAR(50)  NOT NULL,
    name       VARCHAR(100) NOT NULL,
    sort_order INT          NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_type_group_code (code)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_as_ci;

CREATE TABLE question_type (
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    part          INT          NOT NULL,
    name          VARCHAR(100) NOT NULL,
    type_group_id BIGINT       NULL,
    sort_order    INT          NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_question_type_part_name (part, name),
    CONSTRAINT fk_question_type_type_group FOREIGN KEY (type_group_id) REFERENCES type_group (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_as_ci;

CREATE TABLE import_file (
    id           BIGINT       NOT NULL AUTO_INCREMENT,
    kind         VARCHAR(30)  NOT NULL,
    file_name    VARCHAR(500) NOT NULL,
    content_hash CHAR(64)     NOT NULL,
    row_count    INT          NOT NULL,
    uploaded_by  BIGINT       NULL,
    uploaded_at  DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_import_file_kind_hash (kind, content_hash)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_as_ci;

CREATE TABLE question_group (
    id          BIGINT      NOT NULL AUTO_INCREMENT,
    group_no    VARCHAR(50) NOT NULL,
    part        INT         NOT NULL,
    script      TEXT        NULL,
    translation TEXT        NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_question_group_group_no (group_no)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_as_ci;

CREATE TABLE passage (
    id       BIGINT NOT NULL AUTO_INCREMENT,
    group_id BIGINT NOT NULL,
    seq      INT    NOT NULL,
    body     TEXT   NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_passage_group_seq (group_id, seq),
    CONSTRAINT fk_passage_group FOREIGN KEY (group_id) REFERENCES question_group (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_as_ci;

CREATE TABLE media (
    id       BIGINT       NOT NULL AUTO_INCREMENT,
    group_id BIGINT       NOT NULL,
    seq      INT          NOT NULL,
    kind     VARCHAR(30)  NOT NULL,
    file_key VARCHAR(500) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_media_group_seq (group_id, seq),
    CONSTRAINT fk_media_group FOREIGN KEY (group_id) REFERENCES question_group (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_as_ci;

CREATE TABLE question (
    id                BIGINT       NOT NULL AUTO_INCREMENT,
    question_no       VARCHAR(50)  NOT NULL,
    part              INT          NOT NULL,
    group_id          BIGINT       NULL,
    group_order       INT          NULL,
    type_id           BIGINT       NOT NULL,
    -- 개념 목록의 표가 아직 없어 외래키를 걸지 않는다 (docs#172)
    concept_id        BIGINT       NULL,
    -- Part 1·2에는 화면에 보일 문장이 없다
    body              TEXT         NULL,
    answer            VARCHAR(30)  NOT NULL,
    explanation       TEXT         NOT NULL,
    translation       TEXT         NULL,
    difficulty        INT          NOT NULL,
    source            VARCHAR(30)  NOT NULL,
    provider          VARCHAR(100) NOT NULL,
    permission_status VARCHAR(30)  NOT NULL,
    status            VARCHAR(30)  NOT NULL,
    version           INT          NOT NULL,
    replaced_by_id    BIGINT       NULL,
    import_file_id    BIGINT       NULL,
    reviewed_by       BIGINT       NULL,
    reviewed_at       DATETIME(6)  NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_question_question_no (question_no),
    UNIQUE KEY uk_question_replaced_by (replaced_by_id),
    CONSTRAINT fk_question_group FOREIGN KEY (group_id) REFERENCES question_group (id),
    CONSTRAINT fk_question_type FOREIGN KEY (type_id) REFERENCES question_type (id),
    CONSTRAINT fk_question_replaced_by FOREIGN KEY (replaced_by_id) REFERENCES question (id),
    CONSTRAINT fk_question_import_file FOREIGN KEY (import_file_id) REFERENCES import_file (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_as_ci;

CREATE TABLE question_choice (
    id           BIGINT       NOT NULL AUTO_INCREMENT,
    question_id  BIGINT       NOT NULL,
    label        VARCHAR(30)  NOT NULL,
    -- Part 1·2는 푼 뒤에 보여 준다
    body         VARCHAR(500) NOT NULL,
    wrong_reason TEXT         NULL,
    choice_trap  VARCHAR(30)  NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_question_choice_question_label (question_id, label),
    CONSTRAINT fk_question_choice_question FOREIGN KEY (question_id) REFERENCES question (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_as_ci;

CREATE TABLE word (
    id                BIGINT       NOT NULL AUTO_INCREMENT,
    -- Polish와 polish는 다른 단어다
    word              VARCHAR(100) COLLATE utf8mb4_0900_as_cs NOT NULL,
    -- 없으면 등록한 순서로 낸다
    difficulty        INT          NULL,
    provider          VARCHAR(100) NOT NULL,
    permission_status VARCHAR(30)  NOT NULL,
    status            VARCHAR(30)  NOT NULL,
    import_file_id    BIGINT       NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_word_word (word),
    CONSTRAINT fk_word_import_file FOREIGN KEY (import_file_id) REFERENCES import_file (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_as_ci;

CREATE TABLE word_meaning (
    id              BIGINT       NOT NULL AUTO_INCREMENT,
    word_id         BIGINT       NOT NULL,
    seq             INT          NOT NULL,
    meaning         VARCHAR(500) NOT NULL,
    example         TEXT         NULL,
    example_meaning TEXT         NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_word_meaning_word_seq (word_id, seq),
    CONSTRAINT fk_word_meaning_word FOREIGN KEY (word_id) REFERENCES word (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_as_ci;

CREATE TABLE lesson (
    id                BIGINT       NOT NULL AUTO_INCREMENT,
    part              INT          NOT NULL,
    type_id           BIGINT       NOT NULL,
    title             VARCHAR(500) NOT NULL,
    body              TEXT         NOT NULL,
    provider          VARCHAR(100) NOT NULL,
    permission_status VARCHAR(30)  NOT NULL,
    status            VARCHAR(30)  NOT NULL,
    import_file_id    BIGINT       NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_lesson_part_type_title (part, type_id, title),
    CONSTRAINT fk_lesson_type FOREIGN KEY (type_id) REFERENCES question_type (id),
    CONSTRAINT fk_lesson_import_file FOREIGN KEY (import_file_id) REFERENCES import_file (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_as_ci;

CREATE TABLE question_edit_log (
    id                 BIGINT       NOT NULL AUTO_INCREMENT,
    question_id        BIGINT       NOT NULL,
    before_explanation TEXT         NULL,
    after_explanation  TEXT         NULL,
    before_translation TEXT         NULL,
    after_translation  TEXT         NULL,
    reason             VARCHAR(200) NOT NULL,
    edited_by          BIGINT       NULL,
    edited_at          DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_question_edit_log_question FOREIGN KEY (question_id) REFERENCES question (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_as_ci;

CREATE TABLE content_status_log (
    id             BIGINT       NOT NULL AUTO_INCREMENT,
    question_id    BIGINT       NULL,
    word_id        BIGINT       NULL,
    lesson_id      BIGINT       NULL,
    action         VARCHAR(30)  NOT NULL,
    reason_kind    VARCHAR(30)  NULL,
    -- 고친 문제로 바꿀 때는 이유를 받지 않는다
    reason         VARCHAR(200) NULL,
    before_value   TEXT         NULL,
    after_value    TEXT         NULL,
    acted_by       BIGINT       NULL,
    processed_note VARCHAR(100) NULL,
    acted_at       DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_content_status_log_question FOREIGN KEY (question_id) REFERENCES question (id),
    CONSTRAINT fk_content_status_log_word FOREIGN KEY (word_id) REFERENCES word (id),
    CONSTRAINT fk_content_status_log_lesson FOREIGN KEY (lesson_id) REFERENCES lesson (id),
    CONSTRAINT ck_content_status_log_one_target
        CHECK ((question_id IS NOT NULL) + (word_id IS NOT NULL) + (lesson_id IS NOT NULL) = 1)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_as_ci;

CREATE TABLE question_report (
    id                  BIGINT      NOT NULL AUTO_INCREMENT,
    question_id         BIGINT      NOT NULL,
    -- 탈퇴하면 비운다
    reporter_account_id BIGINT      NULL,
    reason              VARCHAR(30) NOT NULL,
    reported_at         DATETIME(6) NOT NULL,
    result              VARCHAR(30) NULL,
    closed_by           BIGINT      NULL,
    closed_at           DATETIME(6) NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_question_report_reporter_question (reporter_account_id, question_id),
    CONSTRAINT fk_question_report_question FOREIGN KEY (question_id) REFERENCES question (id),
    CONSTRAINT fk_question_report_reporter FOREIGN KEY (reporter_account_id) REFERENCES account (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_as_ci;

-- D03 learning --------------------------------------------------------------

CREATE TABLE study_plan (
    id          BIGINT      NOT NULL AUTO_INCREMENT,
    account_id  BIGINT      NOT NULL,
    week_start  DATE        NOT NULL,
    plan_no     INT         NOT NULL,
    daily_count INT         NOT NULL,
    is_custom   BOOLEAN     NOT NULL,
    focus_types JSON        NOT NULL,
    created_at  DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_study_plan_account_week_no (account_id, week_start, plan_no),
    CONSTRAINT fk_study_plan_account FOREIGN KEY (account_id) REFERENCES account (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_as_ci;

CREATE TABLE weekly_result (
    id             BIGINT      NOT NULL AUTO_INCREMENT,
    account_id     BIGINT      NOT NULL,
    week_start     DATE        NOT NULL,
    credited_count INT         NOT NULL,
    weekly_target  INT         NOT NULL,
    confirmed_at   DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_weekly_result_account_week (account_id, week_start),
    CONSTRAINT fk_weekly_result_account FOREIGN KEY (account_id) REFERENCES account (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_as_ci;

CREATE TABLE learner_level (
    id         BIGINT      NOT NULL AUTO_INCREMENT,
    account_id BIGINT      NOT NULL,
    part       INT         NOT NULL,
    level      INT         NOT NULL,
    leveled_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_learner_level_account_part (account_id, part),
    CONSTRAINT fk_learner_level_account FOREIGN KEY (account_id) REFERENCES account (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_as_ci;

CREATE TABLE study_set (
    id              BIGINT      NOT NULL AUTO_INCREMENT,
    account_id      BIGINT      NOT NULL,
    study_date      DATE        NOT NULL,
    seq             INT         NOT NULL,
    free_part       INT         NULL,
    free_type_id    BIGINT      NULL,
    requested_count INT         NOT NULL,
    picked_by       VARCHAR(30) NOT NULL,
    pick_reason     JSON        NULL,
    rule_version    VARCHAR(30) NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_study_set_account_date_seq (account_id, study_date, seq),
    CONSTRAINT fk_study_set_account FOREIGN KEY (account_id) REFERENCES account (id),
    CONSTRAINT fk_study_set_free_type FOREIGN KEY (free_type_id) REFERENCES question_type (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_as_ci;

CREATE TABLE study_item (
    id            BIGINT      NOT NULL AUTO_INCREMENT,
    study_set_id  BIGINT      NOT NULL,
    question_id   BIGINT      NOT NULL,
    item_order    INT         NOT NULL,
    pick_reason   VARCHAR(30) NULL,
    -- 낼 당시의 값. 문제를 나중에 고쳐도 바꾸지 않는다
    type_id_at    BIGINT      NOT NULL,
    difficulty_at INT         NOT NULL,
    concept_id_at BIGINT      NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_study_item_set_question (study_set_id, question_id),
    CONSTRAINT fk_study_item_set FOREIGN KEY (study_set_id) REFERENCES study_set (id),
    CONSTRAINT fk_study_item_question FOREIGN KEY (question_id) REFERENCES question (id),
    CONSTRAINT fk_study_item_type_at FOREIGN KEY (type_id_at) REFERENCES question_type (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_as_ci;

CREATE TABLE group_draft (
    id           BIGINT      NOT NULL AUTO_INCREMENT,
    study_set_id BIGINT      NOT NULL,
    group_id     BIGINT      NOT NULL,
    choices_json JSON        NOT NULL,
    elapsed_ms   BIGINT      NULL,
    updated_at   DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_group_draft_set_group (study_set_id, group_id),
    CONSTRAINT fk_group_draft_set FOREIGN KEY (study_set_id) REFERENCES study_set (id),
    CONSTRAINT fk_group_draft_group FOREIGN KEY (group_id) REFERENCES question_group (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_as_ci;

CREATE TABLE answer (
    id               BIGINT      NOT NULL AUTO_INCREMENT,
    account_id       BIGINT      NOT NULL,
    question_id      BIGINT      NOT NULL,
    study_item_id    BIGINT      NOT NULL,
    choice           VARCHAR(30) NOT NULL,
    is_correct       BOOLEAN     NOT NULL,
    elapsed_ms       BIGINT      NULL,
    cause            VARCHAR(30) NULL,
    level_at         INT         NOT NULL,
    -- 답을 고르는 과정. 모르면 비우고 0으로 적지 않는다
    first_choice     VARCHAR(30) NULL,
    change_count     INT         NULL,
    first_choice_ms  BIGINT      NULL,
    -- 채점할 때 고른 보기의 오개념 코드와 그 코드의 분류 버전
    choice_trap_at   VARCHAR(30) NULL,
    taxonomy_version VARCHAR(30) NULL,
    answered_at      DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_answer_account_question (account_id, question_id),
    UNIQUE KEY uk_answer_study_item (study_item_id),
    KEY ix_answer_account_answered (account_id, answered_at),
    CONSTRAINT fk_answer_account FOREIGN KEY (account_id) REFERENCES account (id),
    CONSTRAINT fk_answer_question FOREIGN KEY (question_id) REFERENCES question (id),
    CONSTRAINT fk_answer_study_item FOREIGN KEY (study_item_id) REFERENCES study_item (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_as_ci;

CREATE TABLE answer_cause (
    answer_id BIGINT      NOT NULL,
    cause     VARCHAR(30) NOT NULL,
    picked_at DATETIME(6) NOT NULL,
    PRIMARY KEY (answer_id),
    CONSTRAINT fk_answer_cause_answer FOREIGN KEY (answer_id) REFERENCES answer (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_as_ci;

CREATE TABLE review (
    id             BIGINT NOT NULL AUTO_INCREMENT,
    account_id     BIGINT NOT NULL,
    question_id    BIGINT NOT NULL,
    stage          INT    NOT NULL,
    round          INT    NOT NULL,
    -- 끝난 복습은 비운다
    next_review_on DATE   NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_review_account_question (account_id, question_id),
    KEY ix_review_account_next (account_id, next_review_on),
    CONSTRAINT fk_review_account FOREIGN KEY (account_id) REFERENCES account (id),
    CONSTRAINT fk_review_question FOREIGN KEY (question_id) REFERENCES question (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_as_ci;

CREATE TABLE today_review (
    id          BIGINT NOT NULL AUTO_INCREMENT,
    account_id  BIGINT NOT NULL,
    study_date  DATE   NOT NULL,
    review_id   BIGINT NOT NULL,
    question_id BIGINT NOT NULL,
    pick_order  INT    NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_today_review_account_date_review (account_id, study_date, review_id),
    CONSTRAINT fk_today_review_account FOREIGN KEY (account_id) REFERENCES account (id),
    CONSTRAINT fk_today_review_review FOREIGN KEY (review_id) REFERENCES review (id),
    CONSTRAINT fk_today_review_question FOREIGN KEY (question_id) REFERENCES question (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_as_ci;

CREATE TABLE review_answer (
    id          BIGINT      NOT NULL AUTO_INCREMENT,
    review_id   BIGINT      NOT NULL,
    question_id BIGINT      NOT NULL,
    stage       INT         NOT NULL,
    round       INT         NOT NULL,
    choice      VARCHAR(30) NOT NULL,
    is_correct  BOOLEAN     NOT NULL,
    elapsed_ms  BIGINT      NULL,
    answered_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_review_answer_review_round (review_id, round),
    CONSTRAINT fk_review_answer_review FOREIGN KEY (review_id) REFERENCES review (id),
    CONSTRAINT fk_review_answer_question FOREIGN KEY (question_id) REFERENCES question (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_as_ci;

CREATE TABLE early_practice (
    id          BIGINT      NOT NULL AUTO_INCREMENT,
    review_id   BIGINT      NOT NULL,
    question_id BIGINT      NOT NULL,
    attempt_id  CHAR(36)    NOT NULL,
    choice      VARCHAR(30) NOT NULL,
    is_correct  BOOLEAN     NOT NULL,
    elapsed_ms  BIGINT      NULL,
    answered_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_early_practice_review_attempt (review_id, attempt_id),
    CONSTRAINT fk_early_practice_review FOREIGN KEY (review_id) REFERENCES review (id),
    CONSTRAINT fk_early_practice_question FOREIGN KEY (question_id) REFERENCES question (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_as_ci;

CREATE TABLE word_set (
    id         BIGINT NOT NULL AUTO_INCREMENT,
    account_id BIGINT NOT NULL,
    study_date DATE   NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_word_set_account_date (account_id, study_date),
    CONSTRAINT fk_word_set_account FOREIGN KEY (account_id) REFERENCES account (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_as_ci;

CREATE TABLE word_item (
    id                  BIGINT      NOT NULL AUTO_INCREMENT,
    word_set_id         BIGINT      NOT NULL,
    word_id             BIGINT      NOT NULL,
    question_kind       VARCHAR(30) NOT NULL,
    switched_to_meaning BOOLEAN     NOT NULL,
    choices             JSON        NOT NULL,
    -- 문제를 만들 때 정한 정답 기호. 답을 내기 전 응답에 넣지 않는다
    answer              VARCHAR(30) NOT NULL,
    -- 풀기 전에는 아래가 모두 비어 있다
    choice              VARCHAR(30) NULL,
    is_correct          BOOLEAN     NULL,
    elapsed_ms          BIGINT      NULL,
    answered_at         DATETIME(6) NULL,
    next_review_on      DATE        NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_word_item_set_word (word_set_id, word_id),
    CONSTRAINT fk_word_item_set FOREIGN KEY (word_set_id) REFERENCES word_set (id),
    CONSTRAINT fk_word_item_word FOREIGN KEY (word_id) REFERENCES word (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_as_ci;

CREATE TABLE word_review (
    id             BIGINT NOT NULL AUTO_INCREMENT,
    account_id     BIGINT NOT NULL,
    word_id        BIGINT NOT NULL,
    stage          INT    NOT NULL,
    next_review_on DATE   NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_word_review_account_word (account_id, word_id),
    KEY ix_word_review_account_next (account_id, next_review_on),
    CONSTRAINT fk_word_review_account FOREIGN KEY (account_id) REFERENCES account (id),
    CONSTRAINT fk_word_review_word FOREIGN KEY (word_id) REFERENCES word (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_as_ci;

CREATE TABLE pilot_weekly_metric (
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    week_start    DATE         NOT NULL,
    metric        VARCHAR(100) NOT NULL,
    numerator     INT          NOT NULL,
    denominator   INT          NOT NULL,
    person_count  INT          NOT NULL,
    calculated_at DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_pilot_weekly_metric_week_metric (week_start, metric)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_as_ci;

-- D04 ai --------------------------------------------------------------------

CREATE TABLE ai_report (
    id                       BIGINT       NOT NULL AUTO_INCREMENT,
    account_id               BIGINT       NOT NULL,
    kind                     VARCHAR(30)  NOT NULL,
    -- 종류에 따라 세트나 계획을 가리켜 외래키를 걸지 않는다
    target_id                BIGINT       NOT NULL,
    report_date              DATE         NOT NULL,
    status                   VARCHAR(30)  NOT NULL,
    fixed_text_json          JSON         NOT NULL,
    result_json              JSON         NULL,
    fail_reason              VARCHAR(30)  NULL,
    goal_changed_at_snapshot DATETIME(6)  NULL,
    consented_at_snapshot    DATETIME(6)  NULL,
    model                    VARCHAR(100) NULL,
    -- 넣은 것과 나온 것의 값이 달라 따로 센다
    input_token_count        INT          NULL,
    output_token_count       INT          NULL,
    latency_ms               BIGINT       NULL,
    created_at               DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_ai_report_kind_target (kind, target_id),
    KEY ix_ai_report_account_kind_date (account_id, kind, report_date),
    CONSTRAINT fk_ai_report_account FOREIGN KEY (account_id) REFERENCES account (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_as_ci;

-- 로그인 세션 ----------------------------------------------------------------
-- Spring Session 4.2.0의 schema-mysql.sql을 그대로 옮겼다 (D-076). 고치지 않는다.
-- PRINCIPAL_NAME에는 계정 번호를 넣는다.

CREATE TABLE SPRING_SESSION (
	PRIMARY_ID CHAR(36) NOT NULL,
	SESSION_ID CHAR(36) NOT NULL,
	CREATION_TIME BIGINT NOT NULL,
	LAST_ACCESS_TIME BIGINT NOT NULL,
	MAX_INACTIVE_INTERVAL INT NOT NULL,
	EXPIRY_TIME BIGINT NOT NULL,
	PRINCIPAL_NAME VARCHAR(100),
	CONSTRAINT SPRING_SESSION_PK PRIMARY KEY (PRIMARY_ID)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;

CREATE UNIQUE INDEX SPRING_SESSION_IX1 ON SPRING_SESSION (SESSION_ID);
CREATE INDEX SPRING_SESSION_IX2 ON SPRING_SESSION (EXPIRY_TIME);
CREATE INDEX SPRING_SESSION_IX3 ON SPRING_SESSION (PRINCIPAL_NAME);

CREATE TABLE SPRING_SESSION_ATTRIBUTES (
	SESSION_PRIMARY_ID CHAR(36) NOT NULL,
	ATTRIBUTE_NAME VARCHAR(200) NOT NULL,
	ATTRIBUTE_BYTES BLOB NOT NULL,
	CONSTRAINT SPRING_SESSION_ATTRIBUTES_PK PRIMARY KEY (SESSION_PRIMARY_ID, ATTRIBUTE_NAME),
	CONSTRAINT SPRING_SESSION_ATTRIBUTES_FK FOREIGN KEY (SESSION_PRIMARY_ID) REFERENCES SPRING_SESSION(PRIMARY_ID) ON DELETE CASCADE
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;
