package com.recommendfood.backend.food.internal.application;

import java.util.List;
import java.util.Map;
import com.recommendfood.backend.food.internal.repository.FoodTranslationRepository;
import com.recommendfood.backend.common.localization.ContentLanguageUnavailableException;
import com.recommendfood.backend.food.internal.records.FoodSearchOptionsResponse;
import com.recommendfood.backend.food.internal.records.FoodRecommendationOptionsResponse;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.recommendfood.backend.food.internal.domain.FoodCategoryOption;
import com.recommendfood.backend.food.internal.domain.FoodCuisineTypeOption;
import com.recommendfood.backend.food.internal.domain.FoodOption;
import com.recommendfood.backend.food.internal.domain.FoodTagOption;
import com.recommendfood.backend.food.internal.records.FoodOptionResponse;
import com.recommendfood.backend.food.internal.records.FoodTagOptionResponse;
import com.recommendfood.backend.food.internal.repository.FoodCategoryOptionRepository;
import com.recommendfood.backend.food.internal.repository.FoodCuisineTypeOptionRepository;
import com.recommendfood.backend.food.internal.repository.FoodTagOptionRepository;

import lombok.RequiredArgsConstructor;

import static com.recommendfood.common.constants.CommonConstants.BLANK;

/**
 * 음식 옵션 데이터를 처리하는 서비스 클래스.
 *
 * <p>
 * 이 클래스는 특정 코드에 해당하는 요리 유형 및 카테고리 옵션 이름을 검색하거나,
 * 모든 요리 유형 및 카테고리 옵션 이름 목록을 반환하는 기능을 제공한다.
 * </p>
 */
@Service
@RequiredArgsConstructor
public class FoodOptionService {

    private final FoodCuisineTypeOptionRepository cuisineTypeOptionRepository;
    private final FoodCategoryOptionRepository categoryOptionRepository;
    private final FoodTagOptionRepository tagOptionRepository;
    private final FoodTranslationRepository translations;

    /**
     * 코드·순서·태그 그룹을 유지한 일본어 검색 옵션을 반환한다.
     *
     * @return 요리 유형·카테고리·태그의 일본어 옵션
     * @throws ContentLanguageUnavailableException 필요한 옵션 검수본이 없는 경우
     */
    @Transactional(readOnly = true)
    public FoodSearchOptionsResponse japaneseSearchOptions() {
        var names = translations.options();
        return new FoodSearchOptionsResponse(
                cuisineTypes().stream().map(option -> translated(option, names.cuisines())).toList(),
                categories().stream().map(option -> translated(option, names.categories())).toList(),
                tags().stream().map(option -> new FoodTagOptionResponse(option.code(),
                        translatedName(names.tags(), option.code()), option.groupCode())).toList());
    }

    /**
     * 코드와 순서를 유지한 일본어 추천 옵션을 반환한다.
     *
     * @return 요리 유형·카테고리의 일본어 옵션
     * @throws ContentLanguageUnavailableException 필요한 옵션 검수본이 없는 경우
     */
    @Transactional(readOnly = true)
    public FoodRecommendationOptionsResponse japaneseRecommendationOptions() {
        var names = translations.options();
        return new FoodRecommendationOptionsResponse(
                cuisineTypes().stream().map(option -> translated(option, names.cuisines())).toList(),
                categories().stream().map(option -> translated(option, names.categories())).toList());
    }

    private FoodOptionResponse translated(FoodOptionResponse option, Map<String, String> names) {
        return new FoodOptionResponse(option.code(), translatedName(names, option.code()));
    }

    private String translatedName(Map<String, String> names, String code) {
        String value = names.get(code);
        if (value == null) throw new ContentLanguageUnavailableException();
        return value;
    }

    /**
     * 주어진 코드에 해당하는 요리 유형 옵션 이름을 반환하는 메서드.
     *
     * <p>
     * 이 메서드는 {@code FoodCuisineTypeOption} 엔티티를 기반으로 특정 요리 유형 옵션 이름을 검색한다.
     * 코드에 해당하는 옵션 이름이 존재하지 않으면 빈 문자열({@code BLANK})을 반환한다.
     * </p>
     *
     * @param code 요리 유형 옵션을 식별하기 위한 고유 코드.
     *             유효한 코드여야 하며, null 또는 빈 문자열일 경우 처리되지 않는다.
     * @return 해당 코드에 매핑된 요리 유형 옵션 이름.
     *         코드가 유효하지 않거나 존재하지 않는 경우 빈 문자열({@code BLANK})을 반환한다.
     */
    @Transactional(readOnly = true)
    public String cuisineTypeName(String code) {
        return cuisineTypeOptionRepository.findById(code)
                .map(FoodCuisineTypeOption::getOptionName)
                .orElse(BLANK);
    }

    /**
     * 주어진 코드에 해당하는 음식 카테고리 옵션 이름을 반환하는 메서드.
     *
     * <p>
     * 이 메서드는 {@code FoodCategoryOption} 엔티티를 기반으로 특정 카테고리 옵션 이름을 검색한다.
     * 코드에 해당하는 옵션 이름이 존재하지 않으면 빈 문자열({@code BLANK})을 반환한다.
     * </p>
     *
     * @param code 카테고리 옵션을 식별하기 위한 고유 코드.
     *             유효한 코드여야 하며, null 또는 빈 문자열일 경우 처리되지 않는다.
     * @return 해당 코드에 매핑된 카테고리 옵션 이름.
     *         코드가 유효하지 않거나 존재하지 않는 경우 빈 문자열({@code BLANK})을 반환한다.
     */
    @Transactional(readOnly = true)
    public String categoryName(String code) {
        return categoryOptionRepository.findById(code)
                .map(FoodCategoryOption::getOptionName)
                .orElse(BLANK);
    }

    /**
     * 주어진 코드에 해당하는 태그 옵션 이름을 반환하는 메서드.
     *
     * <p>
     * 이 메서드는 {@code FoodTagOption} 엔티티를 기반으로 특정 태그 옵션 이름을 검색한다.
     * 코드에 해당하는 옵션 이름이 존재하지 않으면 빈 문자열({@code BLANK})을 반환한다.
     * </p>
     *
     * @param code 태그 옵션을 식별하기 위한 고유 코드.
     *             유효한 코드여야 하며, null 또는 빈 문자열일 경우 처리되지 않는다.
     * @return 해당 코드에 매핑된 태그 옵션 이름.
     *         코드가 유효하지 않거나 존재하지 않는 경우 빈 문자열({@code BLANK})을 반환한다.
     */
    @Transactional(readOnly = true)
    public String tagName(String code) {
        return tagOptionRepository.findById(code)
                .map(FoodTagOption::getOptionName)
                .orElse(BLANK);
    }

    /**
     * 모든 요리 유형 옵션 데이터를 조회하여 응답 객체 목록으로 반환하는 메서드.
     *
     * <p>
     * 이 메서드는 {@code FoodCuisineTypeOption} 엔티티를 조회한 후, 각 엔티티를 응답 형식인
     * {@code FoodOptionResponse}로 변환하여 정렬된 목록으로 반환한다.
     * 조회는 옵션 코드({@code optionCd}) 기준으로 오름차순 정렬된다.
     * </p>
     *
     * @return 정렬된 {@code FoodOptionResponse} 객체의 리스트.
     *         조회 결과가 없을 경우 빈 리스트를 반환한다.
     */
    @Transactional(readOnly = true)
    public List<FoodOptionResponse> cuisineTypes() {
        return cuisineTypeOptionRepository.findAllByOrderByOptionCdAsc().stream()
                .map(this::toResponse)
                .toList();
    }

    /**
     * 모든 음식 카테고리 옵션 데이터를 조회하여 응답 객체 목록으로 반환하는 메서드.
     *
     * <p>
     * 이 메서드는 {@code FoodCategoryOption} 엔티티를 조회한 후, 각 엔티티를 응답 형식인
     * {@code FoodOptionResponse}로 변환하여 정렬된 목록으로 반환한다.
     * 조회는 옵션 코드({@code optionCd}) 기준으로 오름차순 정렬된다.
     * </p>
     *
     * @return 정렬된 {@code FoodOptionResponse} 객체의 리스트.
     *         조회 결과가 없을 경우 빈 리스트를 반환한다.
     */
    @Transactional(readOnly = true)
    public List<FoodOptionResponse> categories() {
        return categoryOptionRepository.findAllByOrderByOptionCdAsc().stream()
                .map(this::toResponse)
                .toList();
    }

    /**
     * 태그 코드·표시 이름·DB에 저장된 관리용 분류를 조회한다.
     *
     * @return 옵션 코드 오름차순 목록. 태그가 없으면 빈 목록
     */
    @Transactional(readOnly = true)
    public List<FoodTagOptionResponse> tags() {
        return tagOptionRepository.findAllByOrderByOptionCdAsc().stream()
                .map(option -> new FoodTagOptionResponse(
                        option.getOptionCd(), option.getOptionName(), option.getGroupCode().name()))
                .toList();
    }

    /**
     * 주어진 FoodOption 객체를 기반으로 FoodOptionResponse 객체로 변환하는 메서드.
     *
     * @param option 변환할 대상이 되는 FoodOption 객체.
     *               이 객체는 옵션 코드와 옵션 이름 값을 포함하고 있어야 한다.
     * @return 변환된 FoodOptionResponse 객체.
     *         포함된 값은 입력받은 FoodOption 객체의 옵션 코드와 옵션 이름이다.
     */
    private FoodOptionResponse toResponse(FoodOption option) {
        return new FoodOptionResponse(option.getOptionCd(), option.getOptionName());
    }
}
