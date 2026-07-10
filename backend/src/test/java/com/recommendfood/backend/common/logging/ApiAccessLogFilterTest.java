package com.recommendfood.backend.common.logging;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;

@ExtendWith(OutputCaptureExtension.class)
class ApiAccessLogFilterTest {

    private static final Logger TEST_LOG = LoggerFactory.getLogger(ApiAccessLogFilterTest.class);

    private final ApiAccessLogFilter filter = new ApiAccessLogFilter();

    @DisplayName("요청 헤더의 request id를 응답 헤더로 반환한다")
    @Test
    void usesIncomingRequestIdAndReturnsItInResponseHeader() throws ServletException, IOException {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/foods");
        request.addHeader(ApiAccessLogFilter.REQUEST_ID_HEADER, " request-123 ");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, new MockFilterChain());

        assertThat(response.getHeader(ApiAccessLogFilter.REQUEST_ID_HEADER)).isEqualTo("request-123");
        assertThat(MDC.get(ApiAccessLogFilter.REQUEST_ID_MDC_KEY)).isNull();
    }

    @DisplayName("공백 request id는 새 request id로 교체한다")
    @Test
    void replacesBlankIncomingRequestId() throws ServletException, IOException {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/foods");
        request.addHeader(ApiAccessLogFilter.REQUEST_ID_HEADER, "   ");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, new MockFilterChain());

        assertThat(response.getHeader(ApiAccessLogFilter.REQUEST_ID_HEADER))
                .isNotBlank()
                .isNotEqualTo("   ");
        assertThat(MDC.get(ApiAccessLogFilter.REQUEST_ID_MDC_KEY)).isNull();
    }

    @DisplayName("요청 헤더에 request id가 없으면 새 request id를 생성한다")
    @Test
    void createsRequestIdWhenIncomingRequestIdIsMissing() throws ServletException, IOException {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/auth/sso/google/login");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, new MockFilterChain());

        assertThat(response.getHeader(ApiAccessLogFilter.REQUEST_ID_HEADER))
                .isNotBlank()
                .isNotEqualTo("null");
        assertThat(MDC.get(ApiAccessLogFilter.REQUEST_ID_MDC_KEY)).isNull();
    }

    @DisplayName("줄 바꿈이 포함된 request id는 새 request id로 교체한다")
    @Test
    void replacesUnsafeIncomingRequestId() throws ServletException, IOException {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/foods/search");
        request.addHeader(ApiAccessLogFilter.REQUEST_ID_HEADER, "unsafe\nrequest");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, new MockFilterChain());

        assertThat(response.getHeader(ApiAccessLogFilter.REQUEST_ID_HEADER))
                .isNotBlank()
                .isNotEqualTo("unsafe\nrequest");
        assertThat(MDC.get(ApiAccessLogFilter.REQUEST_ID_MDC_KEY)).isNull();
    }

    @DisplayName("캐리지 리턴이 포함된 request id는 새 request id로 교체한다")
    @Test
    void replacesRequestIdContainingCarriageReturn() throws ServletException, IOException {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/foods/search");
        request.addHeader(ApiAccessLogFilter.REQUEST_ID_HEADER, "unsafe\rrequest");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, new MockFilterChain());

        assertThat(response.getHeader(ApiAccessLogFilter.REQUEST_ID_HEADER))
                .isNotBlank()
                .isNotEqualTo("unsafe\rrequest");
        assertThat(MDC.get(ApiAccessLogFilter.REQUEST_ID_MDC_KEY)).isNull();
    }

    @DisplayName("길이 제한을 초과한 request id는 새 request id로 교체한다")
    @Test
    void replacesTooLongIncomingRequestId() throws ServletException, IOException {
        String tooLongRequestId = "a".repeat(101);
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/foods/search");
        request.addHeader(ApiAccessLogFilter.REQUEST_ID_HEADER, tooLongRequestId);
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, new MockFilterChain());

        assertThat(response.getHeader(ApiAccessLogFilter.REQUEST_ID_HEADER))
                .isNotBlank()
                .isNotEqualTo(tooLongRequestId);
        assertThat(MDC.get(ApiAccessLogFilter.REQUEST_ID_MDC_KEY)).isNull();
    }

    @DisplayName("필터 체인 처리 중 MDC에 request id를 유지한다")
    @Test
    void keepsRequestIdInMdcWhileFilterChainIsRunning() throws ServletException, IOException {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/foods");
        request.addHeader(ApiAccessLogFilter.REQUEST_ID_HEADER, "request-123");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain filterChain = (servletRequest, servletResponse) -> {
            assertThat(MDC.get(ApiAccessLogFilter.REQUEST_ID_MDC_KEY)).isEqualTo("request-123");
            ((MockHttpServletResponse) servletResponse).setStatus(201);
        };

        filter.doFilter(request, response, filterChain);

        assertThat(response.getStatus()).isEqualTo(201);
        assertThat(MDC.get(ApiAccessLogFilter.REQUEST_ID_MDC_KEY)).isNull();
    }

    @DisplayName("X-Forwarded-For 첫 번째 IP를 access log에 남긴다")
    @Test
    void logsFirstForwardedForIp(CapturedOutput output) throws ServletException, IOException {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/foods");
        request.addHeader(ApiAccessLogFilter.REQUEST_ID_HEADER, "request-123");
        request.addHeader("X-Forwarded-For", "203.0.113.10, 198.51.100.20");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, new MockFilterChain());

        assertThat(output).contains("clientIp=203.0.113.10");
    }

    @DisplayName("X-Forwarded-For가 공백이면 remote address를 access log에 남긴다")
    @Test
    void logsRemoteAddrWhenForwardedForIsBlank(CapturedOutput output) throws ServletException, IOException {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/foods");
        request.setRemoteAddr("198.51.100.30");
        request.addHeader("X-Forwarded-For", "   ");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, new MockFilterChain());

        assertThat(output).contains("clientIp=198.51.100.30");
    }

    @DisplayName("필터의 요청 시작 로그를 실제 로직 로그보다 먼저 남긴다")
    @Test
    void logsRequestStartedBeforeFilterChainLog(CapturedOutput output) throws ServletException, IOException {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/foods");
        request.addHeader(ApiAccessLogFilter.REQUEST_ID_HEADER, "request-123");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain filterChain = (servletRequest, servletResponse) -> TEST_LOG.info("handler log");

        filter.doFilter(request, response, filterChain);

        String logs = output.toString();
        assertThat(logs).contains("API request started.");
        assertThat(logs).contains("handler log");
        assertThat(logs).contains("API request completed.");
        assertThat(logs.indexOf("API request started.")).isLessThan(logs.indexOf("handler log"));
        assertThat(logs.indexOf("handler log")).isLessThan(logs.indexOf("API request completed."));
    }
}
