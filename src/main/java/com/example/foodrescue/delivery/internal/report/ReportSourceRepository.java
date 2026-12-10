package com.example.foodrescue.delivery.internal.report;

import com.example.foodrescue.common.FoodLot;
import com.example.foodrescue.delivery.internal.Delivery;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Read-only projection over public common entities and delivery's own tables.
 */
public interface ReportSourceRepository extends Repository<FoodLot, UUID> {
    @Query(
            "select l from FoodLot l where l.createdAt >= :start and l.createdAt < :end and (:filterDonor"
                    + " = false or l.donorOrgId = :donor)")
    Page<FoodLot> cohort(
            Instant start, Instant end, UUID donor, boolean filterDonor, Pageable pageable);

    @Query(
            "select count(d) from Delivery d left join d.destinationPoint p where d.lot.status ="
                    + " com.example.foodrescue.common.LotStatus.FAILED and d.failedAt is null and"
                    + " (:filterDonor = false or d.lot.donorOrgId = :donor) and (:filterFund = false or"
                    + " p.organizationId = :fund)")
    long legacyFailures(UUID donor, UUID fund, boolean filterDonor, boolean filterFund);

    @Query(
            "select d from Delivery d join fetch d.lot l left join fetch d.destinationPoint p where"
                    + " ((d.confirmedAt >= :start and d.confirmedAt < :end) or (d.failedAt >= :start and"
                    + " d.failedAt < :end)) and (:filterDonor = false or l.donorOrgId = :donor) and"
                    + " (:filterFund = false or p.organizationId = :fund) order by d.id")
    List<Delivery> finished(
            Instant start, Instant end, UUID donor, UUID fund, boolean filterDonor, boolean filterFund);
}
