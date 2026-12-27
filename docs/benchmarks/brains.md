# How fast brains tick

The goal: a simulation with 10,000 creatures can tick every brain once per frame at 60 frames per second, so in under 16 ms, on one processor core and without creating garbage.

| Kind of brain        | 10,000 ticks    | Per brain | Garbage collections |
|----------------------|-----------------|-----------|---------------------|
| Without memory       | 6.51 ± 0.26 ms  | 0.65 µs   | 0                   |
| With memory          | 5.91 ± 0.26 ms  | 0.59 µs   | 0                   |
| With memory and keep | 8.68 ± 0.23 ms  | 0.87 µs   | 0                   |

The goal is met for all three kinds. With `keep`, a tick takes about half as long again as with memory alone.

- The ± is the 99.9% confidence interval over 45 measurements of one second, five in each of nine separate JVMs.
- JMH reports about 40 to 60 bytes allocated per 10,000 ticks. If each tick created even one object, it would be at least 160,000 bytes. The rate is the same for all kinds, 0.007 MB/s, which points to the measuring itself.

## What was measured

[`BrainBenchmark`](../../omnius-core/src/jmh/java/lu/unreal/omnius/brain/BrainBenchmark.java) ticks 10,000 brains on one thread. Every brain has its own genome, grown by mutation, with 8 inputs and 3 outputs. On average that is about 21 nodes and 59 connections, 50 of them enabled. The brains are visited in a random order and get different inputs from tick to tick.

The brains with `keep` are the same ones as with memory, but every hidden and output node has a `keep` other than 0, so that it [forgets slowly](../../README.md#nodes-that-forget-slowly). So no brain of this size has more to compute for `keep`.

Only the brains are measured. What creatures sense and do comes on top, and larger brains take longer.

## Did `keep` slow down the other brains?

No difference was found. The code before `keep` (`master` at commit `464a903`) and the code with it were measured in turns, three times each:

| Kind of brain  | Before `keep`   | With the code for `keep` |
|----------------|-----------------|--------------------------|
| Without memory | 6.92 ± 0.20 ms  | 6.51 ± 0.26 ms           |
| With memory    | 6.00 ± 0.23 ms  | 5.91 ± 0.26 ms           |

The averages of the single JVMs differ more than these ranges suggest. Judged by those nine averages, the differences are -0.40 ± 0.76 ms and -0.09 ± 0.71 ms (99.9% confidence intervals), so both can be chance. A slowdown of up to about 0.6 ms with memory, or 10%, can't be ruled out either.

## Where

Measured on 2026-12-27. The computer was in use, but not busy: all programs together, the benchmark included, took 15 to 26% of the processor on average during a run, with peaks of up to 70%.

- Intel Core i7-7700, 3.6 GHz, 4 cores (one used), 32 GB memory
- Windows 10, Oracle JDK 25.0.2 with its default settings
- JMH 1.37

## Repeat it

```
./gradlew :omnius-core:jmh "-PjmhInclude=BrainBenchmark"
```

It takes about two and a half minutes and gives 15 measurements for each kind. The tables above are from three such rounds. Other programs running at the same time make the results slower.
