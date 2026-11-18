package com.recommendfood.backend.food.internal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.recommendfood.backend.food.internal.domain.FoodCategoryOption;
import com.recommendfood.backend.food.internal.domain.FoodCuisineTypeOption;
import com.recommendfood.backend.food.internal.domain.FoodTagOption;
import com.recommendfood.backend.food.internal.domain.FoodTagGroup;
import com.recommendfood.backend.food.internal.records.FoodOptionResponse;
import com.recommendfood.backend.food.internal.records.FoodTagOptionResponse;
import com.recommendfood.backend.food.internal.repository.FoodCategoryOptionRepository;
import com.recommendfood.backend.food.internal.repository.FoodCuisineTypeOptionRepository;
import com.recommendfood.backend.food.internal.repository.FoodTagOptionRepository;

@ExtendWith(MockitoExtension.class)
class FoodOptionServiceTest {

    @Mock
    private FoodCuisineTypeOptionRepository cuisineTypeOptionRepository;

    @Mock
    private FoodCategoryOptionRepository categoryOptionRepository;

    @Mock
    private FoodTagOptionRepository tagOptionRepository;

    @InjectMocks
    private FoodOptionService foodOptionService;

    @DisplayName("요리 유형 코드에 해당하는 옵션 이름을 반환한다")
    @Test
    void cuisineTypeNameReturnsOptionName() {
        FoodCuisineTypeOption option = mock(FoodCuisineTypeOption.class);
        given(option.getOptionName()).willReturn("한식");
        given(cuisineTypeOptionRepository.findById("KR")).willReturn(Optional.of(option));

        String result = foodOptionService.cuisineTypeName("KR");

        assertThat(result).isEqualTo("한식");
    }

    @DisplayName("카테고리 코드에 해당하는 옵션이 없으면 빈 문자열을 반환한다")
    @Test
    void categoryNameReturnsBlankWhenOptionDoesNotExist() {
        given(categoryOptionRepository.findById("UNKNOWN")).willReturn(Optional.empty());

        String result = foodOptionService.categoryName("UNKNOWN");

        assertThat(result).isBlank();
    }

    @DisplayName("카테고리 코드에 해당하는 옵션 이름을 반환한다")
    @Test
    void categoryNameReturnsOptionName() {
        FoodCategoryOption option = mock(FoodCategoryOption.class);
        given(option.getOptionName()).willReturn("국물");
        given(categoryOptionRepository.findById("SOUP")).willReturn(Optional.of(option));

        String result = foodOptionService.categoryName("SOUP");

        assertThat(result).isEqualTo("국물");
    }

    @DisplayName("태그 코드에 해당하는 옵션 이름을 반환한다")
    @Test
    void tagNameReturnsOptionName() {
        FoodTagOption option = mock(FoodTagOption.class);
        given(option.getOptionName()).willReturn("매콤한");
        given(tagOptionRepository.findById("SPICY")).willReturn(Optional.of(option));

        String result = foodOptionService.tagName("SPICY");

        assertThat(result).isEqualTo("매콤한");
    }

    @DisplayName("태그 코드에 해당하는 옵션이 없으면 빈 문자열을 반환한다")
    @Test
    void tagNameReturnsBlankWhenOptionDoesNotExist() {
        given(tagOptionRepository.findById("UNKNOWN")).willReturn(Optional.empty());

        String result = foodOptionService.tagName("UNKNOWN");

        assertThat(result).isBlank();
    }

    @DisplayName("요리 유형 옵션 목록을 응답 객체로 변환해서 반환한다")
    @Test
    void cuisineTypesReturnsOptionResponses() {
        FoodCuisineTypeOption korean = mock(FoodCuisineTypeOption.class);
        FoodCuisineTypeOption japanese = mock(FoodCuisineTypeOption.class);
        given(korean.getOptionCd()).willReturn("KR");
        given(korean.getOptionName()).willReturn("한식");
        given(japanese.getOptionCd()).willReturn("JP");
        given(japanese.getOptionName()).willReturn("일식");
        given(cuisineTypeOptionRepository.findAllByOrderByOptionCdAsc()).willReturn(List.of(korean, japanese));

        List<FoodOptionResponse> result = foodOptionService.cuisineTypes();

        assertThat(result).containsExactly(
                new FoodOptionResponse("KR", "한식"),
                new FoodOptionResponse("JP", "일식")
        );
    }

    @DisplayName("카테고리 옵션 목록을 응답 객체로 변환해서 반환한다")
    @Test
    void categoriesReturnsOptionResponses() {
        FoodCategoryOption soup = mock(FoodCategoryOption.class);
        FoodCategoryOption rice = mock(FoodCategoryOption.class);
        given(soup.getOptionCd()).willReturn("SOUP");
        given(soup.getOptionName()).willReturn("국물");
        given(rice.getOptionCd()).willReturn("RICE");
        given(rice.getOptionName()).willReturn("밥");
        given(categoryOptionRepository.findAllByOrderByOptionCdAsc()).willReturn(List.of(soup, rice));

        List<FoodOptionResponse> result = foodOptionService.categories();

        assertThat(result).containsExactly(
                new FoodOptionResponse("SOUP", "국물"),
                new FoodOptionResponse("RICE", "밥")
        );
    }

    @DisplayName("태그 옵션 목록을 응답 객체로 변환해서 반환한다")
    @Test
    void tagsReturnsOptionResponses() {
        FoodTagOption spicy = mock(FoodTagOption.class);
        FoodTagOption hot = mock(FoodTagOption.class);
        given(spicy.getOptionCd()).willReturn("SPICY");
        given(spicy.getOptionName()).willReturn("매콤한");
        given(spicy.getGroupCode()).willReturn(FoodTagGroup.FLAVOR);
        given(hot.getOptionCd()).willReturn("HOT");
        given(hot.getOptionName()).willReturn("뜨거운");
        given(hot.getGroupCode()).willReturn(FoodTagGroup.OTHER);
        given(tagOptionRepository.findAllByOrderByOptionCdAsc()).willReturn(List.of(spicy, hot));

        List<FoodTagOptionResponse> result = foodOptionService.tags();

        assertThat(result).containsExactly(
                new FoodTagOptionResponse("SPICY", "매콤한", "FLAVOR"),
                new FoodTagOptionResponse("HOT", "뜨거운", "OTHER")
        );
    }

    @Test
    void tagsReturnsEmptyListWhenNoOptionsExist() {
        given(tagOptionRepository.findAllByOrderByOptionCdAsc()).willReturn(List.of());
        assertThat(foodOptionService.tags()).isEmpty();
    }
}
