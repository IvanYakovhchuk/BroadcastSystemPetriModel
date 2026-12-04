package com.modsim.coursework;

import ua.stetsenkoinna.petriobj.PetriP;
import ua.stetsenkoinna.petriobj.PetriT;

public class BroadcastPetriT extends PetriT {

    public enum TransitionKind {
        SINGLE_TIMED,
        MULTI_TIMED,
        IMMEDIATE
    }

    private final TransitionKind kind;
    private final RandomGenerators rng;
    private double lastGeneratedDelay;

    public BroadcastPetriT(
            String name,
            double delay,
            int priority,
            TransitionKind kind,
            RandomGenerators rng
    ) {
        super(name, delay);
        setPriority(priority);
        setProbability(1.0);
        this.kind = kind;
        this.rng = rng;
        this.lastGeneratedDelay = delay;
    }

    public TransitionKind getKind() {
        return kind;
    }

    public double getLastGeneratedDelay() {
        return lastGeneratedDelay;
    }

    @Override
    public double generateTimeServ() {
        String dist = getDistribution();
        double generated;
        if ("exp".equalsIgnoreCase(dist)) {
            generated = rng.nextErlang2Phase(getParameter());
        } else if ("unif".equalsIgnoreCase(dist)) {
            generated = rng.nextUniform(getParameter(), getParamDeviation());
        } else {
            generated = getParameter();
        }
        this.lastGeneratedDelay = generated;
        return generated;
    }

    public void fireImmediate(PetriP[] listP) {
        if (!condition(listP)) {
            throw new IllegalStateException("Immediate transition " + getName() + " is not enabled");
        }
        for (int inIdx : getInP()) {
            listP[inIdx].decreaseMark(1);
        }
        for (int outIdx : getOutP()) {
            listP[outIdx].increaseMark(1);
        }
    }

    public int actOutAt(PetriP[] listP, double t, double eps) {
        int count = 0;
        while (getBuffer() > 0 && Math.abs(getMinTime() - t) <= eps) {
            actOut(listP, t);
            count++;
        }
        minEvent();
        return count;
    }
}
