package com.recommendfood.backend.common.localization;

import java.util.Collections;

import org.springframework.http.HttpHeaders;
import org.springframework.web.servlet.HandlerInterceptor;


import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/** 요청 언어를 협상하고 응답 언어와 캐시 변형 헤더를 설정한다. */
public class ContentLanguageInterceptor implements HandlerInterceptor {
    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if ("OPTIONS".equals(request.getMethod())) {
            return true;
        }
        var language = ContentLanguageResolver.resolve(
                String.join(",", Collections.list(request.getHeaders(HttpHeaders.ACCEPT_LANGUAGE)))
        );
        request.setAttribute(ContentLanguageResolver.REQUEST_ATTRIBUTE, language);
        response.setHeader(HttpHeaders.CONTENT_LANGUAGE, language.tag());
        response.addHeader(HttpHeaders.VARY, HttpHeaders.ACCEPT_LANGUAGE);
        return true;
    }
}
