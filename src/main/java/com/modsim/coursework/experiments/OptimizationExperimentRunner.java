package com.modsim.coursework.experiments;

import com.modsim.coursework.SimulationConfig;
import com.modsim.coursework.SimulationEngine;
import com.modsim.coursework.SimulationResult;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.IntStream;

public final class OptimizationExperimentRunner {
    public static final int N_MIN = 12;
    public static final int N_MAX = 64;
    public static final double DEFAULT_MOD_TIME = 28_800.0;
    public static final long DEFAULT_BASE_SEED = 1_000_000L;
    public static final int[] DEFAULT_START_POINTS = {16, 28, 42, 56};
    public static final int DEFAULT_INITIAL_STEP = 4;
    public static final int[] GLOBAL_ANOVA_LEVELS = {12, 16, 20, 24, 32, 40, 48, 56, 64};

    public record NPointSummary(
            int n,
            double tPMin,
            double tZmMin,
            double meanP,
            double stdP,
            double ciHalfP,
            double relErrP_pct,
            double meanT,
            double stdT,
            double ciHalfT,
            double relErrT_pct,
            double meanP11,
            double meanP16,
            double meanP23P24,
            double meanP25,
            double meanP26,
            double meanAvgQueueL,
            double expiredShare_pct,
            double partialShare_pct,
            double[] rawP,
            double[] rawT
    ) {
    }

    public record OptimizationReport(
            double tPer,
            double tMod,
            int replicationsPerN,
            long baseSeed,
            double elapsedSeconds,
            List<NPointSummary> allPoints,
            NPointSummary optimalPoint,
            List<NPointSummary> top5Points,
            StatisticsUtils.AnovaResult globalAnova9T,
            StatisticsUtils.AnovaResult globalAnova9P,
            StatisticsUtils.AnovaResult globalAnova53T,
            StatisticsUtils.AnovaResult globalAnova53P,
            StatisticsUtils.AnovaResult localTop5AnovaT,
            StatisticsUtils.AnovaResult localTop5AnovaP
    ) {
    }

    public record SearchStep(
            int startIndex,
            int startN,
            int iteration,
            int currentN,
            double currentT,
            int stepSize,
            int leftCandN,
            double leftCandT,
            int rightCandN,
            double rightCandT,
            int nextN,
            double nextT,
            String action
    ) {
    }

    public record StartTrajectory(
            int startIndex,
            int startN,
            int localOptN,
            NPointSummary localOptPoint,
            List<SearchStep> steps
    ) {
    }

    public record CoordinateDescentReport(
            double tPer,
            double tMod,
            int replicationsPerN,
            long baseSeed,
            int[] startPoints,
            int initialStep,
            double elapsedSeconds,
            int uniqueEvaluatedN,
            int totalRunsExecuted,
            NPointSummary optimalPoint,
            List<StartTrajectory> trajectories,
            List<NPointSummary> evaluatedPoints
    ) {
    }

    private final SimulationEngine engine;

    public OptimizationExperimentRunner(SimulationEngine engine) {
        this.engine = engine;
    }

    /**
     * Виконує паралельне оцінювання одного рівня {@code n} за фіксованим {@code seed = baseSeed + n * 100_000L}.
     */
    public NPointSummary evaluateN(int n, double tPer, double tMod, int replicationsPerN, long baseSeed) {
        final long levelBaseSeed = baseSeed + n * 100_000L;

        List<SimulationResult> runs = IntStream.range(0, replicationsPerN)
                .parallel()
                .mapToObj(rep -> engine.run(
                        SimulationConfig.builder()
                                .n(n)
                                .tPer(tPer)
                                .tMod(tMod)
                                .seed(levelBaseSeed + rep)
                                .build()
                ))
                .toList();

        double[] rawP = runs.stream().mapToDouble(SimulationResult::annualProfitP).toArray();
        double[] rawT = runs.stream().mapToDouble(SimulationResult::paybackPeriodT).toArray();

        double meanP = StatisticsUtils.mean(rawP);
        double stdP = StatisticsUtils.sampleStdDev(rawP);
        double ciHalfP = StatisticsUtils.confidenceIntervalHalfWidth(stdP, replicationsPerN, 0.05);
        double relErrP = StatisticsUtils.relativeErrorPercent(meanP, ciHalfP);

        double meanT = StatisticsUtils.mean(rawT);
        double stdT = StatisticsUtils.sampleStdDev(rawT);
        double ciHalfT = StatisticsUtils.confidenceIntervalHalfWidth(stdT, replicationsPerN, 0.05);
        double relErrT = StatisticsUtils.relativeErrorPercent(meanT, ciHalfT);

        double meanP11 = runs.stream().mapToDouble(SimulationResult::p11Arrived).average().orElse(0.0);
        double meanP16 = runs.stream().mapToDouble(SimulationResult::p16Expired).average().orElse(0.0);
        double meanP23 = runs.stream().mapToDouble(SimulationResult::p23ImmediateFull).average().orElse(0.0);
        double meanP24 = runs.stream().mapToDouble(SimulationResult::p24ImmediatePartial).average().orElse(0.0);
        double meanP25 = runs.stream().mapToDouble(SimulationResult::p25QueuedFull).average().orElse(0.0);
        double meanP26 = runs.stream().mapToDouble(SimulationResult::p26QueuedPartial).average().orElse(0.0);
        double meanAvgQ = runs.stream().mapToDouble(SimulationResult::avgQueueLength).average().orElse(0.0);

        double meanP23P24 = meanP23 + meanP24;
        double totalServed = meanP23P24 + meanP25 + meanP26;
        double expiredShare = meanP11 > 0.0 ? (meanP16 / meanP11) * 100.0 : 0.0;
        double partialShare = totalServed > 0.0 ? ((meanP24 + meanP26) / totalServed) * 100.0 : 0.0;

        SimulationConfig sampleCfg = runs.getFirst().config();
        return new NPointSummary(
                n,
                sampleCfg.tP(),
                sampleCfg.tZm(),
                meanP,
                stdP,
                ciHalfP,
                relErrP,
                meanT,
                stdT,
                ciHalfT,
                relErrT,
                meanP11,
                meanP16,
                meanP23P24,
                meanP25,
                meanP26,
                meanAvgQ,
                expiredShare,
                partialShare,
                rawP,
                rawT
        );
    }

    public CoordinateDescentReport runCoordinateDescent(double tPer, int replicationsPerN) {
        return runCoordinateDescent(
                tPer,
                DEFAULT_MOD_TIME,
                replicationsPerN,
                DEFAULT_BASE_SEED,
                DEFAULT_START_POINTS,
                DEFAULT_INITIAL_STEP
        );
    }

    /**
     * Мультистартовий дискретний покоординатний спуск з адаптивним дробленням кроку (step /= 2) та мемоізацією.
     */
    public CoordinateDescentReport runCoordinateDescent(
            double tPer,
            double tMod,
            int replicationsPerN,
            long baseSeed,
            int[] startPoints,
            int initialStep
    ) {
        if (startPoints == null || startPoints.length == 0) {
            throw new IllegalArgumentException("startPoints must contain at least one start level");
        }
        if (initialStep < 1) {
            throw new IllegalArgumentException("initialStep must be >= 1");
        }
        for (int sp : startPoints) {
            if (sp < N_MIN || sp > N_MAX) {
                throw new IllegalArgumentException("Start level out of [" + N_MIN + ", " + N_MAX + "]: " + sp);
            }
        }

        long startNs = System.nanoTime();
        Map<Integer, NPointSummary> cache = new LinkedHashMap<>();
        List<StartTrajectory> trajectories = new ArrayList<>(startPoints.length);

        for (int sIdx = 0; sIdx < startPoints.length; sIdx++) {
            int startN = startPoints[sIdx];
            int currentN = startN;
            NPointSummary current = cache.computeIfAbsent(currentN, k -> evaluateN(k, tPer, tMod, replicationsPerN, baseSeed));
            int step = initialStep;
            int iter = 0;
            List<SearchStep> steps = new ArrayList<>();

            while (step >= 1) {
                iter++;
                int leftN = (currentN - step >= N_MIN) ? currentN - step : -1;
                int rightN = (currentN + step <= N_MAX) ? currentN + step : -1;

                NPointSummary leftPt = (leftN >= 0)
                        ? cache.computeIfAbsent(leftN, k -> evaluateN(k, tPer, tMod, replicationsPerN, baseSeed))
                        : null;
                NPointSummary rightPt = (rightN >= 0)
                        ? cache.computeIfAbsent(rightN, k -> evaluateN(k, tPer, tMod, replicationsPerN, baseSeed))
                        : null;

                NPointSummary bestPt = current;
                if (leftPt != null && isBetter(leftPt, bestPt)) {
                    bestPt = leftPt;
                }
                if (rightPt != null && isBetter(rightPt, bestPt)) {
                    bestPt = rightPt;
                }

                double leftT = leftPt != null ? leftPt.meanT() : Double.NaN;
                double rightT = rightPt != null ? rightPt.meanT() : Double.NaN;

                if (bestPt.n() != currentN) {
                    String action = bestPt.n() < currentN ? "MOVE_LEFT" : "MOVE_RIGHT";
                    steps.add(new SearchStep(
                            sIdx + 1, startN, iter, currentN, current.meanT(),
                            step, leftN, leftT, rightN, rightT,
                            bestPt.n(), bestPt.meanT(), action
                    ));
                    currentN = bestPt.n();
                    current = bestPt;
                } else {
                    String action = step > 1 ? "HALVE_STEP" : "CONVERGED";
                    steps.add(new SearchStep(
                            sIdx + 1, startN, iter, currentN, current.meanT(),
                            step, leftN, leftT, rightN, rightT,
                            currentN, current.meanT(), action
                    ));
                    step /= 2;
                }
            }

            trajectories.add(new StartTrajectory(sIdx + 1, startN, currentN, current, List.copyOf(steps)));
        }

        NPointSummary optimal = trajectories.stream()
                .map(StartTrajectory::localOptPoint)
                .min(Comparator.comparingDouble(NPointSummary::meanT)
                        .thenComparing(Comparator.comparingDouble(NPointSummary::meanP).reversed()))
                .orElseThrow();

        List<NPointSummary> evaluatedPoints = cache.values().stream()
                .sorted(Comparator.comparingInt(NPointSummary::n))
                .toList();

        int uniqueEvaluatedN = cache.size();
        int totalRunsExecuted = uniqueEvaluatedN * replicationsPerN;
        double elapsedSeconds = (System.nanoTime() - startNs) / 1_000_000_000.0;

        return new CoordinateDescentReport(
                tPer,
                tMod,
                replicationsPerN,
                baseSeed,
                Arrays.copyOf(startPoints, startPoints.length),
                initialStep,
                elapsedSeconds,
                uniqueEvaluatedN,
                totalRunsExecuted,
                optimal,
                List.copyOf(trajectories),
                evaluatedPoints
        );
    }

    private static boolean isBetter(NPointSummary cand, NPointSummary current) {
        return cand.meanT() < current.meanT()
                || (cand.meanT() == current.meanT() && cand.meanP() > current.meanP());
    }

    public OptimizationReport runFullSweep(double tPer, int replicationsPerN) {
        return runFullSweep(tPer, DEFAULT_MOD_TIME, replicationsPerN, DEFAULT_BASE_SEED);
    }

    public OptimizationReport runFullSweep(double tPer, double tMod, int replicationsPerN, long baseSeed) {
        long startNs = System.nanoTime();
        List<NPointSummary> allPoints = new ArrayList<>(N_MAX - N_MIN + 1);

        for (int n = N_MIN; n <= N_MAX; n++) {
            allPoints.add(evaluateN(n, tPer, tMod, replicationsPerN, baseSeed));
        }

        List<NPointSummary> sortedByT = allPoints.stream()
                .sorted(Comparator.comparingDouble(NPointSummary::meanT)
                        .thenComparing(Comparator.comparingDouble(NPointSummary::meanP).reversed()))
                .toList();

        NPointSummary optimal = sortedByT.getFirst();
        List<NPointSummary> top5 = sortedByT.subList(0, Math.min(5, sortedByT.size()));

        double[][] g9T = new double[GLOBAL_ANOVA_LEVELS.length][];
        double[][] g9P = new double[GLOBAL_ANOVA_LEVELS.length][];
        for (int i = 0; i < GLOBAL_ANOVA_LEVELS.length; i++) {
            int lvl = GLOBAL_ANOVA_LEVELS[i];
            NPointSummary pt = allPoints.get(lvl - N_MIN);
            g9T[i] = pt.rawT();
            g9P[i] = pt.rawP();
        }

        double[][] g53T = new double[allPoints.size()][];
        double[][] g53P = new double[allPoints.size()][];
        for (int i = 0; i < allPoints.size(); i++) {
            g53T[i] = allPoints.get(i).rawT();
            g53P[i] = allPoints.get(i).rawP();
        }

        double[][] l5T = new double[top5.size()][];
        double[][] l5P = new double[top5.size()][];
        for (int i = 0; i < top5.size(); i++) {
            l5T[i] = top5.get(i).rawT();
            l5P[i] = top5.get(i).rawP();
        }

        StatisticsUtils.AnovaResult global9T = StatisticsUtils.oneWayAnova(g9T);
        StatisticsUtils.AnovaResult global9P = StatisticsUtils.oneWayAnova(g9P);
        StatisticsUtils.AnovaResult global53T = StatisticsUtils.oneWayAnova(g53T);
        StatisticsUtils.AnovaResult global53P = StatisticsUtils.oneWayAnova(g53P);
        StatisticsUtils.AnovaResult local5T = StatisticsUtils.oneWayAnova(l5T);
        StatisticsUtils.AnovaResult local5P = StatisticsUtils.oneWayAnova(l5P);

        double elapsedSeconds = (System.nanoTime() - startNs) / 1_000_000_000.0;

        return new OptimizationReport(
                tPer,
                tMod,
                replicationsPerN,
                baseSeed,
                elapsedSeconds,
                List.copyOf(allPoints),
                optimal,
                List.copyOf(top5),
                global9T,
                global9P,
                global53T,
                global53P,
                local5T,
                local5P
        );
    }

    public void writeAllCsv(OptimizationReport report, Path path) throws IOException {
        Path parent = path.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        StringBuilder sb = new StringBuilder();
        sb.append("N;tP_min;tZm_min;meanP;stdP;ciHalfP;relErrP_pct;meanT;stdT;ciHalfT;relErrT_pct;")
                .append("meanP11;meanP16;meanP23P24;meanP25;meanP26;meanAvgQueueL;expiredShare_pct;partialShare_pct")
                .append(System.lineSeparator());
        for (NPointSummary p : report.allPoints()) {
            sb.append(String.format(
                    Locale.US,
                    "%d;%.4f;%.4f;%.2f;%.2f;%.2f;%.4f;%.6f;%.6f;%.6f;%.4f;%.2f;%.2f;%.2f;%.2f;%.2f;%.4f;%.4f;%.4f%n",
                    p.n(), p.tPMin(), p.tZmMin(),
                    p.meanP(), p.stdP(), p.ciHalfP(), p.relErrP_pct(),
                    p.meanT(), p.stdT(), p.ciHalfT(), p.relErrT_pct(),
                    p.meanP11(), p.meanP16(), p.meanP23P24(), p.meanP25(), p.meanP26(),
                    p.meanAvgQueueL(), p.expiredShare_pct(), p.partialShare_pct()
            ));
        }
        Files.writeString(path, sb.toString(), StandardCharsets.UTF_8);
    }

    public void writeAnovaCsv(OptimizationReport report, Path path) throws IOException {
        Path parent = path.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        StringBuilder sb = new StringBuilder();
        sb.append("analysis;levels;total_samples;df_between;df_within;ss_between;ss_within;")
                .append("ms_between;ms_within;f_statistic;f_critical_005;p_value;significant;")
                .append("textbook_Df;textbook_Dr;textbook_ratio")
                .append(System.lineSeparator());

        appendAnovaCsvRow(sb, "Global 9 levels (T)", report.globalAnova9T());
        appendAnovaCsvRow(sb, "Global 9 levels (p)", report.globalAnova9P());
        appendAnovaCsvRow(sb, "Global 53 levels (T)", report.globalAnova53T());
        appendAnovaCsvRow(sb, "Global 53 levels (p)", report.globalAnova53P());
        appendAnovaCsvRow(sb, "Local top-5 (T)", report.localTop5AnovaT());
        appendAnovaCsvRow(sb, "Local top-5 (p)", report.localTop5AnovaP());

        Files.writeString(path, sb.toString(), StandardCharsets.UTF_8);
    }

    public void writeSearchTraceCsv(CoordinateDescentReport report, Path path) throws IOException {
        Path parent = path.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        StringBuilder sb = new StringBuilder();
        sb.append("start_idx;start_N;iter;current_N;current_T;step;left_N;left_T;right_N;right_T;next_N;next_T;action")
                .append(System.lineSeparator());
        for (StartTrajectory tr : report.trajectories()) {
            for (SearchStep s : tr.steps()) {
                String leftNStr = s.leftCandN() >= 0 ? Integer.toString(s.leftCandN()) : "";
                String leftTStr = s.leftCandN() >= 0 ? String.format(Locale.US, "%.6f", s.leftCandT()) : "";
                String rightNStr = s.rightCandN() >= 0 ? Integer.toString(s.rightCandN()) : "";
                String rightTStr = s.rightCandN() >= 0 ? String.format(Locale.US, "%.6f", s.rightCandT()) : "";
                sb.append(String.format(
                        Locale.US,
                        "%d;%d;%d;%d;%.6f;%d;%s;%s;%s;%s;%d;%.6f;%s%n",
                        s.startIndex(), s.startN(), s.iteration(),
                        s.currentN(), s.currentT(), s.stepSize(),
                        leftNStr, leftTStr, rightNStr, rightTStr,
                        s.nextN(), s.nextT(), s.action()
                ));
            }
        }
        Files.writeString(path, sb.toString(), StandardCharsets.UTF_8);
    }

    private void appendAnovaCsvRow(StringBuilder sb, String name, StatisticsUtils.AnovaResult a) {
        sb.append(String.format(
                Locale.US,
                "%s;%d;%d;%d;%d;%.6g;%.6g;%.6g;%.6g;%.4f;%.4f;%.6g;%s;%.6g;%.6g;%.4f%n",
                name, a.levels(), a.totalSamples(), a.dfBetween(), a.dfWithin(),
                a.ssBetween(), a.ssWithin(), a.msBetween(), a.msWithin(),
                a.fStatistic(), a.fCritical005(), a.pValue(), a.significant(),
                a.textbookDf(), a.textbookDr(), a.textbookRatio()
        ));
    }
}
