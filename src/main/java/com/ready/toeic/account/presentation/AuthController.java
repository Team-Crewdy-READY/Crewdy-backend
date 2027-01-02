package com.ready.toeic.account.presentation;

import com.ready.toeic.account.application.service.Consent;
import com.ready.toeic.account.application.service.ConsentService;
import com.ready.toeic.account.application.service.EmailCodeService;
import com.ready.toeic.account.application.service.LoginService;
import com.ready.toeic.account.application.service.Me;
import com.ready.toeic.account.application.service.MeService;
import com.ready.toeic.account.application.service.PasswordResetService;
import com.ready.toeic.account.application.service.SignupService;
import com.ready.toeic.account.presentation.dto.EmailCodeRequest;
import com.ready.toeic.account.presentation.dto.LoginRequest;
import com.ready.toeic.account.presentation.dto.MeResponse;
import com.ready.toeic.account.presentation.dto.PasswordResetCodeRequest;
import com.ready.toeic.account.presentation.dto.PasswordResetRequest;
import com.ready.toeic.account.presentation.dto.SignupRequest;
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
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "가입·로그인")
@RestController
@RequestMapping("/api/auth")
class AuthController {

    private final ConsentService consents;
    private final EmailCodeService emailCodes;
    private final SignupService signups;
    private final PasswordResetService resets;
    private final LoginService logins;
    private final MeService mes;
    private final LoginSession session;

    AuthController(ConsentService consents, EmailCodeService emailCodes, SignupService signups, PasswordResetService resets,
            LoginService logins, MeService mes, LoginSession session) {
        this.consents = consents;
        this.emailCodes = emailCodes;
        this.signups = signups;
        this.resets = resets;
        this.logins = logins;
        this.mes = mes;
        this.session = session;
    }

    @Operation(summary = "지금 쓰는 동의의 글과 버전")
    @GetMapping("/consent")
    Consent consent() {
        return consents.current();
    }

    @Operation(summary = "가입할 인증번호 보내기", description = "이미 가입한 이메일이어도 응답이 같다. 이메일마다 1분에 1번, 하루 10번")
    @ApiResponse(responseCode = "204", description = "보냄")
    @ApiResponse(responseCode = "400", description = "INVALID_INPUT", content = {})
    @ApiResponse(responseCode = "403", description = "CSRF_INVALID", content = {})
    @ApiResponse(responseCode = "429", description = "TOO_MANY_ATTEMPTS, MAIL_LIMIT_REACHED", content = {})
    @PostMapping("/email-codes")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void sendSignupCode(@Valid @RequestBody EmailCodeRequest body, HttpServletRequest request) {
        emailCodes.sendForSignup(body.email(), body.consentVersion(), request.getRemoteAddr());
    }

    @Operation(summary = "가입", description = "가입하면 로그인된 상태가 된다")
    @ApiResponse(responseCode = "201", description = "가입하고 로그인됨")
    @ApiResponse(responseCode = "400", description = "INVALID_INPUT, INVALID_EMAIL_CODE, EXPIRED_EMAIL_CODE", content = {})
    @ApiResponse(responseCode = "403", description = "CSRF_INVALID", content = {})
    @ApiResponse(responseCode = "409", description = "EMAIL_TAKEN", content = {})
    @ApiResponse(responseCode = "429", description = "TOO_MANY_ATTEMPTS", content = {})
    @PostMapping("/signup")
    @ResponseStatus(HttpStatus.CREATED)
    MeResponse signup(@Valid @RequestBody SignupRequest body, HttpServletRequest request, HttpServletResponse response) {
        return start(signups.signup(body.name(), body.email(), body.password(), body.emailCode(), body.consentVersion(), body.aiConsent()),
                request, response);
    }

    @Operation(summary = "비밀번호를 다시 정할 인증번호 보내기", description = "없는 이메일이어도 응답이 같다. 이메일마다 1분에 1번, 하루 10번")
    @ApiResponse(responseCode = "204", description = "보냄")
    @ApiResponse(responseCode = "400", description = "INVALID_INPUT", content = {})
    @ApiResponse(responseCode = "403", description = "CSRF_INVALID", content = {})
    @ApiResponse(responseCode = "429", description = "TOO_MANY_ATTEMPTS, MAIL_LIMIT_REACHED", content = {})
    @PostMapping("/password-resets")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void sendResetCode(@Valid @RequestBody PasswordResetCodeRequest body, HttpServletRequest request) {
        emailCodes.sendForReset(body.email(), request.getRemoteAddr());
    }

    @Operation(summary = "비밀번호 다시 정하기", description = "그 계정의 모든 기기를 로그아웃한다")
    @ApiResponse(responseCode = "204", description = "바꿈. 다시 로그인한다")
    @ApiResponse(responseCode = "400", description = "INVALID_INPUT, INVALID_EMAIL_CODE, EXPIRED_EMAIL_CODE", content = {})
    @ApiResponse(responseCode = "403", description = "CSRF_INVALID", content = {})
    @ApiResponse(responseCode = "429", description = "TOO_MANY_ATTEMPTS", content = {})
    @PutMapping("/password-resets")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void resetPassword(@Valid @RequestBody PasswordResetRequest body) {
        session.endAll(resets.reset(body.email(), body.emailCode(), body.newPassword()));
    }

    @Operation(summary = "로그인", description = "1~4번째로 틀리면 401, 5번째부터 429와 Retry-After. 한 IP에서 10분에 100번을 넘거나 로그인이 몰려도 429")
    @ApiResponse(responseCode = "200", description = "로그인됨")
    @ApiResponse(responseCode = "400", description = "INVALID_INPUT", content = {})
    @ApiResponse(responseCode = "401", description = "LOGIN_FAILED", content = {})
    @ApiResponse(responseCode = "403", description = "CSRF_INVALID", content = {})
    @ApiResponse(responseCode = "429", description = "TOO_MANY_ATTEMPTS", content = {})
    @PostMapping("/login")
    MeResponse login(@Valid @RequestBody LoginRequest body, HttpServletRequest request, HttpServletResponse response) {
        LoginService.Verified verified = logins.login(body.email(), body.password(), request.getRemoteAddr());
        MeResponse me = start(verified.accountId(), request, response);
        try {
            logins.requireUnchanged(verified);
        } catch (RuntimeException e) {
            session.end(request, response);
            throw e;
        }
        return me;
    }

    private MeResponse start(long accountId, HttpServletRequest request, HttpServletResponse response) {
        Me me = mes.get(accountId);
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
