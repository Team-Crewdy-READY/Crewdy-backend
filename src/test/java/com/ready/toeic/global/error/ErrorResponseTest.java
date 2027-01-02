package com.ready.toeic.global.error;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ready.toeic.global.SecurityTestConfig;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.io.IOException;
import java.net.SocketTimeoutException;
import java.sql.SQLException;
import java.time.Duration;
import java.util.List;
import org.apache.catalina.connector.ClientAbortException;
import org.apache.coyote.BadRequestException;
import org.apache.tomcat.util.http.InvalidParameterException;
import org.apache.tomcat.util.http.fileupload.FileUploadException;
import org.apache.tomcat.util.http.fileupload.MultipartStream.IllegalBoundaryException;
import org.apache.tomcat.util.http.fileupload.MultipartStream.MalformedStreamException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageNotWritableException;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartException;

/** 상태마다 오류 응답의 모양이 같은지 본다. 권한표에 있는 학습자 주소를 빌려 쓴다. */
@WebMvcTest(controllers = ErrorResponseTest.Api.class)
@Import({SecurityTestConfig.class, ErrorResponseTest.Api.class})
@ExtendWith(OutputCaptureExtension.class)
class ErrorResponseTest {

    @Autowired
    MockMvc mvc;

    @Test
    @DisplayName("[API 1-6] 값이 틀리면 400이고 틀린 칸을 모두 fields에 넣는다")
    void 틀린_칸을_모두_알린다() throws Exception {
        // 칸의 순서는 정해져 있지 않아 순서를 빼고 비교한다
        mvc.perform(answer("{\"count\": 31}").with(user("12").roles("LEARNER"))).andExpect(status().isBadRequest()).andExpect(content().json("""
                {"code":"INVALID_INPUT","message":"입력한 내용을 확인해 주세요.",
                 "fields":[{"name":"count","message":"30 이하로 골라 주세요."},{"name":"choice","message":"널이어서는 안됩니다"}]}""", JsonCompareMode.LENIENT));
    }

    @Test
    @DisplayName("[API 1-6] 읽지 못한 값이 있으면 그 칸 하나만 넣는다")
    void 읽지_못한_칸_하나만_알린다() throws Exception {
        String count = "{\"code\":\"INVALID_INPUT\",\"message\":\"입력한 내용을 확인해 주세요.\",\"fields\":[{\"name\":\"%s\",\"message\":\"값의 형식이 맞지 않아요.\"}]}";
        expect(answer("{\"count\": \"many\"}"), 400, count.formatted("count"));
        expect(answer("{\"count\": 1, \"choice\": \"A\", \"parts\": [{\"part\": \"x\"}]}"), 400, count.formatted("parts[0].part"));
        expect(get("/api/answers/abc"), 400, count.formatted("answerId"));
        expect(get("/api/answers").param("size", "x"), 400, count.formatted("size"));
    }

    @Test
    @DisplayName("[API 1-2] 주소의 값이 범위를 벗어나거나 빠지면 400이다")
    void 주소의_값을_검사한다() throws Exception {
        String size = "{\"code\":\"INVALID_INPUT\",\"message\":\"입력한 내용을 확인해 주세요.\",\"fields\":[{\"name\":\"size\",\"message\":\"%s\"}]}";
        expect(get("/api/answers").param("size", "51"), 400, size.formatted("50까지예요."));
        expect(get("/api/answers"), 400, size.formatted("꼭 필요한 값이에요."));
        expect(answer("{"), 400, body("INVALID_INPUT", "입력한 내용을 확인해 주세요."));
    }

    @Test
    @DisplayName("[API 1-6] Tomcat이 읽지 못한 요청은 Tomcat이 정한 상태로 답한다")
    void 읽지_못한_요청의_상태를_지킨다() throws Exception {
        expect(get("/api/answers/413"), 413, body("FILE_TOO_LARGE", "파일이 너무 커요."));
    }

    @Test
    @DisplayName("[D-089] BaseException을 상속한 예외는 자기 코드로 나가고 ERROR 로그를 남기지 않는다")
    void 기능의_예외를_응답한다(CapturedOutput output) throws Exception {
        expect(get("/api/answers/409"), 409, body("ALREADY_ANSWERED", "이미 답을 낸 문제예요."));
        assertThat(output).doesNotContain("ERROR");
    }

    @Test
    @DisplayName("[API 1-7] 429는 남은 초를 올림해 Retry-After로 준다")
    void 남은_시간을_헤더로_준다() throws Exception {
        expect(get("/api/answers/429"), 429, body("TOO_MANY_ATTEMPTS", "잠시 뒤에 다시 시도해 주세요."));
        mvc.perform(get("/api/answers/429").with(user("12").roles("LEARNER"))).andExpect(header().string("Retry-After", "42"));
    }

    @Test
    @DisplayName("[API 1-6] 주소가 없으면 404, 메서드나 본문의 형식이 틀리면 405와 415다")
    void 없는_주소와_틀린_형식() throws Exception {
        expect(get("/api/nothing"), 404, body("NOT_FOUND", "찾을 수 없어요."));
        expect(post("/api/answers/1").with(csrf()), 405, body("UNSUPPORTED_REQUEST", "처리할 수 없는 요청이에요."));
        expect(post("/api/study/free").with(csrf()).contentType(MediaType.TEXT_PLAIN).content("x"), 415,
                body("UNSUPPORTED_REQUEST", "처리할 수 없는 요청이에요."));
    }

    @Test
    @DisplayName("[API 1-6] 500은 정해진 문장만 주고, 원인은 요청 번호와 함께 로그에 남는다")
    void 서버_오류는_안쪽을_보이지_않는다(CapturedOutput output) throws Exception {
        String id = expect(get("/api/answers/500"), 500, body("INTERNAL_ERROR", "잠시 뒤 다시 시도해 주세요."));
        assertThat(output.getOut().lines().filter(l -> l.contains("ERROR")).toList()).singleElement().asString()
                .contains(id, "12]", "java.lang.IllegalStateException").doesNotContain("select secret");
    }

    @Test
    @DisplayName("[API 1-6] 서버가 올린 파일을 저장하지 못하면 500과 ERROR 로그다. 깨진 파일과 끊긴 연결은 400이고 로그가 없다")
    void 올린_파일을_읽지_못한_까닭을_가른다(CapturedOutput output) {
        IOException disk = new IOException("No space left on device");
        for (IOException mine : List.of(new MalformedStreamException("ended"), new IllegalBoundaryException("boundary"), new FileUploadException("no boundary"),
                new FileUploadException("ended", new MalformedStreamException("ended")), new ClientAbortException(new IOException("reset")),
                new FileUploadException("read", new ClientAbortException(new SocketTimeoutException())), new BadRequestException("chunk"))) {
            assertThat(uploadFailed(mine)).as(mine.toString()).isEqualTo(400);
        }
        assertThat(uploadFailed(null)).isEqualTo(400);
        assertThat(output).doesNotContain("ERROR");

        assertThat(uploadFailed(disk)).isEqualTo(500);
        assertThat(uploadFailed(new FileUploadException("write", disk))).isEqualTo(500);
        assertThat(output.getOut().lines().filter(l -> l.contains("ERROR"))).hasSize(2).allMatch(l -> l.contains("MultipartException"));
    }

    private static int uploadFailed(Throwable cause) {
        return new GlobalExceptionHandler().handle(new MultipartException("upload", cause)).getStatusCode().value();
    }

    @Test
    @DisplayName("[개발규칙 5장] DB 오류의 글에 든 이메일은 로그에 남지 않는다")
    void DB_오류의_글은_로그에_없다(CapturedOutput output) throws Exception {
        expect(get("/api/answers/1062"), 500, body("INTERNAL_ERROR", "잠시 뒤 다시 시도해 주세요."));
        assertThat(output).contains("ErrorResponseTest$Api.answer").doesNotContain("learner@example.com");
        // 서버의 로그에는 예외의 글이 없어 이 한 줄에만 남는다
        assertThat(output.getOut().lines().filter(l -> l.contains("ERROR")).toList()).singleElement().asString()
                .contains("SQLState 23000", "오류 번호 1062");
    }

    @Test
    @DisplayName("[API 1-6] 주소와 본문을 함께 검사해도 fields에는 본문의 칸 이름이 들어간다")
    void 함께_검사해도_칸_이름이다() throws Exception {
        expect(post("/api/reviews/0/answer").with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"count\": 1}"), 400, """
                {"code":"INVALID_INPUT","message":"입력한 내용을 확인해 주세요.",
                 "fields":[{"name":"reviewId","message":"1부터예요."},{"name":"choice","message":"널이어서는 안됩니다"}]}""");
    }

    @Test
    @DisplayName("[API 1-6] JSON을 받지 않겠다는 요청에도 오류의 본문이 있다")
    void 다른_형식을_청해도_JSON이다() throws Exception {
        expect(get("/api/answers/409").accept(MediaType.TEXT_HTML), 409, body("ALREADY_ANSWERED", "이미 답을 낸 문제예요."));
        mvc.perform(get("/api/answers/409").accept(MediaType.TEXT_HTML)).andExpect(status().isUnauthorized())
                .andExpect(content().json(body("UNAUTHENTICATED", "다시 로그인해 주세요."), JsonCompareMode.STRICT));
    }

    @Test
    @DisplayName("[API 1-6] 응답을 쓰지 못한 것은 우리 오류다. 상대가 끊었을 때만 넘긴다")
    void 쓰지_못한_응답은_서버_오류다(CapturedOutput output) throws Exception {
        assertThat(new GlobalExceptionHandler().handle(new ClientAbortException(new IOException("Broken pipe")))).isNull();
        assertThat(output).doesNotContain("ERROR");

        expect(get("/api/answers/507"), 500, body("INTERNAL_ERROR", "잠시 뒤 다시 시도해 주세요."));
        assertThat(output).contains("ERROR", "HttpMessageNotWritableException");
    }

    @Test
    @DisplayName("[아키텍처 5장] 400, 401, 403, 404, 409는 ERROR 로그를 남기지 않는다")
    void 정상적인_거절은_ERROR가_아니다(CapturedOutput output) throws Exception {
        mvc.perform(answer("{").with(user("12").roles("LEARNER"))).andExpect(status().isBadRequest());
        mvc.perform(get("/api/answers/409")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/study/free").with(user("12").roles("LEARNER"))).andExpect(status().isForbidden());
        mvc.perform(get("/api/nothing").with(user("12").roles("LEARNER"))).andExpect(status().isNotFound());
        mvc.perform(get("/api/answers/409").with(user("12").roles("LEARNER"))).andExpect(status().isConflict());
        assertThat(output).doesNotContain("ERROR", "/api/nothing");
    }

    private static MockHttpServletRequestBuilder answer(String json) {
        return post("/api/study/free").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(json);
    }

    private static String body(String code, String message) {
        return "{\"code\":\"%s\",\"message\":\"%s\",\"fields\":[]}".formatted(code, message);
    }

    /** 학습자로 불러 상태와 본문 전체를 비교하고 요청 번호를 돌려준다 */
    private String expect(MockHttpServletRequestBuilder request, int status, String json) throws Exception {
        return mvc.perform(request.with(user("12").roles("LEARNER")))
                .andExpect(status().is(status))
                .andExpect(content().json(json, JsonCompareMode.STRICT))
                .andReturn().getResponse().getHeader("X-Request-Id");
    }

    record Request(@NotNull @Max(value = 30, message = "30 이하로 골라 주세요.") Integer count, @NotNull String choice, List<@Valid Part> parts) {
        record Part(int part) {
        }
    }

    enum TestErrorCode implements ErrorCode {
        ALREADY_ANSWERED;

        @Override
        public HttpStatus status() {
            return HttpStatus.CONFLICT;
        }

        @Override
        public String message() {
            return "이미 답을 낸 문제예요.";
        }
    }

    static class AlreadyAnsweredException extends BaseException {
        AlreadyAnsweredException() {
            super(TestErrorCode.ALREADY_ANSWERED);
        }
    }

    @RestController
    static class Api {

        @PostMapping(path = "/api/study/free", consumes = MediaType.APPLICATION_JSON_VALUE)
        void free(@Valid @RequestBody Request request) {
        }

        @PostMapping("/api/reviews/{reviewId}/answer")
        void review(@PathVariable @Min(value = 1, message = "1부터예요.") long reviewId, @Valid @RequestBody Request request) {
        }

        @GetMapping("/api/answers")
        void answers(@RequestParam @Max(value = 50, message = "50까지예요.") int size) {
        }

        @GetMapping("/api/answers/{answerId}")
        void answer(@PathVariable long answerId) {
            switch ((int) answerId) {
                case 409 -> throw new AlreadyAnsweredException();
                case 413 -> throw new InvalidParameterException("The request was too large", 413);
                case 429 -> throw new TooManyAttemptsException(Duration.ofMillis(41_001));
                case 507 -> throw new HttpMessageNotWritableException("Could not write JSON", new IOException("Broken pipe"));   // 우리가 부른 서버와 끊겨도 글이 같다
                case 1062 -> throw new DuplicateKeyException("insert", new SQLException("Duplicate entry 'learner@example.com'", "23000", 1062));
                default -> throw new IllegalStateException("select secret from account");
            }
        }
    }
}
