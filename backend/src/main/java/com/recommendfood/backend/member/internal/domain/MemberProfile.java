package com.recommendfood.backend.member.internal.domain;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;
import java.time.Instant;

import org.hibernate.annotations.UuidGenerator;

import jakarta.persistence.Column;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Enumerated;
import jakarta.persistence.EnumType;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 회원 엔티티
 * 
 * @author dongjun Kang
 * @since 2026-06-26
 */
@Entity
@Table(
        name = "member_profiles",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_member_profile_sso_account",
                columnNames = {"sso_provider", "sso_external_id"}
        )
)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class MemberProfile {

    /**
     * 회원 ID
     */
    @Id
    @GeneratedValue
    @UuidGenerator
    @Column(nullable = false, updatable = false)
    private UUID id;

    /**
     * SSO 제공자
     */
    @Column(name = "sso_provider", nullable = false, length = 30)
    private String ssoProvider;

    /**
     * SSO 제공자 내부 계정 ID
     */
    @Column(name = "sso_external_id", nullable = false, length = 150)
    private String ssoExternalId;

    /**
     * 이메일
     */
    @Column(nullable = false, length = 150)
    private String email;

    /**
     * SSO 제공자가 전달한 원본 표시 이름
     */
    @Column(name = "sso_display_name", length = 100)
    private String ssoDisplayName;

    /**
     * 회원 이름
     */
    @Column(nullable = false, length = 10)
    private String name;

    /**
     * 성별
     */
    @Column(length = 1)
    private String gender;

    /**
     * 출생연도
     */
    @Column(name = "birth_year")
    private Integer birthYear;

    /**
     * 회원 계정의 현재 활성 상태
     */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private MemberStatus status;

    /**
     * 회원 프로필이 최초 생성된 시각
     */
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    /**
     * 회원 프로필이 마지막으로 변경된 시각
     */
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    /**
     * 추천받을 음식 요리 유형 코드
     */
    @ElementCollection
    @CollectionTable(name = "member_recommendation_cuisine_types", joinColumns = @JoinColumn(name = "member_id"))
    @Column(name = "cuisine_type_cd", nullable = false, length = 20)
    private Set<String> recommendationCuisineTypeCodes = new LinkedHashSet<>();

    /**
     * 추천받을 음식 카테고리 코드
     */
    @ElementCollection
    @CollectionTable(name = "member_recommendation_categories", joinColumns = @JoinColumn(name = "member_id"))
    @Column(name = "category_cd", nullable = false, length = 20)
    private Set<String> recommendationCategoryCodes = new LinkedHashSet<>();

    /**
     * SSO 회원 정보로 프로필 엔티티를 초기화한다.
     *
     * @param ssoProvider SSO 제공자
     * @param ssoExternalId SSO 제공자의 외부 계정 식별자
     * @param email 회원 이메일
     * @param ssoDisplayName SSO 원본 표시 이름
     * @param name 앱 표시 이름
     * @param gender 성별
     * @param birthYear 출생연도
     */
    private MemberProfile(
            String ssoProvider,
            String ssoExternalId,
            String email,
            String ssoDisplayName,
            String name,
            String gender,
            Integer birthYear
    ) {
        this.ssoProvider = ssoProvider;
        this.ssoExternalId = ssoExternalId;
        this.email = email;
        this.ssoDisplayName = ssoDisplayName;
        this.name = name;
        this.gender = gender;
        this.birthYear = birthYear;
        this.status = MemberStatus.ACTIVE;
    }

    /**
     * 새 회원 프로필을 생성하는 정적 팩토리 메서드.
     * <p>
     * 주어진 SSO 제공자, 외부 계정 ID, 이메일, SSO 원본 표시 이름, 회원 이름, 성별, 출생연도를 기반으로
     * 회원 프로필 객체를 생성한다.
     *
     * @param ssoProvider SSO 제공자의 이름 (예: Google, Facebook 등)
     * @param ssoExternalId SSO 제공자에서 제공한 외부 계정 ID
     * @param email 회원의 이메일 주소
     * @param ssoDisplayName SSO에서 제공된 원본 표시 이름
     * @param name 앱 화면에 표시할 회원 이름
     * @param gender 회원의 성별
     * @param birthYear 회원의 출생연도
     * @return {@code MemberProfile} 생성된 회원 프로필 객체
     */
    public static MemberProfile create(
            String ssoProvider,
            String ssoExternalId,
            String email,
            String ssoDisplayName,
            String name,
            String gender,
            Integer birthYear
    ) {
        return new MemberProfile(ssoProvider, ssoExternalId, email, ssoDisplayName, name, gender, birthYear);
    }

    /**
     * 회원 프로필 정보를 업데이트하는 메서드.
     * <p>
     * 회원의 이름, 성별, 출생연도를 변경한다.
     *
     * @param name 변경할 회원의 이름
     * @param gender 변경할 회원의 성별
     * @param birthYear 변경할 회원의 출생연도
     */
    public void updateProfile(String name, String gender, Integer birthYear) {
        this.name = name;
        this.gender = gender;
        this.birthYear = birthYear;
    }

    /**
     * Google 프로필 선택 동의 철회에 따른 성별·출생연도 삭제
     */
    public void clearGoogleProfileData() {
        this.gender = null;
        this.birthYear = null;
    }

    /**
     * 회원의 추천받을 요리 유형 코드와 카테고리 코드를 업데이트하는 메서드.
     * <p>
     * 기존에 저장된 추천 요리 유형 코드 및 카테고리 코드를 비우고, 제공된 새로운 값을 설정한다.
     *
     * @param cuisineTypeCodes 회원이 추천받기를 원하는 요리 유형 코드의 집합
     * @param categoryCodes 회원이 추천받기를 원하는 카테고리 코드의 집합
     */
    public void updateRecommendationPreferences(Set<String> cuisineTypeCodes, Set<String> categoryCodes) {
        this.recommendationCuisineTypeCodes.clear();
        this.recommendationCuisineTypeCodes.addAll(cuisineTypeCodes);
        this.recommendationCategoryCodes.clear();
        this.recommendationCategoryCodes.addAll(categoryCodes);
    }

    /**
     * 회원 계정이 활성 상태인지 확인한다.
     *
     * @return 활성 회원이면 {@code true}
     */
    public boolean isActive() {
        return status == MemberStatus.ACTIVE;
    }

    /**
     * 회원을 탈퇴 상태로 변경하고 선택 프로필·추천 조건을 제거한다.
     */
    public void withdraw() {
        status = MemberStatus.WITHDRAWN;
        clearGoogleProfileData();
        recommendationCuisineTypeCodes.clear();
        recommendationCategoryCodes.clear();
    }

    /**
     * 탈퇴 회원을 최신 SSO 및 프로필 정보로 다시 활성화한다.
     *
     * @param email 최신 회원 이메일
     * @param displayName 최신 SSO 원본 표시 이름
     * @param name 앱 표시 이름
     * @param gender 성별
     * @param birthYear 출생연도
     */
    public void reactivate(String email, String displayName, String name, String gender, Integer birthYear) {
        this.email = email;
        this.ssoDisplayName = displayName;
        this.name = name;
        this.gender = gender;
        this.birthYear = birthYear;
        this.status = MemberStatus.ACTIVE;
    }

    @PrePersist
    private void onCreate() {
        Instant now = Instant.now();
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    private void onUpdate() {
        updatedAt = Instant.now();
    }
}
