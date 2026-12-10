package com.example.foodrescue.volunteer;

import com.example.foodrescue.common.FoodCategory;
import com.example.foodrescue.common.FoodLot;
import com.example.foodrescue.volunteer.internal.strategy.ReservationAccessStrategy;
import com.example.foodrescue.volunteer.internal.strategy.RestrictedAccess;
import com.example.foodrescue.volunteer.internal.strategy.StandardAccess;
import com.example.foodrescue.volunteer.internal.strategy.TrustedAccess;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class ReservationAccessStrategiesTest {

    private static final Instant NOW = Instant.parse("2026-09-20T12:00:00Z");

    private FoodLot lot(FoodCategory category, BigDecimal weight, Instant publishedAt) {
        FoodLot lot = new FoodLot(UUID.randomUUID());
        lot.setCategory(category);
        lot.setTotalWeightKg(weight);
        lot.setPublishedAt(publishedAt);
        return lot;
    }

    @Test
    void trusted_returnsCorrectTier() {
        assertEquals(VolunteerTier.TRUSTED, new TrustedAccess().tier());
    }

    @Test
    void trusted_alwaysAllows() {
        FoodLot bigLotEarlyWindow = lot(FoodCategory.PREPARED_MEAL, BigDecimal.valueOf(25), NOW.minus(5, ChronoUnit.MINUTES));
        assertTrue(new TrustedAccess().canReserve(bigLotEarlyWindow, NOW));
    }

    @Test
    void standard_returnsCorrectTier() {
        assertEquals(VolunteerTier.STANDARD, new StandardAccess().tier());
    }

    @Test
    void standard_smallLot_allows() {
        FoodLot smallLot = lot(FoodCategory.BAKERY, BigDecimal.valueOf(5), NOW.minus(5, ChronoUnit.MINUTES));
        assertTrue(new StandardAccess().canReserve(smallLot, NOW));
    }

    @Test
    void standard_bigLotAfterEarlyWindow_allows() {
        FoodLot bigLot = lot(FoodCategory.BAKERY, BigDecimal.valueOf(25), NOW.minus(15, ChronoUnit.MINUTES));
        assertTrue(new StandardAccess().canReserve(bigLot, NOW));
    }

    @Test
    void standard_bigLotInEarlyWindow_denies() {
        FoodLot bigLot = lot(FoodCategory.BAKERY, BigDecimal.valueOf(25), NOW.minus(5, ChronoUnit.MINUTES));
        assertFalse(new StandardAccess().canReserve(bigLot, NOW));
    }

    @Test
    void standard_bigLotExactlyAtWindowBorder_allows() {
        FoodLot bigLot = lot(FoodCategory.BAKERY, BigDecimal.valueOf(20), NOW.minus(10, ChronoUnit.MINUTES));
        assertTrue(new StandardAccess().canReserve(bigLot, NOW));
    }

    @Test
    void restricted_returnsCorrectTier() {
        assertEquals(VolunteerTier.RESTRICTED, new RestrictedAccess().tier());
    }

    @Test
    void restricted_bakery_allows() {
        FoodLot bakery = lot(FoodCategory.BAKERY, BigDecimal.valueOf(5), NOW.minus(1, ChronoUnit.HOURS));
        assertTrue(new RestrictedAccess().canReserve(bakery, NOW));
    }

    @Test
    void restricted_grocery_allows() {
        FoodLot grocery = lot(FoodCategory.GROCERY, BigDecimal.valueOf(5), NOW.minus(1, ChronoUnit.HOURS));
        assertTrue(new RestrictedAccess().canReserve(grocery, NOW));
    }

    @Test
    void restricted_preparedMeal_denies() {
        FoodLot meal = lot(FoodCategory.PREPARED_MEAL, BigDecimal.valueOf(5), NOW.minus(1, ChronoUnit.HOURS));
        assertFalse(new RestrictedAccess().canReserve(meal, NOW));
    }

    @Test
    void restricted_vegetables_denies() {
        FoodLot veg = lot(FoodCategory.VEGETABLES, BigDecimal.valueOf(5), NOW.minus(1, ChronoUnit.HOURS));
        assertFalse(new RestrictedAccess().canReserve(veg, NOW));
    }

    @Test
    void restricted_bakeryBigLotInEarlyWindow_denies() {
        FoodLot bigBakery = lot(FoodCategory.BAKERY, BigDecimal.valueOf(25), NOW.minus(5, ChronoUnit.MINUTES));
        assertFalse(new RestrictedAccess().canReserve(bigBakery, NOW));
    }

    @Test
    void restricted_bakeryBigLotAfterEarlyWindow_allows() {
        FoodLot bigBakery = lot(FoodCategory.BAKERY, BigDecimal.valueOf(25), NOW.minus(15, ChronoUnit.MINUTES));
        assertTrue(new RestrictedAccess().canReserve(bigBakery, NOW));
    }

    static Stream<ReservationAccessStrategy> nonTrustedStrategies() {
        return Stream.of(new StandardAccess(), new RestrictedAccess());
    }

    @ParameterizedTest
    @MethodSource("nonTrustedStrategies")
    void nonTrusted_allowsLotJustBelowWeightThreshold(ReservationAccessStrategy strategy) {
        FoodLot smallLot = lot(FoodCategory.BAKERY, new BigDecimal("19.99"), NOW);
        assertTrue(strategy.canReserve(smallLot, NOW));
    }

    @ParameterizedTest
    @MethodSource("nonTrustedStrategies")
    void nonTrusted_deniesExactWeightBeforeWindowEnds(ReservationAccessStrategy strategy) {
        FoodLot bigLot = lot(FoodCategory.BAKERY, BigDecimal.valueOf(20),
                NOW.minus(10, ChronoUnit.MINUTES).plusNanos(1));
        assertFalse(strategy.canReserve(bigLot, NOW));
    }

    @ParameterizedTest
    @MethodSource("nonTrustedStrategies")
    void nonTrusted_allowsExactWeightAtWindowEnd(ReservationAccessStrategy strategy) {
        FoodLot bigLot = lot(FoodCategory.BAKERY, BigDecimal.valueOf(20), NOW.minus(10, ChronoUnit.MINUTES));
        assertTrue(strategy.canReserve(bigLot, NOW));
    }

    @ParameterizedTest
    @MethodSource("nonTrustedStrategies")
    void nonTrusted_doesNotApplyEarlyWindowWithoutPublicationTime(ReservationAccessStrategy strategy) {
        FoodLot bigLot = lot(FoodCategory.BAKERY, BigDecimal.valueOf(20), null);
        assertTrue(strategy.canReserve(bigLot, NOW));
    }
    @Test
    void earlyAccessStartsWhenDestinationIsAssignedNotAtPublication() {
        FoodLot lot = lot(FoodCategory.BAKERY, BigDecimal.valueOf(25), NOW.minus(1, ChronoUnit.HOURS));
        lot.assignDestination(UUID.randomUUID(), NOW.minus(5, ChronoUnit.MINUTES));
        assertFalse(new StandardAccess().canReserve(lot, NOW));
        assertTrue(new TrustedAccess().canReserve(lot, NOW));
        assertTrue(new StandardAccess().canReserve(lot, NOW.plus(5, ChronoUnit.MINUTES)));
    }

}
