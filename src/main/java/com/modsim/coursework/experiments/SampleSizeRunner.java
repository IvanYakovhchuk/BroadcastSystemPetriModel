package com.modsim.coursework.experiments;

import com.modsim.coursework.SimulationConfig;
import com.modsim.coursework.SimulationEngine;
import com.modsim.coursework.SimulationResult;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.IntStream;

public final class SampleSizeRunner {

    public static final int DEFAULT_PILOT_REPLICATIONS = 50;
    public static final double DEFAULT_MOD_TIME = 28_800.0;
    public static final double CONFIDENCE_BETA = 0.95;
    public static final double SIGNIFICANCE_ALPHA = 0.05;
    public static final long DEFAULT_BASE_SEED = 50_000L;

    public record MetricSampleStats(
            int n,
            String metricName,
            int pilotReplications,
            double mean,
            double stdDev,
            double cvPct,
            int chebyshev2Pct,
            int chebyshev1Pct,
            int chebyshev05Pct,
            int student2Pct,
            double pilotCiHalfWidth,
            double pilotRelErrPct
    ) {
    }

    public record SampleSizeReport(
            double tPer,
            double tMod,
            int pilotReplications,
            List<MetricSampleStats> stats,
            int maxChebyshev2PctCoreRange,
            int maxChebyshev2PctAll,
            int maxChebyshev1Pct,
            int maxStudent2Pct,
            int recommendedReplications
    ) {
    }

    private final SimulationEngine engine;

    public SampleSizeRunner(SimulationEngine engine) {
        this.engine = engine;
    }

    public SampleSizeReport analyze(double tPer) {
        return analyze(tPer, DEFAULT_MOD_TIME, DEFAULT_PILOT_REPLICATIONS, DEFAULT_BASE_SEED);
    }

    public SampleSizeReport analyze(double tPer, double tMod, int pilotReplications, long baseSeed) {
        int[] testNs = {16, 12, 48, 64};
        List<MetricSampleStats> stats = new ArrayList<>();
        int maxCheb2CoreRange = 0;
        int maxCheb2All = 0;
        int maxCheb1 = 0;
        int maxStudent2All = 0;

        for (int idx = 0; idx < testNs.length; idx++) {
            int n = testNs[idx];
            long offset = baseSeed + (idx + 1L) * 10_000L;

            List<SimulationResult> runs = IntStream.range(0, pilotReplications)
                    .parallel()
                    .mapToObj(rep -> engine.run(
                            SimulationConfig.builder()
                                    .n(n)
                                    .tPer(tPer)
                                    .tMod(tMod)
                                    .seed(offset + rep)
                                    .build()
                    ))
                    .toList();

            double[] pVals = runs.stream().mapToDouble(SimulationResult::annualProfitP).toArray();
            double[] tVals = runs.stream().mapToDouble(SimulationResult::paybackPeriodT).toArray();

            MetricSampleStats pStats = computeStats(n, "p (річний прибуток, грн/рік)", pVals);
            MetricSampleStats tStats = computeStats(n, "T (період окупності, роки)", tVals);
            stats.add(pStats);
            stats.add(tStats);

            int levelCheb2 = Math.max(pStats.chebyshev2Pct(), tStats.chebyshev2Pct());
            if (n <= 48) {
                maxCheb2CoreRange = Math.max(maxCheb2CoreRange, levelCheb2);
            }
            maxCheb2All = Math.max(maxCheb2All, levelCheb2);
            maxCheb1 = Math.max(maxCheb1, Math.max(pStats.chebyshev1Pct(), tStats.chebyshev1Pct()));
            maxStudent2All = Math.max(maxStudent2All, Math.max(pStats.student2Pct(), tStats.student2Pct()));
        }

        int recommended = Math.max(30, Math.max(maxCheb2CoreRange, (int) Math.ceil(1.25 * maxStudent2All)));
        return new SampleSizeReport(
                tPer, tMod, pilotReplications, List.copyOf(stats),
                maxCheb2CoreRange, maxCheb2All, maxCheb1, maxStudent2All, recommended
        );
    }

    private MetricSampleStats computeStats(int n, String metricName, double[] values) {
        int count = values.length;
        double mean = StatisticsUtils.mean(values);
        double stdDev = StatisticsUtils.sampleStdDev(values);
        double absMean = Math.abs(mean);
        double cvPct = absMean > 0.0 ? (stdDev / absMean) * 100.0 : 0.0;

        int cheb2 = StatisticsUtils.chebyshevReplications(stdDev, 0.02 * absMean, CONFIDENCE_BETA);
        int cheb1 = StatisticsUtils.chebyshevReplications(stdDev, 0.01 * absMean, CONFIDENCE_BETA);
        int cheb05 = StatisticsUtils.chebyshevReplications(stdDev, 0.005 * absMean, CONFIDENCE_BETA);
        int student2 = computeStudentRequiredN(mean, stdDev, 2.0);

        double halfWidth = StatisticsUtils.confidenceIntervalHalfWidth(stdDev, count, SIGNIFICANCE_ALPHA);
        double relErrPct = StatisticsUtils.relativeErrorPercent(mean, halfWidth);

        return new MetricSampleStats(
                n, metricName, count, mean, stdDev, cvPct,
                cheb2, cheb1, cheb05, student2, halfWidth, relErrPct
        );
    }

    private int computeStudentRequiredN(double mean, double stdDev, double maxRelErrPct) {
        if (stdDev == 0.0) {
            return 2;
        }
        double absMean = Math.abs(mean);
        if (absMean <= SimulationConfig.EPS) {
            throw new IllegalArgumentException("Mean must be non-zero for relative error calculation");
        }
        int nEst = Math.max(2, (int) Math.ceil(Math.pow(1.959964 * stdDev / (maxRelErrPct / 100.0 * absMean), 2)));
        while (true) {
            double hw = StatisticsUtils.confidenceIntervalHalfWidth(stdDev, nEst, SIGNIFICANCE_ALPHA);
            double err = StatisticsUtils.relativeErrorPercent(mean, hw);
            if (err <= maxRelErrPct) {
                return nEst;
            }
            nEst++;
        }
    }

    public void writeCsv(SampleSizeReport report, Path path) throws IOException {
        Path parent = path.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        StringBuilder sb = new StringBuilder();
        sb.append("N;metric;pilot_n;mean;std_dev;cv_pct;chebyshev_2pct;chebyshev_1pct;chebyshev_05pct;student_2pct;pilot_ci_half_width;pilot_rel_err_pct")
                .append(System.lineSeparator());
        for (MetricSampleStats s : report.stats()) {
            sb.append(String.format(
                    Locale.US,
                    "%d;%s;%d;%.4f;%.4f;%.4f;%d;%d;%d;%d;%.4f;%.4f%n",
                    s.n(), s.metricName(), s.pilotReplications(),
                    s.mean(), s.stdDev(), s.cvPct(),
                    s.chebyshev2Pct(), s.chebyshev1Pct(), s.chebyshev05Pct(),
                    s.student2Pct(), s.pilotCiHalfWidth(), s.pilotRelErrPct()
            ));
        }
        Files.writeString(path, sb.toString(), StandardCharsets.UTF_8);
    }
}
