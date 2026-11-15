package com.recommendfood.batch.repository;

import static org.assertj.core.api.Assertions.assertThat;
import java.util.List;
import com.recommendfood.common.domain.Food;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;

@DataJpaTest
class FoodRepositoryTest {
    @Autowired FoodRepository repository;

    @Test
    void collectionOrderUsesCuisineTypeThenIdAndIncludesDbOnlyFood() {
        Food kr = repository.save(Food.create("한식", "kr-food", "KR", "SOUP", "설명", "상세", List.of("MILD")));
        Food jp1 = repository.save(Food.create("일식1", "jp-first", "JP", "RICE", "설명", "상세", List.of("MILD")));
        Food jp2 = repository.save(Food.create("일식2", "jp-second", "JP", "SOUP", "설명", "상세", List.of("MILD")));
        repository.flush();
        assertThat(repository.findAllByOrderByCuisineTypeAscIdAsc()).containsExactly(jp1, jp2, kr);
    }

    @Test
    void emptyCatalogHasNoTargets() {
        assertThat(repository.findAllByOrderByCuisineTypeAscIdAsc()).isEmpty();
    }
}
