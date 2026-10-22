package com.recommendfood.batch.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.inOrder;

import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.recommendfood.batch.config.AppleCredentialReencryptionProperties;
import com.recommendfood.batch.repository.AppleCredentialReencryptionRepository;

@ExtendWith(MockitoExtension.class)
class AppleCredentialReencryptionServiceTest {
    private static final Instant NOW = Instant.parse("2026-10-22T00:00:00Z");
    private static final UUID FIRST_MEMBER_ID =
            UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID SECOND_MEMBER_ID =
            UUID.fromString("22222222-2222-2222-2222-222222222222");

    @Mock AppleCredentialReencryptionRepository repository;
    @Mock AppleCredentialReencryptionItemService itemService;

    @DisplayName("후보 중 실제 갱신된 credential 수를 반환한다")
    @Test
    void returnsUpdatedCredentialCount() {
        var service = service();
        given(repository.findCandidateMemberIds("v2", 100))
                .willReturn(List.of(FIRST_MEMBER_ID, SECOND_MEMBER_ID));
        given(itemService.process(FIRST_MEMBER_ID, NOW)).willReturn(true);
        given(itemService.process(SECOND_MEMBER_ID, NOW)).willReturn(false);

        assertThat(service.reencrypt(NOW)).isOne();
    }

    @DisplayName("한 credential 실패 후에도 같은 실행의 다음 credential을 처리한다")
    @Test
    void continuesAfterUnexpectedFailure() {
        var service = service();
        given(repository.findCandidateMemberIds("v2", 100))
                .willReturn(List.of(FIRST_MEMBER_ID, SECOND_MEMBER_ID));
        willThrow(new IllegalStateException("복호화 실패"))
                .given(itemService).process(FIRST_MEMBER_ID, NOW);

        assertThatThrownBy(() -> service.reencrypt(NOW))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("failureCount=1");

        var order = inOrder(itemService);
        order.verify(itemService).process(FIRST_MEMBER_ID, NOW);
        order.verify(itemService).process(SECOND_MEMBER_ID, NOW);
    }

    private AppleCredentialReencryptionService service() {
        String key = Base64.getEncoder().encodeToString(new byte[32]);
        var properties = new AppleCredentialReencryptionProperties(
                true, "0 */5 * * * *", 100, "v2", "v2=" + key
        );
        return new AppleCredentialReencryptionService(repository, itemService, properties);
    }
}
