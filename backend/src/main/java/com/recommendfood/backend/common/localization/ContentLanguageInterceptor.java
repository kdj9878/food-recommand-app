package com.recommendfood.backend.common.localization;

import java.util.Collections;

import org.springframework.http.HttpHeaders;
import org.springframework.web.servlet.HandlerInterceptor;

import com.recommendfood.common.localization.ContentLanguage;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/** 준비 전 일본어 요청의 한국어 콘텐츠 제공과 Controller 부작용을 방지한다. */
public class ContentLanguageInterceptor implements HandlerInterceptor {
    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if ("OPTIONS".equals(request.getMethod())) {
            return true;
        }
        ContentLanguage language = ContentLanguageResolver.resolve(
                String.join(",", Collections.list(request.getHeaders(HttpHeaders.ACCEPT_LANGUAGE)))
        );
        request.setAttribute(ContentLanguageResolver.REQUEST_ATTRIBUTE, language);
        response.setHeader(HttpHeaders.CONTENT_LANGUAGE, language.tag());
        response.addHeader(HttpHeaders.VARY, HttpHeaders.ACCEPT_LANGUAGE);
        if (language == ContentLanguage.JAPANESE) {
            // 검수본 게시·정책·앱 준비 전에는 설정만으로 일본어 서비스를 활성화하지 않는 단계적 배포
            response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
            throw new ContentLanguageUnavailableException();
        }
        return true;
    }
}
