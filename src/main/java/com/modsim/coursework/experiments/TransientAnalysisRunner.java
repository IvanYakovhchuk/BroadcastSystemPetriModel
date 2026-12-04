package com.modsim.coursework.experiments;

import com.modsim.coursework.BroadcastPetriSim;
import com.modsim.coursework.PetriNetFactory;
import com.modsim.coursework.SimulationConfig;
import com.modsim.coursework.SimulationEngine;
import com.modsim.coursework.SimulationResult;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.stream.IntStream;

public final class TransientAnalysisRunner {

    public static final int DEFAULT_TRAJECTORIES = 6;
    public static final double DEFAULT_GRID_STEP = 120.0;
    public static final double DEFAULT_MOD_TIME = 14_400.0; // 15 діб по 960 хв
    public static final long DEFAULT_BASE_SEED = 10_000L;

    public record TrajectoryPoint(
            double tMin,
            double[] profitsP,
            double[] avgQueuesL,
            double[] paybacksT,
            double pMaxDiff,
            double pMaxDiffPct,
            double lMaxDiff,
            double meanP,
            double meanL,
            double meanT
    ) {
    }

    public record TransientReport(
            int numTrajectories,
            double gridStep,
            double totalModTime,
            TrajectoryPoint[] points,
            double rawSteadyMin,
            double recommendedTPer,
            int recommendedCheckpointIndex,
            SimulationResult[] finalResults
    ) {
    }

    private final SimulationEngine engine;

    public TransientAnalysisRunner(SimulationEngine engine) {
        this.engine = engine;
    }

    public TransientReport analyzeDefault() {
        return analyze(
                SimulationConfig.builder().tPer(0.0).tMod(DEFAULT_MOD_TIME).build(),
                DEFAULT_TRAJECTORIES,
                DEFAULT_GRID_STEP,
                DEFAULT_MOD_TIME,
                DEFAULT_BASE_SEED
        );
    }

    public TransientReport analyze(
            SimulationConfig baseTemplate,
            int numRuns,
            double gridStep,
            double totalModTime,
            long baseSeed
    ) {
        if (numRuns < 4) {
            throw new IllegalArgumentException("At least 4 trajectories are required by methodology");
        }
        int numPoints = (int) Math.round(totalModTime / gridStep);
        double[][] pSeries = new double[numRuns][numPoints];
        double[][] lSeries = new double[numRuns][numPoints];
        double[][] tSeries = new double[numRuns][numPoints];
        SimulationResult[] finalResults = new SimulationResult[numRuns];

        IntStream.range(0, numRuns).parallel().forEach(runIdx -> {
            SimulationConfig cfg = baseTemplate.toBuilder()
                    .tPer(0.0)
                    .tMod(totalModTime)
                    .seed(baseSeed + runIdx)
                    .build();

            CheckpointTracker tracker = new CheckpointTracker(
                    cfg, gridStep, numPoints, pSeries[runIdx], lSeries[runIdx], tSeries[runIdx]
            );
            finalResults[runIdx] = engine.run(cfg, null, tracker);
        });

        TrajectoryPoint[] points = new TrajectoryPoint[numPoints];
        for (int k = 0; k < numPoints; k++) {
            double tMin = (k + 1) * gridStep;
            double[] ps = new double[numRuns];
            double[] ls = new double[numRuns];
            double[] ts = new double[numRuns];
            double minP = Double.POSITIVE_INFINITY;
            double maxP = Double.NEGATIVE_INFINITY;
            double minL = Double.POSITIVE_INFINITY;
            double maxL = Double.NEGATIVE_INFINITY;

            for (int r = 0; r < numRuns; r++) {
                ps[r] = pSeries[r][k];
                ls[r] = lSeries[r][k];
                ts[r] = tSeries[r][k];
                minP = Math.min(minP, ps[r]);
                maxP = Math.max(maxP, ps[r]);
                minL = Math.min(minL, ls[r]);
                maxL = Math.max(maxL, ls[r]);
            }

            double meanP = StatisticsUtils.mean(ps);
            double meanL = StatisticsUtils.mean(ls);
            double meanT = StatisticsUtils.mean(ts);
            double pDiff = maxP - minP;
            double pDiffPct = meanP != 0.0 ? (pDiff / Math.abs(meanP)) * 100.0 : 0.0;
            double lDiff = maxL - minL;

            points[k] = new TrajectoryPoint(tMin, ps, ls, ts, pDiff, pDiffPct, lDiff, meanP, meanL, meanT);
        }

        double finalMeanL = points[numPoints - 1].meanL();
        int stableIdx = numPoints - 1;
        for (int k = 0; k < numPoints; k++) {
            if (points[k].tMin() < 240.0 - SimulationConfig.EPS) {
                continue;
            }
            boolean allSubsequentStable = true;
            for (int m = k; m < numPoints; m++) {
                double relQueueDiff = finalMeanL > 0.0
                        ? Math.abs(points[m].meanL() - finalMeanL) / finalMeanL
                        : 0.0;
                if (points[m].pMaxDiffPct() >= 2.0 || relQueueDiff >= 0.15) {
                    allSubsequentStable = false;
                    break;
                }
            }
            if (allSubsequentStable) {
                stableIdx = k;
                break;
            }
        }

        double rawSteadyMin = points[stableIdx].tMin();
        double dayLen = baseTemplate.tDob();
        double recommendedTPer = Math.max(dayLen, Math.ceil(rawSteadyMin / dayLen) * dayLen);
        int recIdx = Math.min(numPoints - 1, Math.max(0, (int) Math.round(recommendedTPer / gridStep) - 1));

        return new TransientReport(
                numRuns, gridStep, totalModTime, points, rawSteadyMin, recommendedTPer, recIdx, finalResults
        );
    }

    public void writeCsv(TransientReport report, Path path) throws IOException {
        Path parent = path.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        int n = report.numTrajectories();
        StringBuilder sb = new StringBuilder();
        sb.append("t_min");
        for (int i = 1; i <= n; i++) {
            sb.append(";p_run").append(i);
        }
        sb.append(";p_max_diff_pct");
        for (int i = 1; i <= n; i++) {
            sb.append(";L_run").append(i);
        }
        sb.append(";L_max_diff");
        for (int i = 1; i <= n; i++) {
            sb.append(";T_run").append(i);
        }
        sb.append(System.lineSeparator());

        for (TrajectoryPoint pt : report.points()) {
            sb.append(String.format(Locale.US, "%.1f", pt.tMin()));
            for (double v : pt.profitsP()) {
                sb.append(String.format(Locale.US, ";%.2f", v));
            }
            sb.append(String.format(Locale.US, ";%.4f", pt.pMaxDiffPct()));
            for (double v : pt.avgQueuesL()) {
                sb.append(String.format(Locale.US, ";%.4f", v));
            }
            sb.append(String.format(Locale.US, ";%.4f", pt.lMaxDiff()));
            for (double v : pt.paybacksT()) {
                sb.append(String.format(Locale.US, ";%.6f", v));
            }
            sb.append(System.lineSeparator());
        }
        Files.writeString(path, sb.toString(), StandardCharsets.UTF_8);
    }

    private static final class CheckpointTracker implements Consumer<BroadcastPetriSim> {
        private final SimulationConfig config;
        private final double gridStep;
        private final int numPoints;
        private final double[] pOut;
        private final double[] lOut;
        private final double[] tOut;

        private boolean initialized;
        private int nextIdx;
        private double prevT;
        private double prevR;
        private double prevPause;
        private double prevArea;
        private int prevP2;
        private int prevQ;

        private CheckpointTracker(
                SimulationConfig config,
                double gridStep,
                int numPoints,
                double[] pOut,
                double[] lOut,
                double[] tOut
        ) {
            this.config = config;
            this.gridStep = gridStep;
            this.numPoints = numPoints;
            this.pOut = pOut;
            this.lOut = lOut;
            this.tOut = tOut;
        }

        @Override
        public void accept(BroadcastPetriSim sim) {
            double currT = sim.getCurrentTime();
            if (!initialized && currT <= SimulationConfig.EPS) {
                initialized = true;
                snapshotFrom(sim, currT);
                return;
            }
            initialized = true;

            while (nextIdx < numPoints) {
                double tk = (nextIdx + 1) * gridStep;
                if (tk < currT - SimulationConfig.EPS) {
                    double dt = tk - prevT;
                    double pauseAtTk = prevPause + (prevP2 == 1 ? dt : 0.0);
                    double areaAtTk = prevArea + prevQ * dt;
                    recordPoint(nextIdx, tk, prevR, pauseAtTk, areaAtTk);
                    nextIdx++;
                } else if (Math.abs(currT - tk) <= SimulationConfig.EPS) {
                    recordPoint(
                            nextIdx,
                            tk,
                            sim.getRevenueR(),
                            sim.getAccumulatedPauseTime(),
                            sim.getIntegratedQueueArea()
                    );
                    nextIdx++;
                } else {
                    break;
                }
            }
            snapshotFrom(sim, currT);
        }

        private void snapshotFrom(BroadcastPetriSim sim, double currT) {
            this.prevT = currT;
            this.prevR = sim.getRevenueR();
            this.prevPause = sim.getAccumulatedPauseTime();
            this.prevArea = sim.getIntegratedQueueArea();
            this.prevP2 = sim.getMark(PetriNetFactory.P2);
            this.prevQ = sim.getMark(PetriNetFactory.P12);
        }

        private void recordPoint(int idx, double tk, double revR, double pauseTime, double queueArea) {
            double meanL = queueArea / tk;
            double cost = config.cMov() * pauseTime;
            double profit = (revR - cost) * (config.tDob() * config.dRik()) / tk;
            double payback = profit > 0.0 ? config.capexS() / profit : Double.POSITIVE_INFINITY;
            pOut[idx] = profit;
            lOut[idx] = meanL;
            tOut[idx] = payback;
        }
    }
}
