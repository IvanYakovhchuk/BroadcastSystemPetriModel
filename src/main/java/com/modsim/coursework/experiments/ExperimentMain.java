package com.modsim.coursework.experiments;

import com.modsim.coursework.SimulationEngine;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Locale;

public final class ExperimentMain {

    private ExperimentMain() {
    }

    public static void main(String[] args) throws IOException {
        Path outDir = resolveOutputDir();
        Files.createDirectories(outDir);

        SimulationEngine engine = new SimulationEngine();

        System.out.println("=== ЕТАП 1: Дослідження перехідного періоду T_пер ===");
        TransientAnalysisRunner transientRunner = new TransientAnalysisRunner(engine);
        TransientAnalysisRunner.TransientReport transientReport = transientRunner.analyzeDefault();
        transientRunner.writeCsv(transientReport, outDir.resolve("transient_trajectories.csv"));

        TransientAnalysisRunner.TrajectoryPoint recPt =
                transientReport.points()[transientReport.recommendedCheckpointIndex()];
        System.out.printf(
                Locale.US,
                "Raw steady: %.0f хв -> T_пер = %.0f хв | Delta_p = %.3f%% | Delta_L = %.3f од.%n",
                transientReport.rawSteadyMin(),
                transientReport.recommendedTPer(),
                recPt.pMaxDiffPct(),
                recPt.lMaxDiff()
        );

        System.out.println("\n=== ЕТАП 2: Визначення кількості повторюваних замірів n_зам ===");
        SampleSizeRunner sampleSizeRunner = new SampleSizeRunner(engine);
        SampleSizeRunner.SampleSizeReport sampleReport =
                sampleSizeRunner.analyze(transientReport.recommendedTPer());
        sampleSizeRunner.writeCsv(sampleReport, outDir.resolve("sample_size_analysis.csv"));

        System.out.printf(
                Locale.US,
                "Max Chebyshev (2%%, N∈{12,16,48}) = %d | Max Chebyshev (2%%, all incl. N=64) = %d | Max Student (2%%, all) = %d | Обране n_зам = %d%n",
                sampleReport.maxChebyshev2PctCoreRange(),
                sampleReport.maxChebyshev2PctAll(),
                sampleReport.maxStudent2Pct(),
                sampleReport.recommendedReplications()
        );
        for (SampleSizeRunner.MetricSampleStats s : sampleReport.stats()) {
            System.out.printf(
                    Locale.US,
                    "  N=%d | %s | mean=%.4f, sigma=%.4f, CV=%.3f%%, Cheb2%%=%d, Cheb1%%=%d, relErr50=%.3f%%%n",
                    s.n(), s.metricName(), s.mean(), s.stdDev(), s.cvPct(),
                    s.chebyshev2Pct(), s.chebyshev1Pct(), s.pilotRelErrPct()
            );
        }

        System.out.println("\n=== ЕТАП 3: Пошук оптимуму методом мультистартового дискретного покоординатного спуску ===");
        OptimizationExperimentRunner optRunner = new OptimizationExperimentRunner(engine);
        OptimizationExperimentRunner.CoordinateDescentReport searchReport = optRunner.runCoordinateDescent(
                transientReport.recommendedTPer(),
                sampleReport.recommendedReplications()
        );
        optRunner.writeSearchTraceCsv(searchReport, outDir.resolve("optimization_search_trace.csv"));

        OptimizationExperimentRunner.NPointSummary searchOpt = searchReport.optimalPoint();
        System.out.printf(
                Locale.US,
                "Старти: %s | Початковий крок Delta_0 = %d%n",
                Arrays.toString(searchReport.startPoints()),
                searchReport.initialStep()
        );
        for (OptimizationExperimentRunner.StartTrajectory tr : searchReport.trajectories()) {
            OptimizationExperimentRunner.NPointSummary loc = tr.localOptPoint();
            System.out.printf(
                    Locale.US,
                    "  Старт #%d: N0=%d -> локальний мінімум N=%d | p=%.2f грн/рік, T=%.6f роки, ітерацій=%d%n",
                    tr.startIndex(), tr.startN(), tr.localOptN(), loc.meanP(), loc.meanT(), tr.steps().size()
            );
        }
        double savedPct = 100.0 * (1.0 - searchReport.uniqueEvaluatedN() / 53.0);
        System.out.printf(
                Locale.US,
                "Оцінено унікальних рівнів N: %d із 53 (%d прогонів, економія обчислень %.1f%%) за %.2f с%n",
                searchReport.uniqueEvaluatedN(),
                searchReport.totalRunsExecuted(),
                savedPct,
                searchReport.elapsedSeconds()
        );
        System.out.printf(
                Locale.US,
                "Знайдений глобальний оптимум N* = %d (T_п=%.4f хв, T_зм=%.4f хв) | p = %.2f ± %.2f грн/рік (eps=%.4f%%) | T = %.6f ± %.6f роки (eps=%.4f%%)%n",
                searchOpt.n(), searchOpt.tPMin(), searchOpt.tZmMin(),
                searchOpt.meanP(), searchOpt.ciHalfP(), searchOpt.relErrP_pct(),
                searchOpt.meanT(), searchOpt.ciHalfT(), searchOpt.relErrT_pct()
        );

        System.out.println("\n=== ЕТАП 4: Контрольний профіль N ∈ {12..64} та однофакторний ANOVA ===");
        OptimizationExperimentRunner.OptimizationReport optReport = optRunner.runFullSweep(
                transientReport.recommendedTPer(),
                sampleReport.recommendedReplications()
        );
        optRunner.writeAllCsv(optReport, outDir.resolve("optimization_all_N.csv"));
        optRunner.writeAnovaCsv(optReport, outDir.resolve("anova_results.csv"));

        OptimizationExperimentRunner.NPointSummary opt = optReport.optimalPoint();
        System.out.printf(
                Locale.US,
                "Контрольний мінімум N* = %d | p = %.2f ± %.2f грн/рік | T = %.6f ± %.6f роки | Збіг із контрольним профілем: %s%n",
                opt.n(),
                opt.meanP(), opt.ciHalfP(),
                opt.meanT(), opt.ciHalfT(),
                searchOpt.n() == opt.n()
        );

        System.out.println("\nТоп-5 найкращих значень N (перевірка перекриття 95% ДІ T із N*):");
        double optLo = opt.meanT() - opt.ciHalfT();
        double optHi = opt.meanT() + opt.ciHalfT();
        for (int i = 0; i < optReport.top5Points().size(); i++) {
            OptimizationExperimentRunner.NPointSummary pt = optReport.top5Points().get(i);
            double lo = pt.meanT() - pt.ciHalfT();
            double hi = pt.meanT() + pt.ciHalfT();
            boolean overlaps = Math.max(optLo, lo) <= Math.min(optHi, hi);
            System.out.printf(
                    Locale.US,
                    "  #%d N=%d (T_п=%.3f хв): p=%.2f±%.2f грн/рік, T=%.6f±%.6f [%.6f; %.6f], eps=%.4f%%, перетин_ДІ=%s%n",
                    i + 1, pt.n(), pt.tPMin(), pt.meanP(), pt.ciHalfP(),
                    pt.meanT(), pt.ciHalfT(), lo, hi, pt.relErrT_pct(), overlaps
            );
        }

        printAnova("Глобальний ANOVA (9 рівнів, T)", optReport.globalAnova9T());
        printAnova("Глобальний ANOVA (9 рівнів, p)", optReport.globalAnova9P());
        printAnova("Глобальний ANOVA (53 рівні, T)", optReport.globalAnova53T());
        printAnova("Глобальний ANOVA (53 рівні, p)", optReport.globalAnova53P());
        printAnova("Локальний ANOVA (топ-5, T)", optReport.localTop5AnovaT());
        printAnova("Локальний ANOVA (топ-5, p)", optReport.localTop5AnovaP());

        System.out.printf(
                Locale.US,
                "%nЧас виконання серії (%d прогонів): %.2f с%n",
                optReport.allPoints().size() * optReport.replicationsPerN(),
                optReport.elapsedSeconds()
        );
        System.out.println("Усі результати збережено у: " + outDir.toAbsolutePath());
    }

    private static void printAnova(String label, StatisticsUtils.AnovaResult a) {
        System.out.printf(
                Locale.US,
                "%s: q=%d, N_tot=%d, df=(%d, %d), MS_b=%.6g, MS_w=%.6g, F=%.4f, F_кр=%.4f, p-val=%.4g, sig=%s | D_f=%.6g, D_r=%.6g%n",
                label, a.levels(), a.totalSamples(), a.dfBetween(), a.dfWithin(),
                a.msBetween(), a.msWithin(), a.fStatistic(), a.fCritical005(), a.pValue(), a.significant(),
                a.textbookDf(), a.textbookDr()
        );
    }

    private static Path resolveOutputDir() {
        Path courseworkFolder = Path.of("coursework");
        if (Files.isDirectory(courseworkFolder) && Files.exists(courseworkFolder.resolve("pom.xml"))) {
            return courseworkFolder.resolve("output").resolve("experiments");
        }
        return Path.of("output", "experiments");
    }
}
