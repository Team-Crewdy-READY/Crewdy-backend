package com.ready.toeic.account.presentation;

import com.ready.toeic.account.application.service.Consent;
import com.ready.toeic.account.application.service.ConsentService;
import com.ready.toeic.account.application.service.LoginService;
import com.ready.toeic.account.application.service.Me;
import com.ready.toeic.account.application.service.MeService;
import com.ready.toeic.account.presentation.dto.LoginRequest;
import com.ready.toeic.account.presentation.dto.MeResponse;
import com.ready.toeic.global.security.LoginSession;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "가입·로그인")
@RestController
@RequestMapping("/api/auth")
class AuthController {

    private final ConsentService consents;
    private final LoginService logins;
    private final MeService mes;
    private final LoginSession session;

    AuthController(ConsentService consents, LoginService logins, MeService mes, LoginSession session) {
        this.consents = consents;
        this.logins = logins;
        this.mes = mes;
        this.session = session;
    }

    @Operation(summary = "지금 쓰는 동의의 글과 버전")
    @GetMapping("/consent")
    Consent consent() {
        return consents.current();
    }

    @Operation(summary = "로그인", description = "1~4번째로 틀리면 401, 5번째부터 429와 Retry-After. 한 IP에서 10분에 100번을 넘거나 로그인이 몰려도 429")
    @ApiResponse(responseCode = "200", description = "로그인됨")
    @ApiResponse(responseCode = "400", description = "INVALID_INPUT", content = {})
    @ApiResponse(responseCode = "401", description = "LOGIN_FAILED", content = {})
    @ApiResponse(responseCode = "403", description = "CSRF_INVALID", content = {})
    @ApiResponse(responseCode = "429", description = "TOO_MANY_ATTEMPTS", content = {})
    @PostMapping("/login")
    MeResponse login(@Valid @RequestBody LoginRequest body, HttpServletRequest request, HttpServletResponse response) {
        Me me = mes.get(logins.login(body.email(), body.password(), request.getRemoteAddr()));
        session.start(me.account().getId(), me.account().getRole(), request, response);
        return MeResponse.of(me);
    }

    @Operation(summary = "로그아웃", description = "이 기기만 끝낸다")
    @ApiResponse(responseCode = "204", description = "로그아웃됨")
    @ApiResponse(responseCode = "401", description = "UNAUTHENTICATED", content = {})
    @ApiResponse(responseCode = "403", description = "CSRF_INVALID", content = {})
    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void logout(HttpServletRequest request, HttpServletResponse response) {
        session.end(request, response);
    }
}
