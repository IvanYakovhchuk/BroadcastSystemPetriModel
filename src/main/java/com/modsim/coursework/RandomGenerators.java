package com.modsim.coursework;

import java.util.SplittableRandom;

public final class RandomGenerators {
    private final SplittableRandom rng;

    public RandomGenerators(long seed) {
        this.rng = new SplittableRandom(seed);
    }

    public double nextErlang2Phase(double phaseMean) {
        return -phaseMean * Math.log(1.0 - rng.nextDouble());
    }

    public double nextUniform(double mean, double halfRange) {
        return (mean - halfRange) + 2.0 * halfRange * rng.nextDouble();
    }
}
