package com.example.foodrescue.lot.internal;

import com.example.foodrescue.common.LotRepository;
import com.example.foodrescue.common.LotStatus;
import com.example.foodrescue.lot.ComplaintStatus;
import com.example.foodrescue.lot.internal.complaint.QualityComplaintRepository;
import com.example.foodrescue.lot.internal.projection.WeightAccuracy;
import com.example.foodrescue.lot.internal.projection.WeightAccuracyRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ModerationPolicyTest {

    private static final Instant NOW = Instant.parse("2026-10-10T12:00:00Z");

    private final UUID donor = UUID.randomUUID();

    @Mock
    LotRepository lotRepository;

    @Mock
    QualityComplaintRepository complaintRepository;

    @Mock
    WeightAccuracyRepository weightAccuracyRepository;

    ModerationPolicy policy;

    @BeforeEach
    void setUp() {
        policy = new ModerationPolicy(lotRepository, complaintRepository, weightAccuracyRepository,
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @ParameterizedTest
    @CsvSource({"4,4,false", "5,0,false", "5,1,false", "5,2,true", "10,2,false", "10,3,true", "100,20,false",
            "100,21,true"})
    void requiresModeration_ShouldCompareCancelledShareWithTwentyPercentAfterFiveLots(long total, long cancelled,
                                                                                      boolean expected) {
        when(lotRepository.countByDonorOrgId(donor)).thenReturn(total);
        if (total >= 5) {
            when(lotRepository.countByDonorOrgIdAndStatus(donor, LotStatus.CANCELLED)).thenReturn(cancelled);
        }

        assertThat(policy.requiresModeration(donor)).isEqualTo(expected);
    }

    @ParameterizedTest
    @CsvSource({"4,4,false", "5,1,false", "5,2,true", "100,20,false", "100,21,true"})
    void requiresModeration_WithKnownCounts_DoesNotQueryLots(long total, long cancelled, boolean expected) {
        assertThat(policy.requiresModeration(donor, total, cancelled)).isEqualTo(expected);
        verifyNoInteractions(lotRepository);
    }

    @ParameterizedTest
    @CsvSource({"0,false", "1,false", "2,true", "3,true"})
    void requiresModeration_ShouldTriggerOnTwoConfirmedComplaintsInThirtyDays(long complaints, boolean expected) {
        when(complaintRepository.countByDonorOrgIdAndStatusAndReviewedAtAfter(any(), any(), any()))
                .thenReturn(complaints);

        assertThat(policy.requiresModeration(donor)).isEqualTo(expected);
        verify(complaintRepository).countByDonorOrgIdAndStatusAndReviewedAtAfter(
                donor, ComplaintStatus.CONFIRMED, NOW.minusSeconds(30L * 24 * 3600));
    }

    @Test
    void requiresModeration_AllLastThreeHandoversAboveTwentyPercent_ShouldBeTrue() {
        when(weightAccuracyRepository.findTop3ByDonorOrgIdOrderByRecordedAtDesc(donor))
                .thenReturn(List.of(handover("10", "7.9"), handover("10", "12.5"), handover("10", "5")));

        assertThat(policy.requiresModeration(donor)).isTrue();
    }

    @Test
    void requiresModeration_OneOfLastThreeHandoversWithinTolerance_ShouldBeFalse() {
        when(weightAccuracyRepository.findTop3ByDonorOrgIdOrderByRecordedAtDesc(donor))
                .thenReturn(List.of(handover("10", "7.9"), handover("10", "9.5"), handover("10", "5")));

        assertThat(policy.requiresModeration(donor)).isFalse();
    }

    @Test
    void requiresModeration_ExactlyTwentyPercentDeviation_ShouldNotCount() {
        when(weightAccuracyRepository.findTop3ByDonorOrgIdOrderByRecordedAtDesc(donor))
                .thenReturn(List.of(handover("10", "8"), handover("10", "12"), handover("10", "8")));

        assertThat(policy.requiresModeration(donor)).isFalse();
    }

    @Test
    void requiresModeration_FewerThanThreeHandovers_ShouldBeFalse() {
        when(weightAccuracyRepository.findTop3ByDonorOrgIdOrderByRecordedAtDesc(donor))
                .thenReturn(List.of(handover("10", "1"), handover("10", "1")));

        assertThat(policy.requiresModeration(donor)).isFalse();
    }

    private WeightAccuracy handover(String declared, String pickup) {
        return new WeightAccuracy(UUID.randomUUID(), donor, new BigDecimal(declared), new BigDecimal(pickup), NOW);
    }
}
