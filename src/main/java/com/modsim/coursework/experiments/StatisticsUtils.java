package com.modsim.coursework.experiments;

import java.util.Arrays;

public final class StatisticsUtils {
    private static final double[] T_975_TABLE = {
            Double.NaN, // 0 unused
            12.706205, 4.302653, 3.182446, 2.776445, 2.570582, // 1..5
            2.446912, 2.364624, 2.306004, 2.262157, 2.228139,  // 6..10
            2.200985, 2.178813, 2.160369, 2.144787, 2.131450,  // 11..15
            2.119905, 2.109816, 2.100922, 2.093024, 2.085963,  // 16..20
            2.079614, 2.073873, 2.068658, 2.063899, 2.059539,  // 21..25
            2.055529, 2.051831, 2.048407, 2.045230, 2.042272,  // 26..30
            2.039513, 2.036933, 2.034515, 2.032245, 2.030108,  // 31..35
            2.028094, 2.026192, 2.024394, 2.022691, 2.021075,  // 36..40
            2.019541, 2.018082, 2.016692, 2.015368, 2.014103,  // 41..45
            2.012896, 2.011741, 2.010635, 2.009575, 2.008559,  // 46..50
            2.007584, 2.006647, 2.005746, 2.004879, 2.004045,  // 51..55
            2.003241, 2.002465, 2.001717, 2.000995, 2.000298,  // 56..60
            1.999624, 1.998972, 1.998341, 1.997730, 1.997138,  // 61..65
            1.996564, 1.996008, 1.995469, 1.994945, 1.994437,  // 66..70
            1.993943, 1.993464, 1.992997, 1.992543, 1.992102,  // 71..75
            1.991673, 1.991254, 1.990847, 1.990450, 1.990063,  // 76..80
            1.989686, 1.989319, 1.988960, 1.988610, 1.988268,  // 81..85
            1.987934, 1.987608, 1.987290, 1.986979, 1.986674,  // 86..90
            1.986377, 1.986086, 1.985802, 1.985523, 1.985251,  // 91..95
            1.984984, 1.984723, 1.984467, 1.984217, 1.983972,  // 96..100
            1.983731, 1.983495, 1.983264, 1.983038, 1.982815,  // 101..105
            1.982597, 1.982383, 1.982173, 1.981967, 1.981765,  // 106..110
            1.981567, 1.981372, 1.981180, 1.980992, 1.980808,  // 111..115
            1.980626, 1.980448, 1.980272, 1.980100, 1.979930   // 116..120
    };

    private static final double Z_975 = 1.959964;

    private StatisticsUtils() {
    }

    public record AnovaResult(
            int levels,
            int totalSamples,
            int dfBetween,
            int dfWithin,
            double ssBetween,
            double ssWithin,
            double msBetween,
            double msWithin,
            double fStatistic,
            double fCritical005,
            double pValue,
            boolean significant,
            double textbookDf,
            double textbookDr,
            double textbookRatio
    ) {
    }

    public static double mean(double[] values) {
        if (values == null || values.length == 0) {
            throw new IllegalArgumentException("Values array must not be empty");
        }
        double sum = 0.0;
        for (double v : values) {
            sum += v;
        }
        return sum / values.length;
    }

    public static double sampleStdDev(double[] values) {
        if (values == null || values.length < 2) {
            throw new IllegalArgumentException("At least 2 samples are required for sampleStdDev");
        }
        double m = mean(values);
        double sumSq = 0.0;
        for (double v : values) {
            double diff = v - m;
            sumSq += diff * diff;
        }
        return Math.sqrt(sumSq / (values.length - 1));
    }

    public static int chebyshevReplications(double stdDev, double epsilon, double beta) {
        if (stdDev < 0.0 || epsilon <= 0.0 || beta <= 0.0 || beta >= 1.0) {
            throw new IllegalArgumentException("Invalid arguments for Chebyshev formula");
        }
        if (stdDev == 0.0) {
            return 1;
        }
        double raw = (stdDev * stdDev) / (epsilon * epsilon * (1.0 - beta));
        return Math.max(1, (int) Math.ceil(raw));
    }

    public static double studentTQuantile(int df, double alpha) {
        if (df < 1) {
            throw new IllegalArgumentException("Degrees of freedom must be >= 1");
        }
        if (alpha <= 0.0 || alpha >= 1.0) {
            throw new IllegalArgumentException("alpha must be in (0, 1)");
        }
        if (Math.abs(alpha - 0.05) <= 1e-9) {
            return df <= 120 ? T_975_TABLE[df] : Z_975;
        }
        double targetTwoSidedP = alpha;
        double lo = 0.0;
        double hi = 1.0;
        while (studentTTwoSidedPValue(hi, df) > targetTwoSidedP) {
            hi *= 2.0;
        }
        for (int i = 0; i < 80; i++) {
            double mid = 0.5 * (lo + hi);
            if (studentTTwoSidedPValue(mid, df) > targetTwoSidedP) {
                lo = mid;
            } else {
                hi = mid;
            }
        }
        return 0.5 * (lo + hi);
    }

    public static double confidenceIntervalHalfWidth(double stdDev, int n, double alpha) {
        if (n < 2) {
            throw new IllegalArgumentException("Sample size n must be >= 2");
        }
        double tCrit = studentTQuantile(n - 1, alpha);
        return tCrit * stdDev / Math.sqrt(n);
    }

    public static double relativeErrorPercent(double mean, double halfWidth) {
        if (mean == 0.0) {
            return halfWidth == 0.0 ? 0.0 : Double.POSITIVE_INFINITY;
        }
        return (halfWidth / Math.abs(mean)) * 100.0;
    }

    public static AnovaResult oneWayAnova(double[][] groups) {
        if (groups == null || groups.length < 2) {
            throw new IllegalArgumentException("At least 2 groups are required for ANOVA");
        }
        int q = groups.length;
        int totalSamples = 0;
        double grandSum = 0.0;
        double[] groupMeans = new double[q];
        for (int j = 0; j < q; j++) {
            if (groups[j] == null || groups[j].length < 2) {
                throw new IllegalArgumentException("Each ANOVA group must contain at least 2 observations");
            }
            groupMeans[j] = mean(groups[j]);
            totalSamples += groups[j].length;
            grandSum += Arrays.stream(groups[j]).sum();
        }
        double grandMean = grandSum / totalSamples;

        double ssBetween = 0.0;
        double ssWithin = 0.0;
        for (int j = 0; j < q; j++) {
            double diffB = groupMeans[j] - grandMean;
            ssBetween += groups[j].length * diffB * diffB;
            for (double y : groups[j]) {
                double diffW = y - groupMeans[j];
                ssWithin += diffW * diffW;
            }
        }

        int dfBetween = q - 1;
        int dfWithin = totalSamples - q;
        double msBetween = ssBetween / dfBetween;
        double msWithin = ssWithin / dfWithin;

        double fStatistic;
        if (msWithin == 0.0) {
            fStatistic = msBetween == 0.0 ? 0.0 : Double.POSITIVE_INFINITY;
        } else {
            fStatistic = msBetween / msWithin;
        }

        double fCrit = fCritical005(dfBetween, dfWithin);
        double pVal = fTestPValue(fStatistic, dfBetween, dfWithin);
        boolean significant = fStatistic > fCrit;

        double textbookDf = ssBetween / (totalSamples - 1.0);
        double textbookDr = msWithin;
        double textbookRatio = textbookDr == 0.0
                ? (textbookDf == 0.0 ? 0.0 : Double.POSITIVE_INFINITY)
                : textbookDf / textbookDr;

        return new AnovaResult(
                q,
                totalSamples,
                dfBetween,
                dfWithin,
                ssBetween,
                ssWithin,
                msBetween,
                msWithin,
                fStatistic,
                fCrit,
                pVal,
                significant,
                textbookDf,
                textbookDr,
                textbookRatio
        );
    }

    public static double fTestPValue(double f, int df1, int df2) {
        if (df1 <= 0 || df2 <= 0) {
            throw new IllegalArgumentException("Degrees of freedom must be positive");
        }
        if (Double.isInfinite(f)) {
            return 0.0;
        }
        if (f <= 0.0) {
            return 1.0;
        }
        double x = df2 / (df2 + df1 * f);
        return regularizedIncompleteBeta(df2 / 2.0, df1 / 2.0, x);
    }

    public static double fCritical005(int df1, int df2) {
        double lo = 0.0;
        double hi = 1.0;
        while (fTestPValue(hi, df1, df2) > 0.05) {
            hi *= 2.0;
            if (hi > 1e9) {
                return hi;
            }
        }
        for (int i = 0; i < 80; i++) {
            double mid = 0.5 * (lo + hi);
            if (fTestPValue(mid, df1, df2) > 0.05) {
                lo = mid;
            } else {
                hi = mid;
            }
        }
        return 0.5 * (lo + hi);
    }

    private static double studentTTwoSidedPValue(double tAbs, int df) {
        double x = df / (df + tAbs * tAbs);
        return regularizedIncompleteBeta(df / 2.0, 0.5, x);
    }

    private static double regularizedIncompleteBeta(double a, double b, double x) {
        if (x <= 0.0) {
            return 0.0;
        }
        if (x >= 1.0) {
            return 1.0;
        }
        double bt = Math.exp(
                logGamma(a + b) - logGamma(a) - logGamma(b)
                        + a * Math.log(x) + b * Math.log(1.0 - x)
        );
        if (x < (a + 1.0) / (a + b + 2.0)) {
            return bt * betaContinuedFraction(a, b, x) / a;
        }
        return 1.0 - bt * betaContinuedFraction(b, a, 1.0 - x) / b;
    }

    private static double betaContinuedFraction(double a, double b, double x) {
        final int maxIter = 200;
        final double eps = 3.0e-14;
        final double fpMin = 1.0e-300;

        double qab = a + b;
        double qap = a + 1.0;
        double qam = a - 1.0;
        double c = 1.0;
        double d = 1.0 - qab * x / qap;
        if (Math.abs(d) < fpMin) {
            d = fpMin;
        }
        d = 1.0 / d;
        double h = d;

        for (int m = 1; m <= maxIter; m++) {
            int m2 = 2 * m;
            double aa = m * (b - m) * x / ((qam + m2) * (a + m2));
            d = 1.0 + aa * d;
            if (Math.abs(d) < fpMin) {
                d = fpMin;
            }
            c = 1.0 + aa / c;
            if (Math.abs(c) < fpMin) {
                c = fpMin;
            }
            d = 1.0 / d;
            h *= d * c;

            aa = -(a + m) * (qab + m) * x / ((a + m2) * (qap + m2));
            d = 1.0 + aa * d;
            if (Math.abs(d) < fpMin) {
                d = fpMin;
            }
            c = 1.0 + aa / c;
            if (Math.abs(c) < fpMin) {
                c = fpMin;
            }
            d = 1.0 / d;
            double del = d * c;
            h *= del;
            if (Math.abs(del - 1.0) < eps) {
                break;
            }
        }
        return h;
    }

    private static double logGamma(double z) {
        double[] cof = {
                76.18009172947146,
                -86.50532032941677,
                24.01409824083091,
                -1.231739572450155,
                0.1208650973866179e-2,
                -0.5395239384953e-5
        };
        double x = z;
        double y = z;
        double tmp = x + 5.5;
        tmp -= (x + 0.5) * Math.log(tmp);
        double ser = 1.000000000190015;
        for (double c : cof) {
            y += 1.0;
            ser += c / y;
        }
        return -tmp + Math.log(2.5066282746310005 * ser / x);
    }
}
