package com.ready.toeic.global.logging;

import ch.qos.logback.classic.pattern.ThrowableHandlingConverter;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.IThrowableProxy;

/** 예외의 종류와 위치만 남긴다. 예외의 글에는 이메일이나 답 같은 값이 섞일 수 있다 (개발규칙 5장). */
public class SafeStackTraceConverter extends ThrowableHandlingConverter {

    @Override
    public String convert(ILoggingEvent event) {
        StringBuilder text = new StringBuilder();
        for (IThrowableProxy e = event.getThrowableProxy(); e != null && !e.isCyclic(); e = e.getCause()) {
            text.append(text.isEmpty() ? "" : "Caused by: ").append(e.getClassName()).append('\n');
            int own = e.getStackTraceElementProxyArray().length - e.getCommonFrames();
            for (int i = 0; i < own; i++) {
                text.append('\t').append(e.getStackTraceElementProxyArray()[i].getSTEAsString()).append('\n');
            }
        }
        return text.toString();
    }
}
