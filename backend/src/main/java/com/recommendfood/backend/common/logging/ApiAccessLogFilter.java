package com.recommendfood.backend.common.logging;

import static com.recommendfood.common.utils.TextUtils.isBlank;

import java.io.IOException;
import java.util.UUID;

import org.slf4j.MDC;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;

/**
 * API 요청 단위의 access log와 추적용 request id를 처리하는 필터.
 *
 * <p>클라이언트가 {@code X-Request-Id} 헤더를 전달하면 해당 값을 재사용하고, 값이 없거나 로그 안전성에
 * 문제가 있는 경우 새 UUID를 생성한다. 결정된 request id는 응답 헤더와 MDC에 저장되어 같은 요청에서
 * 발생하는 애플리케이션 로그를 연관 지을 수 있다.</p>
 */
@Slf4j
@Component
public class ApiAccessLogFilter extends OncePerRequestFilter {

    static final String REQUEST_ID_HEADER = "X-Request-Id";
    static final String REQUEST_ID_MDC_KEY = "requestId";

    private static final int MAX_REQUEST_ID_LENGTH = 100;
    private static final long SLOW_REQUEST_THRESHOLD_MS = 1_000;

    /**
     * HTTP 요청에 대해 필터링 로직을 수행한다. 요청 단위로 request id를 생성 및 관리하며,
     * API 호출 정보를 로깅하고 응답 헤더에 request id를 추가한다.
     *
     * @param request 현재 요청의 {@link HttpServletRequest} 객체.
     * @param response 현재 요청에 대한 {@link HttpServletResponse} 객체.
     * @param filterChain 요청을 다음 필터나 서블릿으로 전달하기 위한 {@link FilterChain} 객체.
     * @throws ServletException 필터 처리 중 서블릿 관련 예외가 발생할 경우.
     * @throws IOException 필터 처리 중 I/O 예외가 발생할 경우.
     */
    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        String requestId = resolveRequestId(request);
        long startedAt = System.currentTimeMillis();

        MDC.put(REQUEST_ID_MDC_KEY, requestId);
        response.setHeader(REQUEST_ID_HEADER, requestId);
        log.info("API request started. requestId={}, method={}, uri={}, clientIp={}, userAgent={}",
                requestId,
                request.getMethod(),
                request.getRequestURI(),
                clientIp(request),
                request.getHeader("User-Agent")
        );
        try {
            filterChain.doFilter(request, response);
        } finally {
            long durationMs = System.currentTimeMillis() - startedAt;
            logCompletedRequest(request, response, requestId, durationMs);
            MDC.remove(REQUEST_ID_MDC_KEY);
        }
    }

    /**
     * 완료된 API 요청을 상태 코드와 처리 시간에 맞는 로그 레벨로 기록한다.
     *
     * <p>5xx 응답은 ERROR, 4xx 응답과 기준 시간을 초과한 요청은 WARN,
     * 그 외 요청은 INFO 레벨로 기록한다.</p>
     *
     * @param request 완료된 HTTP 요청.
     * @param response 반환된 HTTP 응답.
     * @param requestId 요청과 서버 로그를 연결하는 식별자.
     * @param durationMs 요청 처리 시간(밀리초).
     */
    private void logCompletedRequest(
            HttpServletRequest request,
            HttpServletResponse response,
            String requestId,
            long durationMs
    ) {
        int status = response.getStatus();
        Object[] arguments = {
                requestId,
                request.getMethod(),
                request.getRequestURI(),
                status,
                durationMs,
                clientIp(request),
                request.getHeader("User-Agent")
        };
        String message = "API request completed. requestId={}, method={}, uri={}, status={}, durationMs={}, clientIp={}, userAgent={}";
        if (status >= 500) {
            log.error(message, arguments);
        } else if (status >= 400 || durationMs >= SLOW_REQUEST_THRESHOLD_MS) {
            log.warn(message, arguments);
        } else {
            log.info(message, arguments);
        }
    }

    /**
     * HTTP 요청의 {@code X-Request-Id} 헤더 값을 해석하여 유효한 request id를 반환한다.
     *
     * <p>요청 헤더에 request id 값이 없거나 공백인 경우, 또는 값이 길이 초과 또는 줄 바꿈 문자를 포함할 경우
     * 새로운 UUID를 생성하여 반환한다. 그렇지 않으면 요청 헤더에서 받은 값의 앞뒤 공백을 제거한 값을 반환한다.</p>
     *
     * @param request 현재 요청의 {@link HttpServletRequest} 객체.
     * @return 유효한 request id 문자열. 제공된 값이 없거나 잘못된 경우 새로 생성된 UUID 값을 반환.
     */
    private String resolveRequestId(HttpServletRequest request) {
        String requestId = request.getHeader(REQUEST_ID_HEADER);
        if (isBlank(requestId)) {
            return UUID.randomUUID().toString();
        }

        String normalized = requestId.trim();
        if (normalized.length() > MAX_REQUEST_ID_LENGTH || containsLineBreak(normalized)) {
            return UUID.randomUUID().toString();
        }
        return normalized;
    }

    /**
     * 주어진 문자열에 줄 바꿈 문자가 포함되어 있는지 여부를 확인한다.
     *
     * @param value 줄 바꿈 문자가 포함되어 있는지 검사할 문자열. {@code null}일 경우, 검사에서 제외된다.
     * @return 문자열에 줄 바꿈 문자가 포함되어 있으면 {@code true}, 그렇지 않으면 {@code false}.
     */
    private boolean containsLineBreak(String value) {
        return value.indexOf('\n') >= 0 || value.indexOf('\r') >= 0;
    }

    /**
     * HTTP 요청의 클라이언트 IP를 반환한다.
     *
     * <p>요청 헤더에서 {@code X-Forwarded-For} 값을 우선적으로 확인하며,
     * 값이 유효한 경우 첫 번째 IP 주소를 반환한다. 만약 해당 헤더가 없거나 비어 있는 경우
     * 기본적으로 {@link HttpServletRequest#getRemoteAddr()}에서 제공하는 값을 반환한다.</p>
     *
     * @param request 클라이언트 IP를 추출할 {@link HttpServletRequest} 객체.
     * @return 요청의 클라이언트 IP 주소 문자열. {@code X-Forwarded-For} 헤더가 없거나 값이 비어 있으면
     * {@code getRemoteAddr()} 메서드에서 반환된 값.
     */
    private String clientIp(HttpServletRequest request) {
        String forwardedFor = request.getHeader("X-Forwarded-For");
        if (!isBlank(forwardedFor)) {
            return forwardedFor.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
