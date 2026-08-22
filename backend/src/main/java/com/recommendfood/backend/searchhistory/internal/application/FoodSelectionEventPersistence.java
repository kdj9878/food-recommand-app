package com.recommendfood.backend.searchhistory.internal.application;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.recommendfood.backend.searchhistory.internal.repository.FoodSelectionEventRepository;
import com.recommendfood.common.domain.searchhistory.FoodSelectionEvent;

/**
 * 음식 선택 이벤트를 독립 트랜잭션으로 저장해 멱등 충돌 복구를 가능하게 한다.
 */
@Component
public class FoodSelectionEventPersistence {

    private final FoodSelectionEventRepository repository;

    /**
     * 음식 선택 이벤트 저장 컴포넌트를 생성한다.
     *
     * @param repository 음식 선택 이벤트 저장소
     */
    public FoodSelectionEventPersistence(FoodSelectionEventRepository repository) {
        this.repository = repository;
    }

    /**
     * 이벤트를 독립 트랜잭션에서 즉시 flush한다.
     *
     * @param event 저장할 음식 선택 이벤트
     * @return 저장된 이벤트
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public FoodSelectionEvent save(FoodSelectionEvent event) {
        return repository.saveAndFlush(event);
    }
}
