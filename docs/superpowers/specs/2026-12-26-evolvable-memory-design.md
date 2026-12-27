# Memory benchmark and evolvable forgetting speed: design

Status: approved on 2026-12-26. Updated on 2026-12-27 for release 1.3.0, which came in between and took version 2 of the Neat
format. Parts marked *(call)* were decided by the author of this document, not by the project owner.

## What and why

Omnius is used mainly for artificial life and for AI players in video games. Both need creatures that remember: where food was,
what they saw a moment ago, whether something happens more often than something else. Brains with memory
(`BrainKind.withMemory`) can do that today only through connections that form loops or delays. Research on NEAT suggests that
such networks find it hard to remember for long.

This project adds two things, in this order:

1. **A memory benchmark** that measures how well evolved brains remember.
2. **`keep`**, a number per node that evolves and says how slowly the node forgets.

The benchmark decides whether the second part is worth releasing.

## Goals

- Measure memory with repeatable numbers: no memory, today's memory, and memory with `keep`.
- Let evolution find slow and fast nodes, so that a creature can hold on to something over many ticks.
- With `keep` turned off, which is the default, the same seed gives exactly the results of 1.3.0.
- Every file saved by 1.0.0 to 1.3.0 loads and continues exactly the same.

## Not part of this

- Gated or LSTM nodes, switches (latches), learning during a lifetime, and scent markers in the survival example.
- Any change to the settings or behaviour of the XOR and survival examples.
- Loading files that use `keep` in 1.3.0 or earlier. They must reject them with their usual message about an unknown version.

It would be a failure if `keep` were released without a measured benefit, or if a file were loaded and then silently
behaved differently.

## Constraints

- Java 25, no new dependencies in `omnius-core`. Genomes stay immutable. Ticks allocate nothing.
- The same seed always gives the same result, also when evaluating on several threads.
- Public API has Javadoc. Bad values give an `IllegalArgumentException` that names the value.
- The files in `omnius-core/src/test/resources/**/saved/v1` never change. New ones may be added.

## Approaches

| | How | Trade-off |
|---|---|---|
| A | `keep` in the genome, next to the nodes: `genome.keep(id)` | Every existing program compiles and runs. Mutation, crossover and saving must carry a second structure along |
| **B, picked by the owner** | `keep` as a component of `NodeGene`: `node.keep()` | Simplest and most natural. Record patterns such as `NodeGene(var id, ...)` stop compiling, and `toString` changes |

The owner picked B because cleaner is better, and decided that a break in compatibility means a new major version. It does
break source compatibility, so the release is **2.0.0**. That is no licence for other breaking changes *(call)*: apart from the
two effects above, code for 1.3.0 keeps compiling and running, and saved files and seeds keep the promises under Goals.

## Part 1: the benchmark

A new program in `omnius-examples`, package `lu.unreal.omnius.examples.memory`, started with
`gradlew :omnius-examples:runMemory`. Options, in the style of the existing examples: the task, the variant, the first seed, the
number of runs, and the number of generations. Without options it runs everything and prints a table in Markdown.

### Tasks *(details: call)*

All inputs and outputs are exchanged once per tick, with one step per tick. The brain's state is reset before each case.
The network has three inputs (left signal, right signal, "answer now") and two outputs (left, right). An answer is correct if the
output of the right side is larger, by at least 0.1, in the tick of "answer now" plus two ticks, during which that input
stays on. Only the last of these ticks counts, so that a hidden node has time to act.

- **Recall:** one signal for one tick, then a wait, then the question. Two levels: waits of 5 to 10 ticks, and of 100 to 200.
- **Counting:** an odd number of signals, each left or right at random and each one tick long, with 0 to 3 empty ticks between
  them. The question is which side came more often. Two levels: 3 signals, and 7.

In every tick without a signal, both signal inputs get small random noise (evenly spread within ±0.1), so that a brain can't rely
on perfect silence. That includes the waits, the empty ticks between signals and the ticks of the question. In the counting task
the question follows directly after the last signal.

- **Training cases:** 40 per generation, half with each answer, new in every generation but the same for all genomes of one.
- **Fitness:** the share of correct cases, plus a smaller part that rewards the right output for being ahead, so that there is a
  slope to climb. Fitness is never negative.
- **Solved:** the best genome of a generation gets at least 95% of 200 separate test cases right. The test cases are fixed per
  seed, never used for fitness, and checked only when the genome gets at least 95% of its training cases right.

### Variants

1. `BrainKind` without memory. It can't solve the tasks and shows that they really need memory.
2. Today's memory.
3. Memory with `keep`. Added in part 2.

All variants share the same settings: population 150, at most 300 generations, `TANH` hidden nodes, and otherwise the defaults of
the library *(call)*. Before part 2 starts, check the difficulty with today's memory on seeds 1 to 10 only. If every level is at an
extreme, solved by all runs or by none, in any mixture, change the difficulty until at least one level lies in between, and record
that in the results. After that, tasks and shared settings are fixed, and only then is the published table made.

### Results

For each task, level and variant: solved runs out of 50, and the median number of generations over all runs, where an unsolved run
counts as the maximum. They go to `docs/benchmarks/memory.md`, in the style of `brains.md`, with the command to repeat them. Runs
may use several threads, one run per thread. Use seeds 1 to 10 while developing and 101 to 150 for the published table.

The tests get a small, fast version: the tasks themselves are checked with hand-made genomes (one that can solve short recall, one
without memory that can't), the same seed gives the same result, and one easy level is solved for a few fixed seeds. All tests of
the examples together stay under 60 seconds.

## Part 2: `keep`

### What it does

A node with memory computes `value = keep × old value + (1 − keep) × activation(sum)`. `keep` is at least 0 and less than 1.

- 0 is today's behaviour. At 0.99, a value has halved after about 69 steps.
- It applies per step, so with several steps per tick the node forgets faster per tick. The Javadoc says so.
- Nodes with `keep` 0 must run today's code, not the formula, because the formula can turn −0.0 into +0.0.
- The result is limited to the range between the old value and the new one, so that rounding can't take a value past the limit
  that loading a brain's state checks.
- A genome in which every `keep` is 0 must not get measurably slower.

### Genome

`NodeGene` gets a fifth component, `double keep`. A second constructor with today's four parameters sets it to 0. −0.0 becomes
0.0. `keep` other than 0 is allowed only for hidden and output nodes, which `NodeGene` checks, and only in genomes with
memory, which `Genome` checks.

### Evolution *(details: call)*

Two new settings:

| Setting | Default | Meaning |
|---|---|---|
| `changeKeepProbability` | 0 | Probability that a new genome gets the `keep` of one node changed. Above 0 only with memory |
| `keepLimit` | 0.99 | Highest `keep` that mutation gives. At least 0, less than 1 |

- New genomes and new nodes from splitting a connection start with `keep` 0.
- The mutation comes last, after changing an activation. If its probability is 0, it must not draw a random number.
- It picks one hidden or output node at random and works on `t = 1 / (1 − keep)`, roughly the number of steps the node
  remembers, because equal steps in `keep` itself mean almost nothing near 0 and very much near 1. `t` ranges from 1 to
  `1 / (1 − keepLimit)`.
  - If `keep` is 0, and otherwise with probability 0.1: a new `t`, spread evenly on a logarithmic scale over the range.
  - Otherwise: `t` times `exp(0.5 × Gaussian)`, limited to the range. Reaching 1 sets `keep` to exactly 0.
  - With `keepLimit` 0 the result is always 0.
- Changing an activation, and all other copies of a node, preserve `keep`.
- **Crossover:** a node is still inherited whole, `keep` included. Where the choice between equal parents is random today
  only if the activations differ, it is now random if the activation or `keep` differs. If every `keep` is 0, the same random
  numbers are drawn as in 1.3.0.
- The distance between genomes ignores `keep`, as it ignores activations.
- Genomes with `keep` also work in a `Neat` whose `changeKeepProbability` is 0. They pass it on but don't change it. A `keep` above
  the limit is accepted and is only limited when that node mutates.

### Saving

- **Genome:** version 2 adds an optional field `keep` to a node, written only if it isn't 0. A genome in which every `keep` is 0 is
  written as version 1, byte for byte as in 1.3.0.
- **Neat:** version 3 adds `changeKeepProbability` and `keepLimit`, both required, to what version 2 has. If both have their default,
  version 1 or 2 is written, byte for byte as in 1.3.0. `keepLimit` alone also counts, so that no setting is lost.
- **Brain, speciation and trainer** stay at version 1. The documents inside them have their own version.
- Reading accepts every version so far. `keep` and the new settings are ignored in documents of an older version, as every
  unknown field is.
- `docs/save-format.md` describes this, including that the version written depends on the content.

### Elsewhere

- Both viewers show `keep` in the description of a node, only if it isn't 0.
- The README explains when to turn it on, with a short example.
- The speed benchmark for brains gets a variant with `keep`, and `docs/benchmarks/brains.md` its result.

### Tests that must exist

- **Against the real 1.3.0:** record results with the released 1.3.0 jar, not with the code on `master`: evolution over several
  generations, with and without memory, equal parents included. The new code must reproduce them exactly. Record them so that they
  hold on Windows and on Linux in CI, as the existing tests for saved files do.
- Every file in `saved/v1` that this project's code can write is loaded and saved again without a changed byte. New v2 files are
  added, and continue with exact values.
- 1.3.0 rejects a genome of version 2 and a `Neat` of version 3. This is checked once by hand with the released jar and reported in the pull
  request.
- A program compiled against 1.3.0 that creates and reads nodes runs with the new jar. Also checked once by hand.
- The formula with several steps, the memory limit after rounding, no allocation in ticks, the mutation's range and its way back to
  0, inheritance, and every check of a bad value.

## Is it worth releasing?

The owner agreed to this rule on 2026-12-27, after the baseline was published and before `keep` had any results. An earlier version
also accepted fewer generations as a benefit. That could have been met by learning recall faster, which today's memory already
solves in every run. `keep` counts as a clear benefit if, in the published table:

- on at least one counting level it solves at least 10 more of the 50 runs than today's memory, **and**
- on no level it solves more than 5 runs fewer, **and**
- on both recall levels its median number of generations is at most twice that of today's memory.

`changeKeepProbability` for the table is chosen with seeds 1 to 10 only, from 0.03, 0.1 and 0.3: the value that solves the most runs
over all levels. If several are best, it is 0.1 if that is one of them, and otherwise the lowest. It is fixed and committed before any
of the seeds 101 to 150 run with `keep`, and the results show all three. That table is made once and decides. The rows of today's
memory are measured again with the same code and must equal the published ones. If the result is not a clear benefit, the owner gets
the numbers and a recommendation not to release, and decides.

## Delivery

- **Pull request 1:** this document and the benchmark with variants 1 and 2. Its commits have types that don't cause a release.
- **Pull request 2:** `keep`, variant 3 and the results. One commit has the type `feat` and a `BREAKING CHANGE:` footer that
  names the two effects on code, so that merging releases 2.0.0. Check that the release job succeeds, as it is the first
  release from the recreated repository.
- Both are merged only when the owner says so, with a merge commit.

## Left to the builder

Class structure, names inside the packages, exact form of the smaller part of the fitness, how documents of several versions are
read internally, and how the list of `keep` values is stored in a brain.
