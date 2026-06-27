package com.recommendfood.backend;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;

class ModulithStructureTest {

    @Test
    void verifiesModularBoundaries() {
        ApplicationModules.of(RecommendFoodBackendApplication.class).verify();
    }
}
