package com.recommendfood.backend.common.localization;

/** 아직 제공하지 않는 일본어 콘텐츠 요청을 기존 공통 오류 흐름으로 차단한다. */
public class ContentLanguageUnavailableException extends RuntimeException {
    public ContentLanguageUnavailableException() {
        super("日本語でのサービスは現在準備中です。しばらくしてからもう一度お試しください。");
    }
}
