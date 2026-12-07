package com.modsim.coursework;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.IntStream;

public final class VerificationRunner {
    public static final double VERIFICATION_T_PER = 960.0;
    public static final double VERIFICATION_T_MOD = 28_800.0;
    public static final int DEFAULT_REPLICATIONS = 30;

    public record VerificationScenario(
            String name,
            String parameterSummary,
            SimulationConfig templateConfig,
            String expectedBehavior
    ) {
    }

    public record ScenarioSummary(
            VerificationScenario scenario,
            double meanProfitP,
            double paybackPeriodT,
            double meanRevenueR,
            double meanCostC,
            double meanArrivedP11,
            double meanExpiredP16,
            double meanP23,
            double meanP24,
            double meanP25,
            double meanP26,
            double meanQueueLength
    ) {
    }

    private final SimulationEngine engine;

    public VerificationRunner(SimulationEngine engine) {
        this.engine = engine;
    }

    public List<VerificationScenario> defaultScenarios() {
        SimulationConfig base = SimulationConfig.builder()
                .tPer(VERIFICATION_T_PER)
                .tMod(VERIFICATION_T_MOD)
                .build();

        return List.of(
                new VerificationScenario(
                        "Базовий режим",
                        "N=16, alpha=0.10, tau=20.0, d=3.0+-0.5",
                        base,
                        "Еталонна робота: ~48 заявок/добу, помірна черга, ~17 % застарілих"
                ),
                new VerificationScenario(
                        "Зменшення кількості пауз (N=12)",
                        "N=12 (T_п=8.0 хв)",
                        base.toBuilder().n(12).build(),
                        "Довші паузи, краще пакування 2 роликів, p зростає, T зменшується"
                ),
                new VerificationScenario(
                        "Збільшення кількості пауз (N=48)",
                        "N=48 (T_п=2.0 хв)",
                        base.toBuilder().n(48).build(),
                        "Кожне повідомлення (2.5..3.5 хв) обрізається до 2.0 хв (P26), p падає, T росте"
                ),
                new VerificationScenario(
                        "Зменшення частки реклами (alpha=0.05)",
                        "alpha=0.05 (T_п=3.0 хв)",
                        base.toBuilder().alpha(0.05).build(),
                        "Удвічі менше ефірного часу реклами: різко росте P16, p суттєво падає, T росте"
                ),
                new VerificationScenario(
                        "Рідкісний потік заявок (tau=40.0)",
                        "tau_надх=40.0 хв",
                        base.toBuilder().meanArrival(40.0).build(),
                        "Зникає черга і застарівання (P16=0), з'являються негайні виходи P23/P24 і простій пауз, p падає"
                ),
                new VerificationScenario(
                        "Інтенсивний потік заявок (tau=10.0)",
                        "tau_надх=10.0 хв",
                        base.toBuilder().meanArrival(10.0).build(),
                        "Надлишок заявок повністю заповнює паузи та збільшує кількість застарілих (P16)"
                ),
                new VerificationScenario(
                        "Коротші повідомлення (d=2.0+-0.5)",
                        "d_пов=2.0+-0.5 хв",
                        base.toBuilder().adDurationMean(2.0).adDurationHalfRange(0.5).build(),
                        "Більше повідомлень без обрізання (P16 -> 0), проте з'являється неоплачений час пауз, тож p знижується"
                ),
                new VerificationScenario(
                        "Скорочення добового мовлення (T_доб=480)",
                        "T_доб=480 хв/добу",
                        base.toBuilder().tDob(480.0).build(),
                        "Удвічі коротші й частіші паузи (T_п=3.0 хв) та річний масштаб: зростає P26, знижується P16, p падає більш ніж удвічі, T росте"
                ),
                new VerificationScenario(
                        "Збільшення граничної частки реклами (alpha_max=0.15)",
                        "alpha=alpha_max=0.15 (T_п=9.0 хв)",
                        base.toBuilder().alpha(0.15).build(),
                        "У 1.5 раза більше ефірного часу реклами: різко зменшуються P16 і черга, p зростає, T падає"
                ),
                new VerificationScenario(
                        "Скорочення часу застарівання (T_заст=60)",
                        "T_заст=60 хв",
                        base.toBuilder().tZast(60.0).build(),
                        "Заявки швидше видаляються з черги: різко росте P16, середня черга P12 падає, p зменшується"
                ),
                new VerificationScenario(
                        "Збільшення вартості мовлення (c_мов=150)",
                        "c_мов=150 грн/хв",
                        base.toBuilder().cMov(150.0).build(),
                        "Потоки і дохід R незмінні, витрати C зростають у 1.5 раза, p падає, T росте"
                ),
                new VerificationScenario(
                        "Підвищення тарифу реклами (c_рекл=400)",
                        "c_рекл=400 грн/хв",
                        base.toBuilder().cRekl(400.0).build(),
                        "Потоки і витрати C незмінні, дохід R зростає в 4/3 раза, p суттєво зростає, T падає"
                ),
                new VerificationScenario(
                        "Збільшення знижки за часткове розміщення (delta_част=0.30)",
                        "delta_част=0.30",
                        base.toBuilder().deltaChast(0.30).build(),
                        "Потоки незмінні, зменшується дохід від обрізаних роликів (P26), p падає, T росте"
                ),
                new VerificationScenario(
                        "Збільшення знижки за очікування в черзі (delta_черг=0.50)",
                        "delta_черг=0.50",
                        base.toBuilder().deltaCherg(0.50).build(),
                        "Потоки незмінні, суттєво знижується дохід від чергових роликів (P25, P26), p падає, T росте"
                ),
                new VerificationScenario(
                        "Подвоєння одноразових витрат (s=2000000)",
                        "s=2 000 000 грн",
                        base.toBuilder().capexS(2_000_000.0).build(),
                        "Потоки, R, C і річний прибуток p незмінні, період окупності T = s/p зростає вдвічі"
                ),
                new VerificationScenario(
                        "Зменшення ефірних діб у році (D_рік=250)",
                        "D_рік=250 діб/рік",
                        base.toBuilder().dRik(250).build(),
                        "Потоки, R і C за T_мод незмінні, річний прибуток p зменшується у 250/365 раза, T росте у 365/250 раза"
                )
        );
    }

    public List<ScenarioSummary> runVerification(int replications, long baseSeed) {
        List<VerificationScenario> scenarios = defaultScenarios();
        List<ScenarioSummary> summaries = new ArrayList<>(scenarios.size());
        for (int sIdx = 0; sIdx < scenarios.size(); sIdx++) {
            VerificationScenario scenario = scenarios.get(sIdx);
            final long scenarioSeedOffset = baseSeed + (sIdx + 1L) * 10_000L;

            List<SimulationResult> runs = IntStream.range(0, replications)
                    .parallel()
                    .mapToObj(rep -> engine.run(
                            scenario.templateConfig().toBuilder()
                                    .seed(scenarioSeedOffset + rep)
                                    .build()
                    ))
                    .toList();

            double meanP = runs.stream().mapToDouble(SimulationResult::annualProfitP).average().orElse(0.0);
            double paybackT = meanP > 0.0
                    ? scenario.templateConfig().capexS() / meanP
                    : Double.POSITIVE_INFINITY;
            double meanR = runs.stream().mapToDouble(SimulationResult::totalRevenueR).average().orElse(0.0);
            double meanC = runs.stream().mapToDouble(SimulationResult::totalCostC).average().orElse(0.0);
            double meanP11 = runs.stream().mapToDouble(SimulationResult::p11Arrived).average().orElse(0.0);
            double meanP16 = runs.stream().mapToDouble(SimulationResult::p16Expired).average().orElse(0.0);
            double meanP23 = runs.stream().mapToDouble(SimulationResult::p23ImmediateFull).average().orElse(0.0);
            double meanP24 = runs.stream().mapToDouble(SimulationResult::p24ImmediatePartial).average().orElse(0.0);
            double meanP25 = runs.stream().mapToDouble(SimulationResult::p25QueuedFull).average().orElse(0.0);
            double meanP26 = runs.stream().mapToDouble(SimulationResult::p26QueuedPartial).average().orElse(0.0);
            double meanQ = runs.stream().mapToDouble(SimulationResult::avgQueueLength).average().orElse(0.0);

            summaries.add(new ScenarioSummary(
                    scenario, meanP, paybackT, meanR, meanC,
                    meanP11, meanP16, meanP23, meanP24, meanP25, meanP26, meanQ
            ));
        }
        return summaries;
    }

    public void writeCsv(List<ScenarioSummary> summaries, Path path) throws IOException {
        Path parent = path.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        StringBuilder sb = new StringBuilder();
        sb.append("Сценарій;Варійовані параметри;Середній річний прибуток p, грн/рік;Період окупності T, роки;")
                .append("Дохід R, грн;Витрати C, грн;Надійшло P11, од.;Застаріло P16, од.;")
                .append("P23, од.;P24, од.;P25, од.;P26, од.;Середня черга P12, од.;Очікувана поведінка")
                .append(System.lineSeparator());

        for (ScenarioSummary s : summaries) {
            sb.append(String.format(
                    Locale.US,
                    "%s;%s;%.2f;%.4f;%.2f;%.2f;%.1f;%.1f;%.1f;%.1f;%.1f;%.1f;%.2f;%s%n",
                    s.scenario().name(),
                    s.scenario().parameterSummary(),
                    s.meanProfitP(),
                    s.paybackPeriodT(),
                    s.meanRevenueR(),
                    s.meanCostC(),
                    s.meanArrivedP11(),
                    s.meanExpiredP16(),
                    s.meanP23(),
                    s.meanP24(),
                    s.meanP25(),
                    s.meanP26(),
                    s.meanQueueLength(),
                    s.scenario().expectedBehavior()
            ));
        }
        Files.writeString(path, sb.toString(), StandardCharsets.UTF_8);
    }

    public void writeMarkdownTable(List<ScenarioSummary> summaries, int replications, Path path) throws IOException {
        Path parent = path.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        StringBuilder sb = new StringBuilder();
        sb.append("# Верифікація імітаційної моделі ")
                .append(SimulationConfig.NET_NAME)
                .append(System.lineSeparator())
                .append(System.lineSeparator());
        sb.append(String.format(
                Locale.US,
                "Умови верифікації: $T_{\\text{пер}} = %.0f$ хв (1 доба), $T_{\\text{мод}} = %.0f$ хв (30 діб), усереднення за %d прогонами.%n%n",
                VERIFICATION_T_PER, VERIFICATION_T_MOD, replications
        ));
        sb.append("| № | Сценарій | Параметри | $p$, грн/рік | $T$, роки | P11, од. | P16, од. | P23, од. | P24, од. | P25, од. | P26, од. | Середня черга, од. | Пояснення результату |")
                .append(System.lineSeparator());
        sb.append("|---:|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---|")
                .append(System.lineSeparator());

        for (int i = 0; i < summaries.size(); i++) {
            ScenarioSummary s = summaries.get(i);
            sb.append(String.format(
                    Locale.US,
                    "| %d | %s | %s | %.0f | %.4f | %.1f | %.1f | %.1f | %.1f | %.1f | %.1f | %.2f | %s |%n",
                    i + 1,
                    s.scenario().name(),
                    s.scenario().parameterSummary(),
                    s.meanProfitP(),
                    s.paybackPeriodT(),
                    s.meanArrivedP11(),
                    s.meanExpiredP16(),
                    s.meanP23(),
                    s.meanP24(),
                    s.meanP25(),
                    s.meanP26(),
                    s.meanQueueLength(),
                    s.scenario().expectedBehavior()
            ));
        }
        Files.writeString(path, sb.toString(), StandardCharsets.UTF_8);
    }
}
