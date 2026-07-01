package com.recommendfood.backend.member.internal.api;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.recommendfood.backend.member.internal.records.MemberProfileResponse;
import com.recommendfood.backend.member.internal.records.MemberProfileCommand;
import com.recommendfood.backend.member.internal.application.MemberService;
import com.recommendfood.backend.member.internal.domain.MemberProfile;

@RestController
@RequestMapping("/api/me/profile")
class MemberController {

    private final MemberService memberService;

    MemberController(MemberService memberService) {
        this.memberService = memberService;
    }

    /**
     * 회원 프로필 정보를 업데이트하는 메서드.
     * <p>
     * 전달된 요청 데이터를 기반으로 회원 이름, 성별, 출생 연도를 수정한다.
     *
     * @param request 프로필 업데이트를 위한 요청 객체.
     *                이름, 성별, 출생 연도 정보를 포함해야 한다.
     * @return {@code MemberProfileResponse} 업데이트된 회원 프로필 정보를 반환.
     */
    @PatchMapping
    MemberProfileResponse update(@Valid @RequestBody UpdateProfileRequest request) {
        MemberProfile memberProfile = memberService.updateProfile(
                request.provider(),
                request.externalId(),
                new MemberProfileCommand(request.name(), request.gender(), request.birthYear())
        );
        return new MemberProfileResponse(
                memberProfile.getName(),
                memberProfile.getGender(),
                memberProfile.getBirthYear()
        );
    }

    record UpdateProfileRequest(
            @NotBlank String provider,
            @NotBlank String externalId,
            @NotBlank String email,
            String displayName,
            String idToken,
            @NotBlank @Size(max = 10) String name,
            @Pattern(regexp = "M|F") String gender,
            Integer birthYear
    ) implements SsoAccountRequest {
    }
}
