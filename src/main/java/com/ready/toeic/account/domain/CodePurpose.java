package com.ready.toeic.account.domain;

/** 인증번호의 쓰임. 가입용 번호로 재설정할 수 없고 그 반대도 같다. 하루 한도도 이 이름으로 센다 (D-094) */
public enum CodePurpose {
    SIGNUP,
    RESET
}
