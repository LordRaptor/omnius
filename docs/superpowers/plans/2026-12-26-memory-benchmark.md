# Memory Benchmark Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A repeatable program that measures how well evolved brains remember, with published numbers for no memory and today's memory.

**Architecture:** A new package `lu.unreal.omnius.examples.memory` in `omnius-examples`, on top of the public API of `omnius-core` only. `Level` makes cases, `Exam` plays them to a brain, `MemoryRun` trains one population, and `MemoryBenchmark` is the program that runs many in parallel and prints the table.

**Tech Stack:** Java 25, Gradle, JUnit 5. No new dependencies.

**Spec:** `docs/superpowers/specs/2026-12-26-evolvable-memory-design.md`, "Part 1: the benchmark". Part 2 (`keep`) gets its own plan once this part is merged and its tasks are fixed.

## Global Constraints

- Change nothing in `omnius-core`, the viewers, or the XOR and survival examples.
- The same seed always gives the same result, however many threads run.
- All tests of `omnius-examples` together stay under 60 seconds.
- Population 150, at most 300 generations, `TANH` hidden nodes, one step per tick, otherwise the library's defaults.
- Seeds 1 to 10 for development and calibration. Seeds 101 to 150 only for the published table, in task 4.
- Commit types that don't release: `test:`, `docs:`, `build:`. Never `feat:`, `fix:` or `perf:`.
- Follow the comment, naming and test style of `examples/xor/Xor.java` and `XorTest.java`. Commit messages end with `Co-Authored-By: Claude Opus 5.6 <noreply@anthropic.com>`.
- A sync program can lock files for a moment. If git or Gradle fails for that reason, wait shortly and retry.

## Review Focus

- An option with a bad value (`--runs 0`, `--level nonsense`, `--seed` without a number): one clear message naming it, before any training starts. (Task 3)
- A computer whose language writes decimals with a comma: the table is the same. (Task 3)
- A run that fails in a worker thread: the program fails with that error, instead of hanging or printing a table without it. (Task 3)
- A brain whose outputs are equal or nearly so: counts as wrong, for both answers. (Task 1)
- What a brain remembers from the case before: must not affect the next one. (Task 1)

---

### Task 1: The tasks and how they are marked

> Calibration in task 4 replaced some numbers below: long recall now waits 100 to 200 ticks, and counting has 3 (short) or 7 (long)
> signals. The spec has the current ones.

**Files:**
- Create: `omnius-examples/src/main/java/lu/unreal/omnius/examples/memory/Level.java`, `Case.java`, `Exam.java`
- Test: `omnius-examples/src/test/java/lu/unreal/omnius/examples/memory/LevelTest.java`, `ExamTest.java`

**Interfaces:**
- Consumes: `Brain.of(Genome)`, `brain.reset()`, `brain.tick(double[], double[])`, `SeededRandom.derived(long seed, long... keys)`.
- Produces (package-private):
  - `record Case(double[][] inputs, boolean right)`: one row of 3 inputs per tick, the three ticks of the question included.
  - `enum Level { SHORT_RECALL, LONG_RECALL, SHORT_COUNTING, LONG_COUNTING }` with `List<Case> cases(int count, RandomGenerator random)` and `String label()` ("recall, short", ...).
  - `final class Exam` with `Exam(List<Case> cases)`, `Result take(Genome genome)`, `record Result(double correctShare, double score)`. Safe to use from several threads.

Inputs are `{left, right, answerNow}`, outputs `{left, right}`. A signal is 1 on its input for one tick; the other signal input is then 0. In every other tick, both signal inputs are evenly spread within ±0.1. `answerNow` is 1 in the last three ticks and 0 before.
Recall: one signal in the first tick, then a wait of 5 to 10 (short) or 30 to 60 (long) ticks, both ends included. Counting: 5 (short) or 15 (long) signals with 0 to 3 empty ticks between two of them, each side equally likely, and the question directly after the last.
Exactly half of the cases have each answer (`count` must be even, else `IllegalArgumentException`). For counting, draw the signals and mirror all of them if the majority is on the wrong side.

`lead` is the correct output minus the other one, in the last tick. A case is correct if `lead >= 0.1`. `score = correctShare + 0.25 × mean of (clamp(lead, −1, 1) + 1) / 2`.

- [ ] **Step 1: Write the failing tests.** `LevelTest`, for every level with 200 cases: half have each answer; the number of ticks lies in 9..14, 34..64, 8..20 and 18..60; `answerNow` is 1 in exactly the last three ticks; the number of signals is 1, 1, 5 and 15, and their majority matches `right`; every other signal input is within ±0.1 and not all are 0; the same random state gives the same cases; an odd count is rejected. `ExamTest`, with hand-made genomes (see step 3):
  - `aLoopSolvesShortRecall`: `correctShare == 1.0` on 200 cases.
  - `withoutMemoryHalfAtMostIsRight`: a memoryless genome gets at most 0.55 on short recall.
  - `equalOutputsAreWrong`: a genome without connections gives `correctShare == 0.0` and `score == 0.125`.
  - `casesDoNotAffectEachOther`: a list of cases and its reverse give the same `correctShare`.
- [ ] **Step 2: Run** `./gradlew :omnius-examples:test --tests "*memory*"`. Expected: compilation fails.
- [ ] **Step 3: Implement.** For the recall genome, connect left to the left output and right to the right output with a positive weight, each output to itself with a positive weight, and each output to the other with a negative one, so that the first signal wins and stays. `Exam` resets the brain before each case and reuses its output array.
- [ ] **Step 4: Run** the same command. Expected: PASS.
- [ ] **Step 5: Commit** `test: add memory tasks for evolved brains`.

### Task 2: One training run

**Files:**
- Create: `.../examples/memory/Variant.java`, `MemoryRun.java`
- Test: `.../examples/memory/MemoryRunTest.java`

**Interfaces:**
- Consumes: task 1; `Settings.builder(3, 2, kind)`, `Neat.create`, `Trainer.create`, `trainer.evolve`.
- Produces (package-private):
  - `enum Variant { WITHOUT_MEMORY, MEMORY }` with `Settings settings()` and `String label()`. Part 2 adds a third.
  - `record MemoryRun(Level level, Variant variant, long seed, boolean solved, int generations, double testShare)` with `static MemoryRun train(Level level, Variant variant, long seed, int mostGenerations)`. `generations` is `mostGenerations` if unsolved. `testShare` is that of the last best genome.

40 training cases per generation, from `SeededRandom.derived(seed, 1, generation)`. 200 test cases from `SeededRandom.derived(seed, 2)`. The best genome of a generation takes the test only if at least 95% of its training cases are right; the run is solved if at least 95% of the test cases are. Turn off the trainer's own threads, as whole runs are parallel.

- [ ] **Step 1: Write the failing tests:** `theSameSeedGivesTheSameRun` (record equality, 10 generations, `SHORT_COUNTING`); `memorySolvesAnEasyLevel` (`SHORT_RECALL`, `MEMORY`, three fixed seeds out of 1 to 10 that solve it); `withoutMemoryNothingIsSolved` (`SHORT_RECALL`, seed 1, 30 generations: unsolved, `generations == 30`, `testShare < 0.95`).
- [ ] **Step 2: Run** `./gradlew :omnius-examples:test --tests "*MemoryRunTest"`. Expected: compilation fails.
- [ ] **Step 3: Implement.** If no seed from 1 to 10 solves `SHORT_RECALL`, check the code for errors first. If it is right, keep the test for the level that most seeds solve and report the finding. Don't change the tasks here.
- [ ] **Step 4: Run** all tests: `./gradlew :omnius-examples:test`. Expected: PASS in under 60 seconds.
- [ ] **Step 5: Commit** `test: train brains on the memory tasks`.

### Task 3: The program

**Files:**
- Create: `.../examples/memory/MemoryBenchmark.java`
- Modify: `omnius-examples/build.gradle` (task `runMemory`, like `runXor`), `README.md` (one row in the table of examples, near line 424)
- Test: `.../examples/memory/MemoryBenchmarkTest.java`

**Interfaces:**
- Consumes: `MemoryRun.train`, `Level`, `Variant`.
- Produces: `public static void main(String... args)` and `static void run(PrintStream out, String... args)`.

Options: `--level <name>` and `--variant <name>` (names in lower case with hyphens, such as `short-recall`; default all), `--seed <first>` (default 1), `--runs <number>` (default 10), `--generations <number>` (default 300). At least 1 for the last two.

Output: the table below, one row per level and variant in the order of the enums. The median of an even number of runs is the mean of the middle two, with one decimal. Progress goes to `System.err`, so that the table can be redirected.

```
| Task | Brain | Solved | Median generations |
|---|---|---|---|
| recall, short | without memory | 0 of 10 | 300.0 |
```

- [ ] **Step 1: Write the failing tests:** `printsOneRowPerLevelAndVariant` (`--runs 2 --generations 2`: 2 + 8 lines); `theTableIsTheSameEveryTime` (twice, same options, equal text); `writesDecimalsWithAPoint` (default locale `Locale.GERMANY` during the test, restored afterwards); `rejectsBadOptions` for `--sead 1`, `--runs 0`, `--generations 0`, `--level nonsense`, `--seed x` and `--seed` alone, each an `IllegalArgumentException` whose message contains the option or value; `aFailingRunFailsTheProgram`, through a package-private overload that takes the function that does one run.
- [ ] **Step 2: Run** `./gradlew :omnius-examples:test --tests "*MemoryBenchmarkTest"`. Expected: compilation fails.
- [ ] **Step 3: Implement**, one run per thread on a fixed pool with one thread per processor.
- [ ] **Step 4: Run** `./gradlew build`. Expected: BUILD SUCCESSFUL, example tests under 60 seconds. Then `./gradlew :omnius-examples:runMemory --args="--runs 2 --generations 5"`. Expected: a table with 8 rows.
- [ ] **Step 5: Commit** `test: add a program that measures memory`.

### Task 4: Calibrate and publish

**Files:**
- Create: `docs/benchmarks/memory.md`
- Modify, only if calibration demands it: `Level.java`, `LevelTest.java`, and the numbers in the spec

- [ ] **Step 1: Calibrate.** Run `./gradlew :omnius-examples:runMemory --args="--variant memory --seed 1 --runs 10"`. If at least one level has 1 to 9 of 10 solved, the difficulty is fixed. Otherwise every level is at an extreme: change only the waits, the number of signals or the gaps, make levels harder if all are solved and easier if none is, update tests and spec, and repeat. Note every table on the way.
- [ ] **Step 2: Commit** any change as `test: adjust the difficulty of the memory tasks`. From here on, tasks and settings are fixed.
- [ ] **Step 3: Measure once,** with the committed code: `./gradlew :omnius-examples:runMemory --args="--seed 101 --runs 50"`. Never repeat it because the numbers disappoint.
- [ ] **Step 4: Write `docs/benchmarks/memory.md`** in the style of `brains.md`: what it shows, the table, how the tasks work, what counts as solved, the calibration with its tables, computer and Java version, the command and how long it took. State only what the numbers show.
- [ ] **Step 5: Run** `./gradlew build`. Expected: BUILD SUCCESSFUL.
- [ ] **Step 6: Commit** `docs: publish how well brains remember`.
