package com.modsim.coursework;

import ua.stetsenkoinna.petriobj.PetriNet;

import java.util.function.Consumer;

public final class SimulationEngine {

    public static boolean isEqual(double a, double b) {
        return Math.abs(a - b) <= SimulationConfig.EPS;
    }

    public SimulationResult run(SimulationConfig config) {
        return run(config, null, null);
    }

    public SimulationResult run(SimulationConfig config, EventLogger logger) {
        return run(config, logger, null);
    }

    public SimulationResult run(
            SimulationConfig config,
            EventLogger logger,
            Consumer<BroadcastPetriSim> stepObserver
    ) {
        RandomGenerators rng = new RandomGenerators(config.seed());
        PetriNet net = PetriNetFactory.createNet(config, rng);
        BroadcastPetriSim sim = new BroadcastPetriSim(net, config);
        return sim.simulate(logger, stepObserver);
    }
}
