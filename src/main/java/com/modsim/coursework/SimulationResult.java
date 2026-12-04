package com.modsim.coursework;

public record SimulationResult(
        String netName,
        SimulationConfig config,
        double annualProfitP,
        double paybackPeriodT,
        double totalRevenueR,
        double totalCostC,
        double accumulatedPauseTime,
        int p7CompletedPauses,
        int p11Arrived,
        int p12QueueRemaining,
        int p16Expired,
        int p23ImmediateFull,
        int p24ImmediatePartial,
        int p25QueuedFull,
        int p26QueuedPartial,
        int inFlightRequests,
        double avgQueueLength,
        long totalEvents
) {
}
