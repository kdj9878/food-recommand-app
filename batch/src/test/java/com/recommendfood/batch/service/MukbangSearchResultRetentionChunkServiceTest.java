package com.recommendfood.batch.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.recommendfood.batch.repository.MukbangSearchResultRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class MukbangSearchResultRetentionChunkServiceTest {

    @Mock
    private MukbangSearchResultRepository searchResultRepository;

    @InjectMocks
    private MukbangSearchResultRetentionChunkService chunkService;

    @Test

    @DisplayName("검색 결과 보존 한도를 초과한 데이터를 chunk 단위로 삭제한다")
    void cleanupChunkDeletesResultsOverLimit() {
        when(searchResultRepository.deleteResultsOverLimitPerQuery(10, 100)).thenReturn(42);

        int deletedCount = chunkService.cleanupChunk(10, 100);

        assertThat(deletedCount).isEqualTo(42);
        verify(searchResultRepository).deleteResultsOverLimitPerQuery(10, 100);
    }
}
