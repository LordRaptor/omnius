package lu.unreal.omnius.ppo;

/** Checks what callers pass in. */
final class Checks {
    /** Larger numbers could become infinite when they are squared and added up. */
    private static final double LARGEST = 1e100;

    private Checks() {
    }

    static void observation(double[] observation, int inputs) {
        if (observation == null || observation.length != inputs) {
            throw new IllegalArgumentException("an observation must have " + inputs + " numbers: "
                    + (observation == null ? "null" : "it has " + observation.length));
        }
        for (int i = 0; i < inputs; i++) {
            number(observation[i], "observation", i);
        }
    }

    static void number(double value, String name, int index) {
        if (!(Math.abs(value) <= LARGEST)) {
            throw new IllegalArgumentException(name + "[" + index + "] must be within -1e100 to 1e100: " + value);
        }
    }

    /** Accepts {@code null}, as then everything is possible. */
    static void mask(boolean[] possible, ActionSpace space) {
        if (possible == null) {
            return;
        }
        if (possible.length != space.totalOptions()) {
            throw new IllegalArgumentException("a mask must have one value for each of the " + space.totalOptions()
                    + " options: it has " + possible.length);
        }
        int start = 0;
        for (int choice = 0; choice < space.options().size(); choice++) {
            int end = start + space.options().get(choice);
            boolean any = false;
            for (int i = start; i < end; i++) {
                any |= possible[i];
            }
            if (!any) {
                throw new IllegalArgumentException("choice " + choice + " has no possible option");
            }
            start = end;
        }
    }

    static void rows(Object[] rows, int worlds, String name) {
        if (rows == null || rows.length != worlds) {
            throw new IllegalArgumentException(name + " must have one row for each of the " + worlds + " worlds: "
                    + (rows == null ? "null" : "it has " + rows.length));
        }
    }
}
