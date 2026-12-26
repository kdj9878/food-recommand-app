package com.recommendfood.backend.updates.internal.api;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RequestAttribute;
import com.recommendfood.backend.common.localization.ContentLanguageResolver;
import com.recommendfood.common.localization.ContentLanguage;

import com.recommendfood.backend.updates.internal.application.UpdateService;
import com.recommendfood.backend.updates.internal.application.UpdateService.UpdatePage;

/** 인증 없이 공개된 서비스 업데이트 내역을 조회하는 API. */
@RestController
public class UpdateController {
    private final UpdateService service;

    public UpdateController(UpdateService service) {
        this.service = service;
    }

    /**
     * 공개 시각이 지난 내역을 상세 내용과 함께 조회한다.
     * @param cursor 직전 페이지의 커서, 첫 요청은 생략
     * @param size 페이지 크기, 기본 20, 최대 50
     * @param language 요청에서 협상한 표시 언어
     * @return 최신순 내역과 다음 커서, 마지막 페이지는 nextCursor가 null
     */
    @GetMapping("/api/updates")
    public ResponseEntity<UpdatePage> list(@RequestParam(required = false) String cursor,
                                         @RequestParam(defaultValue = "20") int size,
                                         @RequestAttribute(name = ContentLanguageResolver.REQUEST_ATTRIBUTE) ContentLanguage language) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.list(cursor, size, language));
    }
}
