package lu.unreal.omnius.network;

import java.util.Arrays;
import java.util.List;
import java.util.stream.IntStream;
import lu.unreal.omnius.internal.SaveWriter;
import lu.unreal.omnius.internal.SavedObject;

/**
 * Changes parameters step by step so that a result gets smaller, given its gradient. This is the usual Adam algorithm by
 * Kingma and Ba, with the usual rates of decay: 0.9 for the averages and 0.999 for the squares.
 *
 * <p>Not thread-safe.
 */
public final class Adam {
    private static final String FORMAT = "omnius-adam";
    private static final int VERSION = 1;
    private static final double AVERAGE_DECAY = 0.9;
    private static final double SQUARE_DECAY = 0.999;

    private final double epsilon;
    private final double[][] averages;
    private final double[][] squares;
    private long steps;

    private Adam(double epsilon, double[][] averages, double[][] squares, long steps) {
        if (!(epsilon > 0 && epsilon < Double.POSITIVE_INFINITY)) {
            throw new IllegalArgumentException("epsilon must be above 0: " + epsilon);
        }
        this.epsilon = epsilon;
        this.averages = averages;
        this.squares = squares;
        this.steps = steps;
    }

    /**
     * Creates an optimiser that has taken no steps.
     *
     * @param parameters arrays of the sizes of those that it will change, such as {@link Network#parameters()}
     * @param epsilon a small number that limits the steps where the gradient is tiny; 1e-5 is usual here
     * @return the optimiser
     * @throws IllegalArgumentException if the parameters are {@code null} or epsilon isn't above 0
     */
    public static Adam create(double[][] parameters, double epsilon) {
        if (parameters == null) {
            throw new IllegalArgumentException("parameters must not be null");
        }
        return new Adam(epsilon, zeros(parameters), zeros(parameters), 0);
    }

    private static double[][] zeros(double[][] like) {
        return Arrays.stream(like).map(row -> new double[row.length]).toArray(double[][]::new);
    }

    /**
     * Changes the parameters a little, against the gradient.
     *
     * @param parameters the numbers to change
     * @param gradient how the result to make smaller changes with each of them
     * @param learningRate about how far each may move
     * @throws IllegalArgumentException if the sizes don't fit; nothing has changed then
     */
    public void step(double[][] parameters, double[][] gradient, double learningRate) {
        checkSizes(parameters, "parameters");
        checkSizes(gradient, "gradient");
        steps++;
        // StrictMath gives the same digits on every machine.
        double rate = learningRate / (1 - StrictMath.pow(AVERAGE_DECAY, steps));
        double scale = 1 / Math.sqrt(1 - StrictMath.pow(SQUARE_DECAY, steps));
        for (int row = 0; row < parameters.length; row++) {
            step(parameters[row], gradient[row], averages[row], squares[row], rate, scale, epsilon);
        }
    }

    private static void step(double[] parameters, double[] gradient, double[] averages, double[] squares, double rate,
            double scale, double epsilon) {
        for (int i = 0; i < parameters.length; i++) {
            double slope = gradient[i];
            averages[i] = AVERAGE_DECAY * averages[i] + (1 - AVERAGE_DECAY) * slope;
            squares[i] = SQUARE_DECAY * squares[i] + (1 - SQUARE_DECAY) * slope * slope;
            parameters[i] -= rate * averages[i] / (Math.sqrt(squares[i]) * scale + epsilon);
        }
    }

    private void checkSizes(double[][] rows, String name) {
        if (!fits(rows)) {
            throw new IllegalArgumentException(name + " must have the sizes that the optimiser was created for");
        }
    }

    /**
     * Says whether this optimiser can change these parameters.
     *
     * @param parameters the arrays
     * @return whether they have the sizes it was created for
     */
    public boolean fits(double[][] parameters) {
        return parameters.length == averages.length && IntStream.range(0, parameters.length)
                .allMatch(i -> parameters[i].length == averages[i].length);
    }

    /** {@return how many steps it has taken} */
    public long steps() {
        return steps;
    }

    /**
     * Returns an optimiser that goes on from here with another epsilon.
     *
     * @param value the new epsilon, above 0
     * @return a new optimiser; this one stays as it is
     * @throws IllegalArgumentException if the value isn't above 0
     */
    public Adam withEpsilon(double value) {
        return new Adam(value, copy(averages), copy(squares), steps);
    }

    private static double[][] copy(double[][] rows) {
        return Arrays.stream(rows).map(double[]::clone).toArray(double[][]::new);
    }

    /** {@return a JSON document with everything needed to go on} */
    public String toJson() {
        return SaveWriter.document(FORMAT, VERSION, out -> {
            out.number("epsilon", epsilon);
            out.longText("steps", steps);
            out.objects("rows", IntStream.range(0, averages.length).boxed().toList(), (to, row) -> {
                to.numbers("averages", averages[row]);
                to.numbers("squares", squares[row]);
            });
        });
    }

    /**
     * Loads what {@link #toJson} saved.
     *
     * @param json the document
     * @return the optimiser
     * @throws IllegalArgumentException if the text is {@code null}
     * @throws lu.unreal.omnius.save.SaveFormatException if the document is invalid
     */
    public static Adam fromJson(String json) {
        return SavedObject.read(json, FORMAT, VERSION, saved -> {
            record Row(double[] averages, double[] squares) {
            }
            List<Row> rows = saved.objects("rows", row -> new Row(row.numbers("averages"), row.numbers("squares")));
            for (Row row : rows) {
                if (row.averages().length != row.squares().length
                        || Arrays.stream(row.squares()).anyMatch(square -> square < 0)) {
                    throw saved.invalid("rows must have as many squares as averages, and none below 0");
                }
            }
            long steps = saved.longText("steps");
            if (steps < 0 || steps > Long.MAX_VALUE / 2) {
                throw saved.invalid("steps must be at least 0 and not absurdly large: " + steps);
            }
            return new Adam(saved.number("epsilon"), rows.stream().map(Row::averages).toArray(double[][]::new),
                    rows.stream().map(Row::squares).toArray(double[][]::new), steps);
        });
    }
}
