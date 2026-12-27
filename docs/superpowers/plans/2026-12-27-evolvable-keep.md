# Evolvable `keep` Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Every node of a brain with memory can evolve how slowly it forgets, and the memory benchmark shows whether that helps.

**Architecture:** `keep` is a fifth component of `NodeGene`. `RecurrentBrain` blends old and new values with it, a new last step of `Mutation` changes it, and it is saved only where it is used. Task 3 measures the benefit. If the spec's rule is not met, stop there.

**Tech Stack:** Java 25, Gradle, JUnit 5, JMH. No new dependencies.

**Spec:** `docs/superpowers/specs/2026-12-26-evolvable-memory-design.md`, "Part 2" and "Is it worth releasing?".

## Global Constraints

- With every `keep` 0 and the new settings at their defaults, the same seed gives exactly the results of 1.3.0 and saved text is byte for byte the same: same random draws in the same order, same arithmetic.
- Every file saved by 1.0.0 to 1.3.0 loads and continues the same. Existing files under `omnius-core/src/test/resources` never change; add new ones.
- Code written for 1.3.0 keeps compiling, except record patterns on `NodeGene`. `NodeGene.toString` may change. Nothing else breaks.
- Genomes are immutable. Ticks allocate nothing. Public API has Javadoc. Bad values give an `IllegalArgumentException` that names the value.
- Don't change the settings or behaviour of the XOR and survival examples, or the tasks and shared settings of the memory benchmark.
- Seeds 101 to 150 of the memory benchmark are used only once, in task 3.
- Commit types: `test:`, `docs:`, `refactor:`, `build:` and, for tasks 1 and 2, `feat:`. Only the commit of task 4 that says so has a `BREAKING CHANGE:` footer.
- Commit messages end with a `Co-Authored-By:` line naming the Claude model that did the work, `<noreply@anthropic.com>`. Don't push.
- Comments and documents in simple, plain language, in the style around them.

## Review Focus

- `keep` of NaN, below 0, 1 or more, in code and in a damaged file: rejected with the value named. (Task 1)
- A version 1 genome file that has a field `keep`: ignored, as 1.3.0 did. (Task 1)
- A node with `keep` next to one without, and several steps per tick: each follows its own rule, from the values of the step before. (Task 1)
- A genome with `keep` in a `Neat` with the probability 0, or above `keepLimit`: accepted, inherited, saved, and unchanged. (Task 2)
- A version 3 Neat file that lacks `randomInitialConnections` or one of the new settings: rejected, instead of guessed. (Task 2)

---

### Task 1: `keep` in nodes, brains and genome files

**Files:**
- Modify: `omnius-core/src/main/java/lu/unreal/omnius/genome/NodeGene.java`, `genome/Genome.java`, `brain/RecurrentBrain.java`
- Test: the tests of these classes, `save/DamagedFilesTest.java`, `genome/GenomeSavingTest.java`; create `saved/v2/genome.json`

**Interfaces:**
- Produces: `record NodeGene(int id, NodeType type, Activation activation, SplitOrigin origin, double keep)`; the constructor `NodeGene(int, NodeType, Activation, SplitOrigin)` with `keep` 0; `NodeGene withKeep(double keep)` and `NodeGene withActivation(Activation activation)`, public, which preserve everything else. Genome format version 2.

- [ ] **Step 1: Write the failing tests.**
  - `NodeGene`: four parameters give `keep` 0; -0.0 becomes 0.0 (compare bits); NaN, -0.1, 1.0 and infinity are rejected with the value in the message; an input or bias with 0.5 is rejected; the two `with` methods.
  - `Genome.of`: a node with `keep` 0.5 in a genome without memory is rejected, naming the node and the value. Two genomes that differ only in `keep` are not equal.
  - `RecurrentBrain`, output with `keep` 0.75, `IDENTITY`, weight 1, input 1: outputs 0.25, 0.4375, 0.578125 exactly. With 3 steps per tick, one tick gives 0.578125. In one brain with an output with `keep` and one without, the second equals that of a brain without any `keep`. After 1000 random ticks, every value lies between the smallest and the largest that its activation gave. A value held at 1e6 with `keep` 0.99 never passes 1e6, and the state loads again. No allocation in ticks with `keep`, in the way of `BrainTest.ticksWithoutAllocating`.
  - An old -0.0: a node with `keep` 0 whose activation gives -0.0 has the value -0.0 (bits), also if another node has a `keep`.
  - Saving: a genome without `keep` is version 1 with the same text as today; with `keep` it is version 2 and the field stands after `activation`, only at nodes where it isn't 0; it loads as an equal genome; in a version 1 document the field means nothing, even if invalid; in version 2 the value 1.0 gives a `SaveFormatException`; version 3 is unknown.
- [ ] **Step 2: Run** `./gradlew :omnius-core:test`. Expected: compilation fails.
- [ ] **Step 3: Implement.** In a step: `keep == 0` takes `compute(node)` untouched. Otherwise `keep * old + (1 - keep) * computed`, limited to between `old` and `computed`. A brain in which every `keep` is 0 runs the loop of today without a check per node.
- [ ] **Step 4: Run** `./gradlew build`. Expected: BUILD SUCCESSFUL, without changing any expectation in existing tests except "version 2 is unknown" for genomes.
- [ ] **Step 5: Commit** `feat: let nodes with memory forget slowly`.

### Task 2: Evolution, settings and Neat files

**Files:**
- Modify: `neat/Settings.java`, `neat/Mutation.java`, `neat/Crossover.java`, `neat/Neat.java` (format version), `docs/save-format.md`
- Test: their tests, `save/DamagedFilesTest.java`; create `save/KeepTest.java`, `saved/v1.3.0/*.json`, `saved/v3/trainer.json`

**Interfaces:**
- Consumes: task 1.
- Produces: `Settings.changeKeepProbability()` (default 0), `Settings.keepLimit()` (default 0.99), and builder setters of the same names. Neat format version 3.

- [ ] **Step 1: Record what 1.3.0 does,** before changing code. Download the jar with `gh release download v1.3.0` into a new directory outside the repository, and check that its SHA-256 equals that of `omnius-core-1.3.0.jar` on the release. A small program outside the repository, compiled against that jar only, writes trainer documents after 6 generations: with memory and default mutation rates raised as in `StartingConnectionsTest`; with memory and every score equal, so that parents tie; with `randomInitialConnections(2)`. And the node values of a grown brain with memory after 50 ticks. As in the existing files, use only `RELU` and `IDENTITY`, so that Windows and Linux agree. Put them in `saved/v1.3.0/`. The settings and the scoring stand in `KeepTest` in the same form.
- [ ] **Step 2: Write the failing tests.**
  - `KeepTest`: the current code reproduces each file of step 1 exactly. Every trainer, neat, genome and speciation file in `v1`, `v1.2.0`, `v1.3.0` and `v2` is loaded and saved again without a changed byte. A trainer with `keep` saved after 3 generations continues exactly as one that never stopped, and equals `saved/v3/trainer.json`.
  - Settings: defaults; checks (`changeKeepProbability` in 0..1, `keepLimit` in [0, 1), a probability above 0 without memory rejected); `toBuilder`; version 1, 2 or 3 as needed, where `keepLimit` 0.5 alone gives 3; version 3 always contains `randomInitialConnections`; each of the three fields missing in version 3 is rejected; the new fields mean nothing in versions 1 and 2.
  - Mutation with probability 1 and all others 0, over 10,000 mutations of one genome: only `keep` of one hidden or output node changes at a time; every value is in [0, `keepLimit`]; from 0, the share of new values below 0.9 is within 0.5 ± 0.03 for the limit 0.99; a chain of mutations returns to exactly 0 at times; with `keepLimit` 0 everything stays 0; a `keep` above the limit is unchanged until its node mutates, then within the limit. Changing an activation preserves `keep`.
  - Crossover: with a dominant parent the node comes whole from it; between equal parents whose nodes differ only in `keep`, both values occur among 100 children, always together with the activation of that parent.
- [ ] **Step 3: Implement.** Mutation is the last step, `if (settings.changeKeepProbability() > 0 && happens(...))`. Pick one hidden or output node evenly. With `longest = 1 / (1 - keepLimit)`:
  - if `keep` is 0, or else `happens(0.1)`: `t = exp(nextDouble() * log(longest))`
  - otherwise: `t = 1 / (1 - keep) * exp(0.5 * nextGaussian())`, limited to 1..longest
  - `keep = min(keepLimit, 1 - 1 / t)`, and 0 for `t` of 1

  `Settings.formatVersion()` returns the highest version that a value needs. Keep the `>= 2` checks. In `Crossover`, the coin is tossed if activation or `keep` differ. Describe both new versions in `docs/save-format.md`, "since 2.0.0".
- [ ] **Step 4: Run** `./gradlew build`. Expected: BUILD SUCCESSFUL, without changing any expectation in existing tests except "version 3 is unknown" for a Neat.
- [ ] **Step 5: Commit** `feat: evolve how slowly nodes forget`, the recorded files included.

### Task 3: Does it help?

**Files:**
- Modify: `omnius-examples/.../memory/Variant.java`, its tests, `README.md` (options of `runMemory`), `docs/benchmarks/memory.md`

**Interfaces:**
- Consumes: task 2. Produces: `Variant.KEEP("memory with keep", ...)`, option name `keep`.

- [ ] **Step 1: Add the variant,** test first: the settings of `MEMORY` plus `changeKeepProbability`, and the row counts of the table. Commit `test: measure memory with keep`.
- [ ] **Step 2: Choose the probability.** For 0.03, 0.1 and 0.3 in the one constant: `./gradlew :omnius-examples:runMemory --args="--variant keep --seed 1 --runs 10"`. Pick by the spec's rule, note all tables, and commit the value.
- [ ] **Step 3: Measure once,** in the background, on a clean tree: `./gradlew :omnius-examples:runMemory --args="--variant memory --seed 101 --runs 50"`, then the same with `--variant keep`. The rows of `memory` must equal the published ones; if not, stop and report before running `keep`.
- [ ] **Step 4: Update `docs/benchmarks/memory.md`:** the new rows, the choice of the probability with its tables, the rule and whether each part of it is met, commit, duration. The old rows stay. State only what the numbers show.
- [ ] **Step 5: Run** `./gradlew build`, then **commit** `docs: compare memory with and without keep`.
- [ ] **Step 6: Decide.** If a part of the rule is not met, task 4 is not done, and the owner decides.

### Task 4: Make it ready to release

**Files:**
- Modify: `GenomePainter.java` (find it; both viewers use it), viewer tests, `README.md`, `omnius-core/src/jmh/.../BrainBenchmark.java`, `docs/benchmarks/brains.md`

- [ ] **Step 1: Viewers,** test first: the description of a node has a line for `keep` with up to three decimals, only if it isn't 0. The existing exact lines stay.
- [ ] **Step 2: README,** in "With or without memory": what `keep` does, that it is off by default, when to turn it on according to the measured results, and a short example that `ReadmeTest` runs.
- [ ] **Step 3: Speed.** Add `with memory and keep` to `BrainBenchmark`. On an idle computer, measure `with memory` on `master` and on this branch, then the new kind. Without `keep`, the difference must lie within the measured uncertainty. Otherwise find out why before going on. Update `brains.md`.
- [ ] **Step 4: Check by hand with the 1.3.0 jar,** outside the repository: it rejects a genome of version 2 and a Neat of version 3 with its message about an unknown version; a program compiled against it that creates, reads and compares nodes runs with the new jar. Report commands and output.
- [ ] **Step 5: Run** `./gradlew build`. Expected: BUILD SUCCESSFUL.
- [ ] **Step 6: Commit** the viewer and README parts as `feat: show and explain how slowly nodes forget`, with this footer:

```
BREAKING CHANGE: NodeGene has a fifth component, keep. Record patterns on NodeGene need it, and its toString shows it. The constructor with four parameters still works.
```
