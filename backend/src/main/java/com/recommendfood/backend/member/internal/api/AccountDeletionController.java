package com.recommendfood.backend.member.internal.api;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.util.HtmlUtils;

import com.recommendfood.backend.common.SsoProperties;
import com.recommendfood.backend.common.ApiForbiddenException;
import com.recommendfood.backend.member.internal.application.MemberService;
import com.recommendfood.backend.member.internal.application.SsoCredentials;
import com.recommendfood.backend.member.internal.application.SsoIdentityVerifier;

/** Google 본인 확인과 명시적 삭제 확인을 사용하는 외부 계정 삭제 경로. */
@Controller
class AccountDeletionController {
    private final SsoIdentityVerifier identityVerifier;
    private final MemberService memberService;
    private final SsoProperties properties;

    AccountDeletionController(SsoIdentityVerifier identityVerifier, MemberService memberService,
                              SsoProperties properties) {
        this.identityVerifier = identityVerifier;
        this.memberService = memberService;
        this.properties = properties;
    }

    /**
     * 앱 설치·기존 앱 세션 없이 접근할 수 있는 계정 삭제 안내를 제공한다.
     *
     * @return 공개 OAuth 클라이언트 ID만 포함한 한국어 안내 페이지
     * @throws IOException 페이지 리소스를 읽지 못한 경우
     */
    @GetMapping(value = "/account-deletion", produces = "text/html;charset=UTF-8")
    ResponseEntity<String> page() throws IOException {
        String page = new ClassPathResource("account-deletion.html")
                .getContentAsString(StandardCharsets.UTF_8)
                .replace("{{GOOGLE_CLIENT_ID}}", HtmlUtils.htmlEscape(properties.googleClientId()));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .header("Referrer-Policy", "strict-origin-when-cross-origin")
                .header("Cross-Origin-Opener-Policy", "same-origin-allow-popups")
                .header("X-Content-Type-Options", "nosniff").body(page);
    }

    /**
     * Google ID Token을 검증한 본인의 계정을 기존 탈퇴 절차로 삭제한다.
     *
     * <p>모바일 앱 버전 검사와 무관한 웹 전용 경로이며 앱 JWT나 이메일은 받지 않는다.
     * 계정 존재 여부를 노출하지 않고 미가입·이미 탈퇴한 계정도 204로 응답한다.</p>
     *
     * @param request Google 본인 확인 결과와 별도 삭제 확인
     * @param origin 삭제 페이지의 브라우저 Origin
     * @return 토큰·계정 정보를 포함하지 않는 완료 응답
     */
    @PostMapping(value = "/account-deletion/google", consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<Void> delete(@Valid @RequestBody DeletionRequest request,
            @RequestHeader(value = HttpHeaders.ORIGIN, required = false) String origin) {
        if (!"https://api.meochuri.xyz".equals(origin)) {
            // 쿠키 없는 JSON 요청도 삭제 페이지 외의 브라우저 origin은 거부
            throw new ApiForbiddenException("계정 삭제 페이지에서 요청해 주세요.");
        }
        var identity = identityVerifier.verify("google", new SsoCredentials(request.idToken(), null, null));
        memberService.deleteGoogleAccount(identity.externalId());
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
    }

    record DeletionRequest(@NotBlank @Size(max = 8192) String idToken,
                           @NotNull @AssertTrue Boolean confirmDeletion) {}
}
