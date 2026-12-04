package com.modsim.coursework;

public record SimulationConfig(
        int n,
        double alpha,
        double meanArrival,
        double adDurationMean,
        double adDurationHalfRange,
        double tDob,
        double tZast,
        double cMov,
        double cRekl,
        double deltaChast,
        double deltaCherg,
        double capexS,
        int dRik,
        double tPer,
        double tMod,
        long seed
) {
    public static final String NET_NAME = "BroadcastSystem";
    public static final double EPS = 1e-9;

    public SimulationConfig {
        if (n <= 0) {
            throw new IllegalArgumentException("n must be > 0");
        }
        if (alpha <= 0.0 || alpha >= 1.0) {
            throw new IllegalArgumentException("alpha must be in (0, 1)");
        }
        if (meanArrival <= 0.0) {
            throw new IllegalArgumentException("meanArrival must be > 0");
        }
        if (adDurationHalfRange < 0.0 || adDurationMean <= adDurationHalfRange) {
            throw new IllegalArgumentException("adDurationMean must exceed adDurationHalfRange >= 0");
        }
        if (tDob <= 0.0 || tZast <= 0.0) {
            throw new IllegalArgumentException("tDob and tZast must be > 0");
        }
        if (cMov < 0.0 || cRekl < 0.0 || capexS < 0.0) {
            throw new IllegalArgumentException("Monetary parameters must be >= 0");
        }
        if (deltaChast < 0.0 || deltaChast > 1.0 || deltaCherg < 0.0 || deltaCherg > 1.0) {
            throw new IllegalArgumentException("Discounts must be in [0, 1]");
        }
        if (dRik <= 0 || tPer < 0.0 || tMod <= 0.0) {
            throw new IllegalArgumentException("dRik > 0, tPer >= 0, tMod > 0 required");
        }
    }

    public double tP() {
        return alpha * tDob / n;
    }

    public double tZm() {
        return (1.0 - alpha) * tDob / n;
    }

    public double tKin() {
        return tPer + tMod;
    }

    public double erlangPhaseMean() {
        return meanArrival / 2.0;
    }

    public static Builder builder() {
        return new Builder();
    }

    public Builder toBuilder() {
        return new Builder()
                .n(n)
                .alpha(alpha)
                .meanArrival(meanArrival)
                .adDurationMean(adDurationMean)
                .adDurationHalfRange(adDurationHalfRange)
                .tDob(tDob)
                .tZast(tZast)
                .cMov(cMov)
                .cRekl(cRekl)
                .deltaChast(deltaChast)
                .deltaCherg(deltaCherg)
                .capexS(capexS)
                .dRik(dRik)
                .tPer(tPer)
                .tMod(tMod)
                .seed(seed);
    }

    public static SimulationConfig baseline(long seed) {
        return builder().seed(seed).build();
    }

    public static final class Builder {
        private int n = 16;
        private double alpha = 0.10;
        private double meanArrival = 20.0;
        private double adDurationMean = 3.0;
        private double adDurationHalfRange = 0.5;
        private double tDob = 960.0;
        private double tZast = 240.0;
        private double cMov = 100.0;
        private double cRekl = 300.0;
        private double deltaChast = 0.10;
        private double deltaCherg = 0.30;
        private double capexS = 1_000_000.0;
        private int dRik = 365;
        private double tPer = 0.0;
        private double tMod = 9600.0;
        private long seed = 42L;

        public Builder n(int n) {
            this.n = n;
            return this;
        }

        public Builder alpha(double alpha) {
            this.alpha = alpha;
            return this;
        }

        public Builder meanArrival(double meanArrival) {
            this.meanArrival = meanArrival;
            return this;
        }

        public Builder adDurationMean(double adDurationMean) {
            this.adDurationMean = adDurationMean;
            return this;
        }

        public Builder adDurationHalfRange(double adDurationHalfRange) {
            this.adDurationHalfRange = adDurationHalfRange;
            return this;
        }

        public Builder tDob(double tDob) {
            this.tDob = tDob;
            return this;
        }

        public Builder tZast(double tZast) {
            this.tZast = tZast;
            return this;
        }

        public Builder cMov(double cMov) {
            this.cMov = cMov;
            return this;
        }

        public Builder cRekl(double cRekl) {
            this.cRekl = cRekl;
            return this;
        }

        public Builder deltaChast(double deltaChast) {
            this.deltaChast = deltaChast;
            return this;
        }

        public Builder deltaCherg(double deltaCherg) {
            this.deltaCherg = deltaCherg;
            return this;
        }

        public Builder capexS(double capexS) {
            this.capexS = capexS;
            return this;
        }

        public Builder dRik(int dRik) {
            this.dRik = dRik;
            return this;
        }

        public Builder tPer(double tPer) {
            this.tPer = tPer;
            return this;
        }

        public Builder tMod(double tMod) {
            this.tMod = tMod;
            return this;
        }

        public Builder seed(long seed) {
            this.seed = seed;
            return this;
        }

        public SimulationConfig build() {
            return new SimulationConfig(
                    n, alpha, meanArrival, adDurationMean, adDurationHalfRange,
                    tDob, tZast, cMov, cRekl, deltaChast, deltaCherg,
                    capexS, dRik, tPer, tMod, seed
            );
        }
    }
}
