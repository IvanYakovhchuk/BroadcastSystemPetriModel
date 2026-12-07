package com.modsim.coursework.experiments;

import com.modsim.coursework.SimulationEngine;
import com.modsim.coursework.SimulationResult;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ExperimentsTest {

    private final SimulationEngine engine = new SimulationEngine();

    @Test
    void statisticsUtilsMatchKnownReferenceValues() {
        double[] sample = {10.0, 12.0, 14.0, 16.0, 18.0};
        assertEquals(14.0, StatisticsUtils.mean(sample), 1e-12);
        assertEquals(Math.sqrt(10.0), StatisticsUtils.sampleStdDev(sample), 1e-12);

        // Формула (3.5) методички: при beta = 0.95 та eps = sigma потрібно рівно 20 замірів
        assertEquals(20, StatisticsUtils.chebyshevReplications(2.5, 2.5, 0.95));
        assertEquals(80, StatisticsUtils.chebyshevReplications(2.5, 1.25, 0.95));

        assertEquals(12.706205, StatisticsUtils.studentTQuantile(1, 0.05), 1e-6);
        assertEquals(2.045230, StatisticsUtils.studentTQuantile(29, 0.05), 1e-6);
        assertEquals(1.979930, StatisticsUtils.studentTQuantile(120, 0.05), 1e-6);
        assertEquals(1.959964, StatisticsUtils.studentTQuantile(250, 0.05), 1e-6);

        double hw = StatisticsUtils.confidenceIntervalHalfWidth(Math.sqrt(10.0), 5, 0.05);
        assertEquals(2.776445 * Math.sqrt(10.0) / Math.sqrt(5.0), hw, 1e-6);
        assertEquals((hw / 14.0) * 100.0, StatisticsUtils.relativeErrorPercent(14.0, hw), 1e-9);

        double[][] groups = {
                {2.0, 4.0, 6.0},
                {8.0, 10.0, 12.0},
                {14.0, 16.0, 18.0}
        };
        StatisticsUtils.AnovaResult anova = StatisticsUtils.oneWayAnova(groups);
        assertEquals(3, anova.levels());
        assertEquals(9, anova.totalSamples());
        assertEquals(2, anova.dfBetween());
        assertEquals(6, anova.dfWithin());
        assertEquals(216.0, anova.ssBetween(), 1e-9);
        assertEquals(24.0, anova.ssWithin(), 1e-9);
        assertEquals(108.0, anova.msBetween(), 1e-9);
        assertEquals(4.0, anova.msWithin(), 1e-9);
        assertEquals(27.0, anova.fStatistic(), 1e-9);
        assertEquals(5.143253, anova.fCritical005(), 1e-4);
        assertTrue(anova.significant());
        assertTrue(anova.pValue() < 0.002);

        double[][] equalGroups = {
                {5.0, 5.0, 5.0},
                {5.0, 5.0, 5.0}
        };
        StatisticsUtils.AnovaResult zeroAnova = StatisticsUtils.oneWayAnova(equalGroups);
        assertEquals(0.0, zeroAnova.fStatistic(), 1e-12);
        assertFalse(zeroAnova.significant());
    }

    @Test
    void transientFinalPointMatchesSimulationResult() {
        TransientAnalysisRunner runner = new TransientAnalysisRunner(engine);
        TransientAnalysisRunner.TransientReport report = runner.analyzeDefault();

        assertEquals(6, report.numTrajectories());
        assertEquals(120, report.points().length);

        TransientAnalysisRunner.TrajectoryPoint lastPt = report.points()[report.points().length - 1];
        assertEquals(TransientAnalysisRunner.DEFAULT_MOD_TIME, lastPt.tMin(), 1e-9);

        for (int i = 0; i < report.numTrajectories(); i++) {
            SimulationResult res = report.finalResults()[i];
            assertEquals(res.annualProfitP(), lastPt.profitsP()[i], 1e-6, "Profit mismatch on run " + i);
            assertEquals(res.avgQueueLength(), lastPt.avgQueuesL()[i], 1e-6, "Queue mismatch on run " + i);
            assertEquals(res.paybackPeriodT(), lastPt.paybacksT()[i], 1e-6, "Payback mismatch on run " + i);
        }

        assertTrue(report.recommendedTPer() >= 960.0);
        assertEquals(0.0, report.recommendedTPer() % 960.0, 1e-9);
    }

    @Test
    void parallelOptimizationIsBitwiseReproducible() {
        OptimizationExperimentRunner runner = new OptimizationExperimentRunner(engine);
        OptimizationExperimentRunner.OptimizationReport first =
                runner.runFullSweep(960.0, 28_800.0, 8, 777_000L);
        OptimizationExperimentRunner.OptimizationReport second =
                runner.runFullSweep(960.0, 28_800.0, 8, 777_000L);

        assertEquals(53, first.allPoints().size());
        assertEquals(first.optimalPoint().n(), second.optimalPoint().n());
        assertEquals(first.globalAnova9T().fStatistic(), second.globalAnova9T().fStatistic(), 1e-12);

        for (int i = 0; i < first.allPoints().size(); i++) {
            OptimizationExperimentRunner.NPointSummary a = first.allPoints().get(i);
            OptimizationExperimentRunner.NPointSummary b = second.allPoints().get(i);
            assertEquals(a.n(), b.n());
            assertEquals(a.meanP(), b.meanP(), 1e-12);
            assertEquals(a.meanT(), b.meanT(), 1e-12);
            assertEquals(a.stdT(), b.stdT(), 1e-12);
        }
    }

    @Test
    void fullSweepSatisfiesTwoPercentRelativeErrorRequirement() {
        TransientAnalysisRunner transientRunner = new TransientAnalysisRunner(engine);
        TransientAnalysisRunner.TransientReport transientReport = transientRunner.analyzeDefault();

        SampleSizeRunner sampleSizeRunner = new SampleSizeRunner(engine);
        SampleSizeRunner.SampleSizeReport sampleReport =
                sampleSizeRunner.analyze(transientReport.recommendedTPer());

        OptimizationExperimentRunner optRunner = new OptimizationExperimentRunner(engine);
        OptimizationExperimentRunner.OptimizationReport optReport = optRunner.runFullSweep(
                transientReport.recommendedTPer(),
                sampleReport.recommendedReplications()
        );

        assertEquals(53, optReport.allPoints().size());
        assertTrue(optReport.globalAnova9T().significant(), "Глобальний вплив N на T має бути статистично значущим");
        assertTrue(optReport.optimalPoint().n() >= 12 && optReport.optimalPoint().n() <= 64);

        for (OptimizationExperimentRunner.NPointSummary pt : optReport.allPoints()) {
            assertTrue(
                    pt.relErrT_pct() <= 2.0,
                    "Похибка T перевищує 2% при N=" + pt.n() + ": " + pt.relErrT_pct()
            );
            assertTrue(
                    pt.relErrP_pct() <= 2.0,
                    "Похибка p перевищує 2% при N=" + pt.n() + ": " + pt.relErrP_pct()
            );
        }
    }

    @Test
    void multiStartCoordinateDescentFindsGlobalOptimumWithFewerEvaluations() {
        OptimizationExperimentRunner optRunner = new OptimizationExperimentRunner(engine);
        OptimizationExperimentRunner.CoordinateDescentReport report = optRunner.runCoordinateDescent(
                7680.0,
                OptimizationExperimentRunner.DEFAULT_MOD_TIME,
                54,
                OptimizationExperimentRunner.DEFAULT_BASE_SEED,
                OptimizationExperimentRunner.DEFAULT_START_POINTS,
                OptimizationExperimentRunner.DEFAULT_INITIAL_STEP
        );

        assertEquals(4, report.trajectories().size());
        assertEquals(14, report.optimalPoint().n());
        assertTrue(report.uniqueEvaluatedN() < 53, "Пошук має оцінити менше рівнів N, ніж повний перебір");
        assertEquals(report.uniqueEvaluatedN() * 54, report.totalRunsExecuted());
        assertTrue(report.optimalPoint().relErrT_pct() <= 2.0);

        OptimizationExperimentRunner.CoordinateDescentReport quickFirst = optRunner.runCoordinateDescent(
                960.0, 28_800.0, 8, 777_000L,
                OptimizationExperimentRunner.DEFAULT_START_POINTS,
                OptimizationExperimentRunner.DEFAULT_INITIAL_STEP
        );
        OptimizationExperimentRunner.CoordinateDescentReport quickSecond = optRunner.runCoordinateDescent(
                960.0, 28_800.0, 8, 777_000L,
                OptimizationExperimentRunner.DEFAULT_START_POINTS,
                OptimizationExperimentRunner.DEFAULT_INITIAL_STEP
        );
        assertEquals(quickFirst.optimalPoint().n(), quickSecond.optimalPoint().n());
        assertEquals(quickFirst.uniqueEvaluatedN(), quickSecond.uniqueEvaluatedN());
        assertEquals(quickFirst.optimalPoint().meanT(), quickSecond.optimalPoint().meanT(), 1e-12);
    }
}
