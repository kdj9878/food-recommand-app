package com.recommendfood.backend.common.version;

/** 서버 API의 최소 지원 버전을 만족하지 못한 요청. 인증 실패와 별도로 처리한다. */
public class AppUpdateRequiredException extends RuntimeException {
    public AppUpdateRequiredException() {
        super("앱을 최신 버전으로 업데이트해 주세요.");
    }
}
