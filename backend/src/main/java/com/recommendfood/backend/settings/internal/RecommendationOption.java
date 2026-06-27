package com.recommendfood.backend.settings.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Id;
import jakarta.persistence.MappedSuperclass;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

@MappedSuperclass
@NoArgsConstructor(access = AccessLevel.PROTECTED)
abstract class RecommendationOption {

    /**
     * 옵션 코드
     */
    @Id
    @Column(name = "option_cd", nullable = false, length = 20, unique = true)
    private String optionCd;

    /**
     * 옵션 이름
     */
    @Column(name = "option_name", nullable = false, length = 20)
    private String optionName;
}
