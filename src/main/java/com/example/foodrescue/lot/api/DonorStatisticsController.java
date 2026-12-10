package com.example.foodrescue.lot.api;

import com.example.foodrescue.lot.DonorStatistics;
import com.example.foodrescue.lot.DonorStatisticsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@Tag(name = "Статистика донорів", description = "Показники надійності донорів")
@RestController
@RequestMapping("/api/v1/donor-statistics")
public class DonorStatisticsController {

    private final DonorStatisticsService statisticsService;

    public DonorStatisticsController(DonorStatisticsService statisticsService) {
        this.statisticsService = statisticsService;
    }

    @Operation(summary = "Статистика поточного донора")
    @GetMapping("/me")
    public DonorStatistics getOwn() {
        return statisticsService.getOwn();
    }

    @Operation(summary = "Статистика донора за ідентифікатором")
    @GetMapping("/{donorOrgId}")
    public DonorStatistics getFor(@PathVariable UUID donorOrgId) {
        return statisticsService.getFor(donorOrgId);
    }
}
