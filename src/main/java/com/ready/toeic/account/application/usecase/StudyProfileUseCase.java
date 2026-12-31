package com.ready.toeic.account.application.usecase;

/** 다른 도메인이 계정에 묻는 것 (I01). userId는 로그인 세션에서만 얻는다. 계정이 없으면 401이다. */
public interface StudyProfileUseCase {

    StudyProfile getStudyProfile(long userId);

    /**
     * 계정 행을 잠근다. 부르는 쪽의 트랜잭션 안에서만 쓰고, 끝날 때 풀린다.
     * 트랜잭션에서 가장 먼저 부른다. 먼저 읽은 값이 있으면 잠근 뒤에도 옛 값이 보인다.
     */
    void lockAccount(long userId);
}
