package lu.unreal.omnius.network;

/** The inner loops, in a form that the compiler of the JVM turns into vector instructions. */
final class Vectors {
    private Vectors() {
    }

    /** Adds a multiple of one array to another. */
    static void addScaled(double factor, double[] values, double[] sum) {
        for (int i = 0; i < sum.length; i++) {
            sum[i] += factor * values[i];
        }
    }

    /** Adds the rows of a matrix, each times its own factor, to the sum. */
    static void addProduct(double[] factors, double[][] rows, double[] sum) {
        int i = 0;
        // Four at a time read and write the sum less often.
        for (; i + 3 < factors.length; i += 4) {
            addFour(factors[i], rows[i], factors[i + 1], rows[i + 1], factors[i + 2], rows[i + 2], factors[i + 3],
                    rows[i + 3], sum);
        }
        for (; i < factors.length; i++) {
            addScaled(factors[i], rows[i], sum);
        }
    }

    private static void addFour(double fa, double[] a, double fb, double[] b, double fc, double[] c, double fd,
            double[] d, double[] sum) {
        for (int i = 0; i < sum.length; i++) {
            sum[i] += fa * a[i] + fb * b[i] + fc * c[i] + fd * d[i];
        }
    }

    /** {@return the sum of the products of two arrays} The order of the additions is fixed, so the result always is. */
    static double dot(double[] a, double[] b) {
        double s0 = 0;
        double s1 = 0;
        double s2 = 0;
        double s3 = 0;
        int i = 0;
        for (; i + 3 < a.length; i += 4) {
            s0 += a[i] * b[i];
            s1 += a[i + 1] * b[i + 1];
            s2 += a[i + 2] * b[i + 2];
            s3 += a[i + 3] * b[i + 3];
        }
        for (; i < a.length; i++) {
            s0 += a[i] * b[i];
        }
        return s0 + s1 + (s2 + s3);
    }
}
