package com.example.foodrescue.lot.web;

import com.example.foodrescue.common.LotStatus;

import java.time.Instant;

public record HistoryRow(LotStatus from, LotStatus to, Instant at, String author, String comment) {
}
