package com.recommendfood.backend.member.internal;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/me/profile")
class MemberController {

    private MemberProfileResponse profile = new MemberProfileResponse("회원 이름", null, null);

    @GetMapping
    MemberProfileResponse profile() {
        return profile;
    }

    @PatchMapping
    MemberProfileResponse update(@Valid @RequestBody UpdateProfileRequest request) {
        profile = new MemberProfileResponse(request.name(), request.gender(), request.birthYear());
        return profile;
    }

    record UpdateProfileRequest(@NotBlank String name, String gender, Integer birthYear) {
    }

    record MemberProfileResponse(String name, String gender, Integer birthYear) {
    }
}
