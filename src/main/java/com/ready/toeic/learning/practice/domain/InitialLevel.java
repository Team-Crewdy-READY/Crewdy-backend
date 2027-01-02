package com.ready.toeic.learning.practice.domain;

/** 목표 점수로 정하는 처음 수준 (기획안 5-9). 구하는 곳은 여기 하나다. */
public final class InitialLevel {

    private InitialLevel() {
    }

    /** @param targetScore 목표가 없으면 null */
    public static int of(Integer targetScore) {
        if (targetScore == null) {
            return 3;
        }
        if (targetScore < 700) {
            return 2;
        }
        return targetScore < 800 ? 3 : 4;
    }
}
