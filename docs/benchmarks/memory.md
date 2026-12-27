# How well brains remember

The question: can evolved brains learn tasks in which they have to remember what they saw some ticks ago, and how long does that take? This page is the baseline for comparing later changes to memory.

| Task            | Brain          | Solved   | Median generations |
|-----------------|----------------|----------|--------------------|
| recall, short   | without memory | 0 of 50  | 300.0              |
| recall, short   | memory         | 50 of 50 | 30.5               |
| recall, long    | without memory | 0 of 50  | 300.0              |
| recall, long    | memory         | 50 of 50 | 31.0               |
| counting, short | without memory | 0 of 50  | 300.0              |
| counting, short | memory         | 19 of 50 | 300.0              |
| counting, long  | without memory | 0 of 50  | 300.0              |
| counting, long  | memory         | 0 of 50  | 300.0              |

- The tasks need memory: without it, no run was solved.
- With memory, every recall run was solved. The long waits took about as many generations as the short ones.
- Counting is the hard part. 19 of 50 runs solved short counting, after 49 to 297 generations, and none solved long counting.

Each row is 50 runs with the seeds 101 to 150. The median is over all of them, and a run that isn't solved counts as 300 generations. Other seeds would give somewhat different numbers: 19 of 50 means that the real share is probably between a quarter and a half.

## The tasks

A brain has three inputs, "left signal", "right signal" and "answer now", and two outputs, left and right. It takes one step in every tick, and it is reset before each case.

| Task            | Signals | Empty ticks                        | Question                    |
|-----------------|---------|------------------------------------|-----------------------------|
| recall, short   | 1       | 5 to 10 before the question        | Which side was the signal?  |
| recall, long    | 1       | 100 to 200 before the question     | Which side was the signal?  |
| counting, short | 3       | 0 to 3 between two signals         | Which side had more?        |
| counting, long  | 7       | 0 to 3 between two signals         | Which side had more?        |

- Every signal is left or right at random and lasts one tick. In counting, the question follows directly after the last signal.
- The question lasts three ticks, in which "answer now" is on. Only the outputs of the last one count: the answer is right if the output of the right side is larger than the other one by at least 0.1.
- In every tick without a signal, both signal inputs have noise, evenly spread within ±0.1.

## How a run works

- A population of 150, at most 300 generations, `TANH` hidden nodes, and otherwise the default settings of the library.
- Every generation is scored on 40 new cases, half with each answer. The score is the share of right answers, plus up to 0.25 for how far the right output is ahead.
- A run is solved when the best genome of a generation gets at least 95% of its training cases right and at least 95% of 200 test cases. The test cases are the same in all generations of a run and never count for the score.

[The code](../../omnius-examples/src/main/java/lu/unreal/omnius/examples/memory) has the details.

## How the difficulty was chosen

The waits and the number of signals were chosen with the brain with memory on seeds 1 to 10, before the runs above. The rule: at least one task must be solved by some runs, but not all. These seeds are not among those of the table above.

The first settings didn't meet it:

| Task            | Signals | Empty ticks | Solved   | Median generations |
|-----------------|---------|-------------|----------|--------------------|
| recall, short   | 1       | 5 to 10     | 10 of 10 | 28.5               |
| recall, long    | 1       | 30 to 60    | 10 of 10 | 24.0               |
| counting, short | 5       | 0 to 3      | 0 of 10  | 300.0              |
| counting, long  | 15      | 0 to 3      | 0 of 10  | 300.0              |

So long recall got longer waits and counting got fewer signals. These settings met the rule, and they were kept:

| Task            | Signals | Empty ticks | Solved   | Median generations |
|-----------------|---------|-------------|----------|--------------------|
| recall, short   | 1       | 5 to 10     | 10 of 10 | 28.5               |
| recall, long    | 1       | 100 to 200  | 10 of 10 | 29.0               |
| counting, short | 3       | 0 to 3      | 6 of 10  | 240.0              |
| counting, long  | 7       | 0 to 3      | 0 of 10  | 300.0              |

Both recall tasks were still at the ceiling: waits of 100 to 200 ticks did not make recall harder for a brain with memory. A later change can't solve more recall runs, only solve them in fewer generations.

## Where

Measured on 2026-12-26 and 2026-12-27 (over midnight), in 20 minutes, with commit `9eba572`. Its library code is that of release 1.2.0.

- Intel Core i7-7700, 3.6 GHz, 4 cores (8 threads, one run per thread), 32 GB memory
- Windows 10, Oracle JDK 25.0.2 with its default settings

Another Gradle process was busy when the measurement started, so it may take less time on an idle computer. This changes the time, not the table.

## Repeat it

```
./gradlew :omnius-examples:runMemory --args="--seed 101 --runs 50"
```

The code of commit `9eba572` with these options gives the same table. The command takes about 20 minutes on the computer above. The table of the first settings comes from `--variant memory --seed 1 --runs 10` at commit `d062546`, that of the kept settings from the same options at commit `ad4cdbb`.
