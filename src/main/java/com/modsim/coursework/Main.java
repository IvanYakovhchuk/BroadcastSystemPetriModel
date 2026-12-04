package com.modsim.coursework;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

public final class Main {
    private static final int PROTOCOL_MAX_EVENTS = 35;

    private Main() {
    }

    public static void main(String[] args) throws IOException {
        SimulationEngine engine = new SimulationEngine();

        SimulationConfig baselineConfig = SimulationConfig.baseline(42L);
        EventLogger logger = new EventLogger(PROTOCOL_MAX_EVENTS);
        SimulationResult baselineResult = engine.run(baselineConfig, logger);

        Path protocolPath = Path.of("output", "event_protocol.txt");
        logger.writeToFile(protocolPath);

        System.out.printf(
                Locale.US,
                "Модель %s: R=%.2f грн, C=%.2f грн, p=%.2f грн/рік, T=%.4f року, P11=%d, P16=%d, P25=%d, P26=%d%n",
                baselineResult.netName(),
                baselineResult.totalRevenueR(),
                baselineResult.totalCostC(),
                baselineResult.annualProfitP(),
                baselineResult.paybackPeriodT(),
                baselineResult.p11Arrived(),
                baselineResult.p16Expired(),
                baselineResult.p25QueuedFull(),
                baselineResult.p26QueuedPartial()
        );
        System.out.println("Протокол подій збережено у: " + protocolPath.toAbsolutePath());

        VerificationRunner runner = new VerificationRunner(engine);
        List<VerificationRunner.ScenarioSummary> summaries =
                runner.runVerification(VerificationRunner.DEFAULT_REPLICATIONS, 1000L);

        Path csvPath = Path.of("output", "verification_results.csv");
        Path mdPath = Path.of("output", "verification_table.md");
        runner.writeCsv(summaries, csvPath);
        runner.writeMarkdownTable(summaries, VerificationRunner.DEFAULT_REPLICATIONS, mdPath);

        System.out.println("Результати верифікації збережено у: " + csvPath.toAbsolutePath() + " та " + mdPath.toAbsolutePath());
    }
}
