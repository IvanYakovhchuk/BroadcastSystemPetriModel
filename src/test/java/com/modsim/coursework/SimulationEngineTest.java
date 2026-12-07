package com.modsim.coursework;

import org.junit.jupiter.api.Test;
import ua.stetsenkoinna.petriobj.ArcIn;
import ua.stetsenkoinna.petriobj.ArcOut;
import ua.stetsenkoinna.petriobj.ExceptionInvalidTimeDelay;
import ua.stetsenkoinna.petriobj.PetriNet;
import ua.stetsenkoinna.petriobj.PetriObjModel;
import ua.stetsenkoinna.petriobj.PetriP;
import ua.stetsenkoinna.petriobj.PetriSim;
import ua.stetsenkoinna.petriobj.PetriT;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SimulationEngineTest {
    private final SimulationEngine engine = new SimulationEngine();

    @Test
    void invariantsHoldAtEveryStep() {
        SimulationConfig config = SimulationConfig.builder()
                .n(16)
                .tPer(0.0)
                .tMod(9600.0)
                .seed(123L)
                .build();

        engine.run(config, null, sim -> {
            assertEquals(
                    1,
                    sim.getMark(PetriNetFactory.P1) + sim.getMark(PetriNetFactory.P2),
                    "Інваріант P1 + P2 = 1 порушено"
            );
            assertEquals(
                    1,
                    sim.getMark(PetriNetFactory.P17) + sim.getMark(PetriNetFactory.P18),
                    "Інваріант P17 + P18 = 1 порушено"
            );
            for (int i = 0; i < sim.getPlaceCount(); i++) {
                assertTrue(
                        sim.getMark(i) >= 0,
                        "Негативне маркірування в позиції P" + (i + 1)
                );
            }
        });
    }

    @Test
    void requestConservationLawHoldsWithoutWarmup() {
        for (int n : List.of(12, 16, 48)) {
            SimulationConfig config = SimulationConfig.builder()
                    .n(n)
                    .tPer(0.0)
                    .tMod(9600.0)
                    .seed(100L + n)
                    .build();

            SimulationResult res = engine.run(config);
            int accounted = res.p12QueueRemaining()
                    + res.p16Expired()
                    + res.p23ImmediateFull()
                    + res.p24ImmediatePartial()
                    + res.p25QueuedFull()
                    + res.p26QueuedPartial()
                    + res.inFlightRequests();

            assertEquals(
                    res.p11Arrived(),
                    accounted,
                    "Порушено баланс заявок при N=" + n
            );
        }
    }

    @Test
    void randomGeneratorsMatchTheoreticalDistributions() {
        int samples = 50_000;
        RandomGenerators rng = new RandomGenerators(2026L);

        double sumErlang = 0.0;
        double sumSqErlang = 0.0;
        double sumUnif = 0.0;

        for (int i = 0; i < samples; i++) {
            double erlang = rng.nextErlang2Phase(10.0) + rng.nextErlang2Phase(10.0);
            sumErlang += erlang;
            sumSqErlang += erlang * erlang;

            double unif = rng.nextUniform(3.0, 0.5);
            assertTrue(unif >= 2.5 && unif < 3.5, "Рівномірне значення вийшло за [2.5, 3.5): " + unif);
            sumUnif += unif;
        }

        double meanErlang = sumErlang / samples;
        double varErlang = (sumSqErlang / samples) - meanErlang * meanErlang;
        double stdErlang = Math.sqrt(varErlang);
        double meanUnif = sumUnif / samples;

        assertEquals(20.0, meanErlang, 0.3, "Середнє Ерланга-2 має бути близьким до 20.0");
        assertEquals(Math.sqrt(200.0), stdErlang, 0.35, "СКВ Ерланга-2 має бути близьким до 14.142");
        assertEquals(3.0, meanUnif, 0.02, "Середнє рівномірного розподілу має бути 3.0");
    }

    @Test
    void baselineBenchmarkMatchesReference() {
        int runs = 50;
        double sumP11 = 0.0;
        double sumP16 = 0.0;
        double sumP25 = 0.0;
        double sumP26 = 0.0;
        double sumProfit = 0.0;

        for (int seed = 1; seed <= runs; seed++) {
            SimulationConfig config = SimulationConfig.builder()
                    .n(16)
                    .tPer(0.0)
                    .tMod(9600.0)
                    .seed(seed)
                    .build();
            SimulationResult res = engine.run(config);

            assertEquals(960.0, res.accumulatedPauseTime(), 1e-6);
            assertEquals(96_000.0, res.totalCostC(), 1e-4);

            sumP11 += res.p11Arrived();
            sumP16 += res.p16Expired();
            sumP25 += res.p25QueuedFull();
            sumP26 += res.p26QueuedPartial();
            sumProfit += res.annualProfitP();
        }

        double avgP11 = sumP11 / runs;
        double avgP16 = sumP16 / runs;
        double avgP25 = sumP25 / runs;
        double avgP26 = sumP26 / runs;
        double avgProfit = sumProfit / runs;
        double paybackT = 1_000_000.0 / avgProfit;

        assertTrue(avgP11 >= 465.0 && avgP11 <= 495.0, "avgP11=" + avgP11);
        assertTrue(avgP16 >= 65.0 && avgP16 <= 80.0, "avgP16=" + avgP16);
        assertTrue(avgP25 >= 230.0 && avgP25 <= 248.0, "avgP25=" + avgP25);
        assertTrue(avgP26 >= 150.0 && avgP26 <= 165.0, "avgP26=" + avgP26);
        assertTrue(avgProfit >= 3_550_000.0 && avgProfit <= 3_750_000.0, "avgProfit=" + avgProfit);
        assertTrue(paybackT >= 0.265 && paybackT <= 0.285, "paybackT=" + paybackT);
    }

    @Test
    void transientBoundaryAt960ResetsCleanly() {
        SimulationConfig config = SimulationConfig.builder()
                .n(16)
                .tPer(960.0)
                .tMod(9600.0)
                .seed(42L)
                .build();

        SimulationResult res = engine.run(config);

        assertEquals(960.0, res.accumulatedPauseTime(), 1e-6);
        assertEquals(96_000.0, res.totalCostC(), 1e-4);
        assertEquals(159, res.p7CompletedPauses());
        assertTrue(res.annualProfitP() > 0.0);
        assertTrue(Double.isFinite(res.paybackPeriodT()));
    }

    @Test
    void priorityOrderAvoidsRaceBetweenT3AndT16() {
        SimulationConfig config = SimulationConfig.builder()
                .n(16)
                .meanArrival(5.0)
                .tPer(0.0)
                .tMod(120.0)
                .seed(7L)
                .build();

        AtomicBoolean sawFirstPauseAdWithPositiveDFakt = new AtomicBoolean(false);
        engine.run(config, null, sim -> {
            if (sim.getMark(PetriNetFactory.P25) + sim.getMark(PetriNetFactory.P26) >= 1
                    && sim.getDFakt() > 0.0
                    && sim.getRevenueR() > 0.0) {
                sawFirstPauseAdWithPositiveDFakt.set(true);
            }
        });

        assertTrue(
                sawFirstPauseAdWithPositiveDFakt.get(),
                "Перша реклама у паузі має отримати d_факт > 0 та додатній дохід"
        );
    }

    @Test
    void petriNetStructureIsValidAndCompatibleWithPetriObjModel() throws ExceptionInvalidTimeDelay {
        SimulationConfig config = SimulationConfig.baseline(42L);
        RandomGenerators rng = new RandomGenerators(config.seed());
        PetriNet net = PetriNetFactory.createNet(config, rng);

        assertEquals(SimulationConfig.NET_NAME, net.getName());
        assertEquals(26, net.getListP().length);
        assertEquals(18, net.getListT().length);
        assertEquals(34, net.getArcIn().length);
        assertEquals(30, net.getArcOut().length);
        assertDoesNotThrow(net::validateStructure);

        ArrayList<PetriSim> objects = new ArrayList<>();
        objects.add(new BroadcastPetriSim(net, config));
        PetriObjModel model = new PetriObjModel(objects);
        assertDoesNotThrow(model::validateStructure);
    }

    @Test
    void markerExitOccursOnlyAtExactScheduledTime() throws ExceptionInvalidTimeDelay {
        PetriP.initNext();
        PetriT.initNext();
        ArcIn.initNext();
        ArcOut.initNext();

        PetriP pIn = new PetriP("In", 1);
        PetriP pOut = new PetriP("Out", 0);
        BroadcastPetriT transition = new BroadcastPetriT(
                "T_exact", 10.0, 0,
                BroadcastPetriT.TransitionKind.SINGLE_TIMED,
                new RandomGenerators(1L)
        );
        ArrayList<PetriP> dP = new ArrayList<>(List.of(pIn, pOut));
        ArrayList<PetriT> dT = new ArrayList<>(List.of(transition));
        ArrayList<ArcIn> dIn = new ArrayList<>(List.of(new ArcIn(pIn, transition, 1)));
        ArrayList<ArcOut> dOut = new ArrayList<>(List.of(new ArcOut(transition, pOut, 1)));
        PetriNet net = new PetriNet("ExactExitTest", dP, dT, dIn, dOut);
        PetriP[] places = net.getListP();

        transition.actIn(places, 0.0);

        assertEquals(10.0, transition.getMinTime());
        assertEquals(0, transition.actOutAt(places, 10.0 - 1e-10));
        assertEquals(1, transition.getBuffer());
        assertEquals(0, pOut.getMark());

        assertEquals(0, transition.actOutAt(places, 10.0 + 1e-10));
        assertEquals(1, transition.getBuffer());
        assertEquals(0, pOut.getMark());

        assertEquals(1, transition.actOutAt(places, 10.0));
        assertEquals(0, transition.getBuffer());
        assertEquals(1, pOut.getMark());
    }

    @Test
    void modelParametersSensitivityMatchesAnalyticalExpectations() {
        assertEquals(16, new VerificationRunner(engine).defaultScenarios().size());

        SimulationConfig baseCfg = SimulationConfig.builder()
                .tPer(VerificationRunner.VERIFICATION_T_PER)
                .tMod(VerificationRunner.VERIFICATION_T_MOD)
                .seed(42L)
                .build();
        SimulationResult base = engine.run(baseCfg);

        SimulationResult doubledCapex = engine.run(baseCfg.toBuilder().capexS(2_000_000.0).build());
        assertEquals(base.annualProfitP(), doubledCapex.annualProfitP(), 1e-9);
        assertEquals(2.0 * base.paybackPeriodT(), doubledCapex.paybackPeriodT(), 1e-9);

        SimulationResult reducedDays = engine.run(baseCfg.toBuilder().dRik(250).build());
        assertEquals(base.annualProfitP() * 250.0 / 365.0, reducedDays.annualProfitP(), 1e-6);
        assertEquals(base.paybackPeriodT() * 365.0 / 250.0, reducedDays.paybackPeriodT(), 1e-6);

        SimulationResult higherBroadcastCost = engine.run(baseCfg.toBuilder().cMov(150.0).build());
        assertEquals(base.totalRevenueR(), higherBroadcastCost.totalRevenueR(), 1e-9);
        assertEquals(1.5 * base.totalCostC(), higherBroadcastCost.totalCostC(), 1e-9);
        assertTrue(higherBroadcastCost.annualProfitP() < base.annualProfitP());

        SimulationResult higherAdTariff = engine.run(baseCfg.toBuilder().cRekl(400.0).build());
        assertEquals(base.totalCostC(), higherAdTariff.totalCostC(), 1e-9);
        assertEquals(base.totalRevenueR() * (400.0 / 300.0), higherAdTariff.totalRevenueR(), 1e-6);
        assertTrue(higherAdTariff.annualProfitP() > base.annualProfitP());

        SimulationResult higherPartialDiscount = engine.run(baseCfg.toBuilder().deltaChast(0.30).build());
        assertEquals(base.p11Arrived(), higherPartialDiscount.p11Arrived());
        assertEquals(base.p16Expired(), higherPartialDiscount.p16Expired());
        assertEquals(base.p25QueuedFull(), higherPartialDiscount.p25QueuedFull());
        assertEquals(base.p26QueuedPartial(), higherPartialDiscount.p26QueuedPartial());
        assertTrue(higherPartialDiscount.totalRevenueR() < base.totalRevenueR());
        assertTrue(higherPartialDiscount.annualProfitP() < base.annualProfitP());

        SimulationResult higherQueueDiscount = engine.run(baseCfg.toBuilder().deltaCherg(0.50).build());
        assertEquals(base.p11Arrived(), higherQueueDiscount.p11Arrived());
        assertEquals(base.p16Expired(), higherQueueDiscount.p16Expired());
        assertEquals(base.p25QueuedFull(), higherQueueDiscount.p25QueuedFull());
        assertEquals(base.p26QueuedPartial(), higherQueueDiscount.p26QueuedPartial());
        assertTrue(higherQueueDiscount.totalRevenueR() < base.totalRevenueR());
        assertTrue(higherQueueDiscount.annualProfitP() < base.annualProfitP());

        SimulationResult shorterExpiry = engine.run(baseCfg.toBuilder().tZast(60.0).build());
        assertTrue(shorterExpiry.p16Expired() > base.p16Expired());
        assertTrue(shorterExpiry.avgQueueLength() < base.avgQueueLength());

        SimulationResult shorterDay = engine.run(baseCfg.toBuilder().tDob(480.0).build());
        assertTrue(shorterDay.annualProfitP() < base.annualProfitP());

        SimulationResult higherQuota = engine.run(baseCfg.toBuilder().alpha(0.15).build());
        assertTrue(higherQuota.p16Expired() < base.p16Expired());
        assertTrue(higherQuota.annualProfitP() > base.annualProfitP());
    }
}
