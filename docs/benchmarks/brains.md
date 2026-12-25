# How fast brains tick

The goal: a simulation with 10,000 creatures can tick every brain once per frame at 60 frames per second, so in under 16 ms, on one processor core and without creating garbage.

| Kind of brain  | 10,000 ticks    | Per brain | Garbage collections |
|----------------|-----------------|-----------|---------------------|
| Without memory | 6.70 ± 0.45 ms  | 0.67 µs   | 0                   |
| With memory    | 5.58 ± 0.17 ms  | 0.56 µs   | 0                   |

The goal is met for both kinds.

- The ± is the 99.9% confidence interval over 15 measurements of one second, five in each of three separate JVMs.
- JMH reports about 40 bytes allocated per 10,000 ticks. If each tick created even one object, it would be at least 160,000 bytes. The rate is the same for both kinds, 0.007 MB/s, which points to the measuring itself.

## What was measured

[`BrainBenchmark`](../../omnius-core/src/jmh/java/lu/unreal/omnius/brain/BrainBenchmark.java) ticks 10,000 brains on one thread. Every brain has its own genome, grown by mutation, with 8 inputs and 3 outputs. On average that is about 21 nodes and 59 connections, 50 of them enabled. The brains are visited in a random order and get different inputs from tick to tick.

Only the brains are measured. What creatures sense and do comes on top, and larger brains take longer.

## Where

Measured on 2026-12-25 on an otherwise idle computer:

- Intel Core i7-7700, 3.6 GHz, 4 cores (one used), 32 GB memory
- Windows 10, Oracle JDK 25.0.2 with its default settings
- JMH 1.37

## Repeat it

```
./gradlew :omnius-core:jmh "-PjmhInclude=BrainBenchmark"
```

It takes about a minute and a half. Other programs running at the same time make the results slower.
