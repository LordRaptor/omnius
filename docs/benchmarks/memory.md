# How well brains remember

The question: can evolved brains learn tasks in which they have to remember what they saw some ticks ago, and how long does that take? This page compares three kinds of brain: without memory, with memory, and with memory and `keep`.

`keep` is a number of every hidden and output node that says how slowly the node forgets: in every step, its value becomes `keep * old value + (1 - keep) * new result`. Evolution changes it only if `Settings.changeKeepProbability` is above 0. It is off by default.

| Task            | Brain            | Solved   | Median generations |
|-----------------|------------------|----------|--------------------|
| recall, short   | without memory   | 0 of 50  | 300.0              |
| recall, short   | memory           | 50 of 50 | 30.5               |
| recall, short   | memory with keep | 50 of 50 | 19.0               |
| recall, long    | without memory   | 0 of 50  | 300.0              |
| recall, long    | memory           | 50 of 50 | 31.0               |
| recall, long    | memory with keep | 50 of 50 | 26.5               |
| counting, short | without memory   | 0 of 50  | 300.0              |
| counting, short | memory           | 19 of 50 | 300.0              |
| counting, short | memory with keep | 44 of 50 | 57.5               |
| counting, long  | without memory   | 0 of 50  | 300.0              |
| counting, long  | memory           | 0 of 50  | 300.0              |
| counting, long  | memory with keep | 35 of 50 | 189.5              |

- The tasks need memory: without it, no run was solved.
- With memory, with or without `keep`, every recall run was solved. With `keep`, the median was lower: 19.0 instead of 30.5 generations for short recall, and 26.5 instead of 31.0 for long recall.
- Counting is the hard part. Without `keep`, 19 of 50 runs solved short counting, after 49 to 297 generations, and none solved long counting. With `keep`, 44 solved short counting, after 15 to 293 generations, and 35 solved long counting, after 64 to 273.
- This is about these two kinds of task, recall and counting. It doesn't say how `keep` does on others.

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

- A population of 150, at most 300 generations, `TANH` hidden nodes, and otherwise the default settings of the library. Memory with `keep` differs from memory only in `changeKeepProbability`, which is 0.3; `keepLimit` has its default, 0.99.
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

Both recall tasks were still at the ceiling: waits of 100 to 200 ticks did not make recall harder for a brain with memory. So `keep` could not solve more recall runs than memory, only solve them in fewer generations.

## How the probability of `keep` was chosen

`changeKeepProbability` was chosen from 0.03, 0.1 and 0.3 on the seeds 1 to 10, as the value that solves the most runs over all tasks. All runs are of memory with `keep`.

With 0.03, 37 of 40 runs were solved:

| Task            | Solved   | Median generations |
|-----------------|----------|--------------------|
| recall, short   | 10 of 10 | 22.5               |
| recall, long    | 10 of 10 | 18.0               |
| counting, short | 9 of 10  | 84.0               |
| counting, long  | 8 of 10  | 195.0              |

With 0.1, 33 of 40:

| Task            | Solved   | Median generations |
|-----------------|----------|--------------------|
| recall, short   | 10 of 10 | 20.5               |
| recall, long    | 10 of 10 | 25.0               |
| counting, short | 8 of 10  | 69.5               |
| counting, long  | 5 of 10  | 219.5              |

With 0.3, 40 of 40:

| Task            | Solved   | Median generations |
|-----------------|----------|--------------------|
| recall, short   | 10 of 10 | 20.5               |
| recall, long    | 10 of 10 | 22.5               |
| counting, short | 10 of 10 | 45.0               |
| counting, long  | 10 of 10 | 138.0              |

So 0.3 was picked, and committed before any run with `keep` used the seeds 101 to 150. It is the highest value tried, so a higher one might do better. The results don't rise steadily with the probability, and with 10 runs per task, chance plays a part in the differences.

## The rule for releasing `keep`

The [rule](../superpowers/specs/2026-12-26-evolvable-memory-design.md#is-it-worth-releasing) was agreed on 2026-12-27, before `keep` had any results. `keep` counts as a clear benefit if all three parts are met in the table of the seeds 101 to 150, which was made once:

| Part of the rule | Measured | Met |
|---|---|---|
| On at least one counting task, it solves at least 10 more of the 50 runs than memory | short: 44 instead of 19 (25 more); long: 35 instead of 0 (35 more) | yes |
| On no task, it solves more than 5 runs fewer | no task has fewer: 50 and 50 on both recall tasks, more on both counting tasks | yes |
| On both recall tasks, its median number of generations is at most twice that of memory | short: 19.0, at most 61.0 allowed; long: 26.5, at most 62.0 allowed | yes |

## Where

The rows without memory and with memory were measured on 2026-12-26 and 2026-12-27 (over midnight), in 20 minutes, with commit `9eba572`. Its library code is that of release 1.2.0. Another Gradle process was busy when the measurement started, so it may take less time on an idle computer. This changes the time, not the table.

The rows with `keep` were measured on 2026-12-27 with commit `9966e03`, in under 4 minutes. The rows with memory were measured again with the same commit just before, in 4 minutes, and are equal to those of `9eba572`. The rows without memory were not measured again.

The three tables of the probability are from commit `de6f470`, for 0.03 and 0.3 with only that value changed.

All on the same computer:

- Intel Core i7-7700, 3.6 GHz, 4 cores (8 threads, one run per thread), 32 GB memory
- Windows 10, Oracle JDK 25.0.2 with its default settings

## Repeat it

```
./gradlew :omnius-examples:runMemory --args="--seed 101 --runs 50"
```

With these options, the code of commit `9eba572` gives the rows without memory and with memory. That of commit `9966e03` also has `keep`; `--variant memory` or `--variant keep` measures only those rows. The tables of the probability come from `--variant keep --seed 1 --runs 10`. The table of the first settings comes from `--variant memory --seed 1 --runs 10` at commit `d062546`, that of the kept settings from the same options at commit `ad4cdbb`.
