package com.recommendfood.backend.common.localization;

/** 요청에 필요한 일본어 검수본이 없을 때 기존 공통 오류 흐름으로 처리한다. */
public class ContentLanguageUnavailableException extends RuntimeException {
    public ContentLanguageUnavailableException() {
        super("日本語でのサービスは現在準備中です。しばらくしてからもう一度お試しください。");
    }
}
