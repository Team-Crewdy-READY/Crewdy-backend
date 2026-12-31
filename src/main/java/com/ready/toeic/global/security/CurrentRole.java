package com.ready.toeic.global.security;

import java.util.Optional;

/** 계정의 지금 역할을 묻는다. global은 도메인을 부를 수 없어 account가 구현한다 (#171). 요청마다 부르므로 가볍게 만든다. */
public interface CurrentRole {

    /** 계정이 없으면 빈 값 */
    Optional<Role> find(long accountId);
}
