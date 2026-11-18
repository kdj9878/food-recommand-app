package com.recommendfood.backend.food.internal.repository;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;

import com.recommendfood.backend.food.internal.domain.FoodTagGroup;

@DataJpaTest
class FoodTagOptionRepositoryTest {
    @Autowired
    FoodTagOptionRepository repository;
    @Autowired
    TestEntityManager entityManager;

    @Test
    void readsStoredGroupWithoutInferringItFromTagCode() {
        var connection = entityManager.getEntityManager();
        connection.createNativeQuery("insert into food_tag_options (option_cd,option_name,group_code) values ('PORK','돼지고기','DINING_CONTEXT')").executeUpdate();
        connection.createNativeQuery("insert into food_tag_options (option_cd,option_name,group_code) values ('NEW_TAG','신규','OTHER')").executeUpdate();
        entityManager.clear();

        var options = repository.findAllByOrderByOptionCdAsc();

        assertThat(options).extracting(option -> option.getOptionCd()).containsExactly("NEW_TAG", "PORK");
        assertThat(options).extracting(option -> option.getGroupCode())
                .containsExactly(FoodTagGroup.OTHER, FoodTagGroup.DINING_CONTEXT);
    }
}
