package com.example.foodrescue.lot.internal;

import com.example.foodrescue.common.LotRepository;
import com.example.foodrescue.common.LotStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ModerationPolicyTest {

    private final UUID donor = UUID.randomUUID();

    @Mock
    LotRepository lotRepository;

    @Test
    void requiresModeration_FewerThanFiveLots_ShouldNotLookAtCancellations() {
        when(lotRepository.countByDonorOrgId(donor)).thenReturn(4L);

        assertThat(new ModerationPolicy(lotRepository).requiresModeration(donor)).isFalse();

        verify(lotRepository).countByDonorOrgId(donor);
        verifyNoMoreInteractions(lotRepository);
    }

    @ParameterizedTest
    @CsvSource({"5,0,false", "5,1,false", "5,2,true", "10,2,false", "10,3,true", "100,20,false", "100,21,true"})
    void requiresModeration_ShouldCompareCancelledShareWithTwentyPercent(long total, long cancelled,
                                                                        boolean expected) {
        when(lotRepository.countByDonorOrgId(donor)).thenReturn(total);
        when(lotRepository.countByDonorOrgIdAndStatus(donor, LotStatus.CANCELLED)).thenReturn(cancelled);

        assertThat(new ModerationPolicy(lotRepository).requiresModeration(donor)).isEqualTo(expected);
    }
}
