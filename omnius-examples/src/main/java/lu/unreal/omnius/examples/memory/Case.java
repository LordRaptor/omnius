package lu.unreal.omnius.examples.memory;

/**
 * One run of a task, from the first signal to the answer.
 *
 * @param inputs one row per tick with the left signal, the right signal and "answer now"; the last three rows are
 *        the question
 * @param right whether the right answer is "right", not "left"
 */
record Case(double[][] inputs, boolean right) { }
