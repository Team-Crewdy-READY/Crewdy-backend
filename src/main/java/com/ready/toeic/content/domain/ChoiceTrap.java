package com.ready.toeic.content.domain;

/**
 * 그 보기를 고르는 이유 (D-106). 코드를 틀린 원인으로 바꾸는 규칙은 여기에만 둔다 (docs#172).
 * 강사가 확인하기 전의 목록이다. 코드나 원인을 바꾸면 {@link #VERSION}도 올린다.
 */
public enum ChoiceTrap {

    POS_ADV_ADJ(Cause.GRAMMAR),
    POS_ADV_NOUN(Cause.GRAMMAR),
    POS_NOUN_ADJ(Cause.GRAMMAR),
    POS_ADJ_ADV(Cause.GRAMMAR),
    POS_VERB(Cause.GRAMMAR),
    STRUCT_ORDER(Cause.GRAMMAR),
    STRUCT_VERB_COUNT(Cause.GRAMMAR),
    VERB_AGREEMENT(Cause.GRAMMAR),
    VERB_TENSE(Cause.GRAMMAR),
    VERB_VOICE(Cause.GRAMMAR),
    FORM_INF_GER(Cause.GRAMMAR),
    FORM_PARTICIPLE(Cause.GRAMMAR),
    PREP_TIME_PLACE(Cause.GRAMMAR),
    LINK_PREP_CONJ(Cause.GRAMMAR),
    LINK_RELATIVE(Cause.GRAMMAR),
    LINK_PAIR(Cause.GRAMMAR),
    PRON_CASE(Cause.GRAMMAR),
    DET_COUNT(Cause.GRAMMAR),
    LEX_COLLOCATION(Cause.VOCA),
    LEX_CONTEXT(Cause.VOCA),
    LEX_SIMILAR(Cause.TRAP),
    /** 이유를 모르거나 정답인 보기 */
    UNKNOWN(Cause.UNKNOWN);

    public static final String VERSION = "trap-1";

    private final Cause cause;

    ChoiceTrap(Cause cause) {
        this.cause = cause;
    }

    public Cause cause() {
        return cause;
    }

    public enum Cause { TRAP, VOCA, GRAMMAR, UNKNOWN }
}
