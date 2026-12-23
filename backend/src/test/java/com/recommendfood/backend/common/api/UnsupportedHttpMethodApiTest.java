package com.recommendfood.backend.common.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.recommendfood.backend.common.logging.ApiAccessLogFilter;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

class UnsupportedHttpMethodApiTest {

    private final Logger root = (Logger) LoggerFactory.getLogger(Logger.ROOT_LOGGER_NAME);
    private final ListAppender<ILoggingEvent> logs = new ListAppender<>();
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        logs.start();
        root.addAppender(logs);
        mvc = MockMvcBuilders.standaloneSetup(new TestController())
                .setControllerAdvice(new GlobalExceptionHandler())
                .addFilters(new ApiAccessLogFilter())
                .build();
    }

    @AfterEach
    void tearDown() {
        root.detachAppender(logs);
        logs.stop();
    }

    @ParameterizedTest
    @EnumSource(UnsupportedMethod.class)
    void unsupportedMethodReturns405WithOneWarning(UnsupportedMethod method) throws Exception {
        mvc.perform(request(HttpMethod.valueOf(method.name()), "/account-deletion/google")
                        .header("X-Request-Id", "method-test"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(header().string("Allow", "POST"))
                .andExpect(header().string("X-Request-Id", "method-test"))
                .andExpect(jsonPath("$.status").value(405))
                .andExpect(jsonPath("$.error").value("Method Not Allowed"))
                .andExpect(jsonPath("$.message").value("Method not allowed."))
                .andExpect(jsonPath("$.requestId").value("method-test"))
                .andExpect(jsonPath("$.fields").isEmpty());

        assertThat(logs.list).noneMatch(event -> event.getLevel() == Level.ERROR);
        assertThat(logs.list.stream().filter(event -> event.getLevel() == Level.WARN).toList())
                .singleElement().satisfies(event -> {
                    assertThat(event.getLoggerName()).isEqualTo(ApiAccessLogFilter.class.getName());
                    assertThat(event.getFormattedMessage()).contains("status=405", "requestId=method-test");
                    assertThat(event.getThrowableProxy()).isNull();
                });
    }

    @Test
    void supportedMethodStillReachesController() throws Exception {
        mvc.perform(post("/account-deletion/google"))
                .andExpect(status().isOk());
        assertThat(logs.list).noneMatch(event -> event.getLevel().isGreaterOrEqual(Level.WARN));
    }

    @Test
    void unexpectedFailureStillReturns500AndLogsError() throws Exception {
        mvc.perform(get("/failure"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.message").value("Internal server error."));
        assertThat(logs.list).anyMatch(event -> event.getLevel() == Level.ERROR
                && event.getLoggerName().equals(GlobalExceptionHandler.class.getName())
                && event.getThrowableProxy() != null);
        assertThat(logs.list).anyMatch(event -> event.getLevel() == Level.ERROR
                && event.getFormattedMessage().contains("status=500"));
    }

    enum UnsupportedMethod { GET, PUT, PATCH, DELETE }

    @RestController
    static class TestController {
        @PostMapping("/account-deletion/google")
        String postOnly() {
            return "ok";
        }

        @GetMapping("/failure")
        String fail() {
            throw new IllegalStateException("test failure");
        }
    }
}
