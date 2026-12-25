# Omnius Redesign Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A Java library that evolves neural networks with NEAT, for artificial-life simulations and for training game players.

**Architecture:** Immutable genomes, compiled brains and a `Neat` object with breeding tools form the core. `Speciation` and `Trainer` use only the public API of that core. The viewer and examples are separate modules.

**Tech Stack:** Java 25, Gradle 9.9.4 (Groovy DSL), Gson 2.15.0, JUnit 6.1.3, JMH 1.37 (plugin `me.champeau.jmh` 0.7.4), Swing, GitHub Actions, semantic-release 26.0.3.

**Spec:** `docs/superpowers/specs/2026-12-24-omnius-redesign-design.md`

## Global Constraints

- Group `lu.unreal`, root package `lu.unreal.omnius`, modules `omnius-core`, `omnius-viewer`, `omnius-examples`.
- Core's only runtime dependency is Gson, declared `implementation` and absent from every public signature.
- No static mutable state. No printing from core or viewer. No `Math.random`, unseeded `Random` or `SecureRandom`.
- Genomes are immutable; no operation changes an existing genome.
- Same seed, same result, with one thread or many. Never iterate a hash-ordered collection where the order can affect a result.
- No code is copied from the old omnius packages or from other projects.
- Public types and methods have Javadoc in plain language. `./gradlew build` passes without warnings from our code.
- Invalid arguments throw `IllegalArgumentException` naming the bad value.
- Follow the `newton-fractals` project for build conventions (read only, never modify it).
- Conventional Commits. Commits end with the attribution line given in the dispatch.

## Branches and pull requests

- Integration branch: `LordRaptor/Rewrite`. Each task has its own branch from it, named in the task, and one PR back into it, merged with a merge commit after a clean review and green CI. Never squash or rebase: the owner wants the full history, and semantic-release builds the changelog from it. The title given in a task is the PR title.
- Each commit is one coherent step that builds and passes its tests, with a message a changelog reader understands. "Commit" at the end of a task means the last such step, not one big commit. `feat` is for what library users can see. Review corrections to code that isn't in the integration branch yet are `refactor`, `test`, `build` or `docs`; `fix` is for bugs already merged there, so the changelog doesn't list bugs nobody could have met.
- The controller creates branches, pushes, opens and merges PRs. Implementers only commit.
- After the last task, one PR goes from `LordRaptor/Rewrite` to `master` with a merge commit, so semantic-release sees every feature. That creates 1.0.0.

## Review Focus

1. Breeding a genome with itself: gives a valid child, no exception (Task 4).
2. A scorer that throws or returns NaN for one genome while others run in parallel: the call fails with that cause, and the same `evolve` can be repeated with the outcome it would have had (Task 6).
3. Very small populations, 1 to 3: the size stays exact and nothing throws (Task 6).
4. A truncated or hand-edited save file: `SaveFormatException` with a useful message, never a `NullPointerException` or a broken object (Task 7).
5. Viewing a genome with no connections, only loops, or in a component of size zero: draws without exceptions (Task 8).

---

### Task 1: Project setup, CI and release

**Branch / title:** `build/project-setup`, `build: replace Maven with Gradle, CI and semantic-release`

**Files:**
- Delete: `pom.xml`, `src/`, `readme.md`
- Create: `settings.gradle`, `build.gradle`, `omnius-core/build.gradle`, `omnius-viewer/build.gradle`, `omnius-examples/build.gradle`, wrapper files, `.gitattributes`, `.gitignore`, `LICENSE` (Apache-2.0), `README.md`, `.releaserc.json`, `.github/workflows/build.yml`, `.github/release/package.json`, `.github/release/package-lock.json`

**Produces:** the three modules. Viewer has `api project(':omnius-core')`; examples depends on both.

- [ ] Copy the wrapper, `.gitattributes` (generic lines) and `.gitignore` from newton-fractals. Also ignore `.superpowers/`.
- [ ] Root `build.gradle`: same shape as newton-fractals (`appVersion` property defaulting to `1.0-SNAPSHOT`, toolchain 25, UTF-8, JUnit BOM 6.1.3). Core and viewer use `java-library` with `withSourcesJar()` and `withJavadocJar()`. Core has the JMH plugin and Gson 2.15.0. Jars are reproducible (`preserveFileTimestamps = false`, `reproducibleFileOrder = true`) and include `LICENSE` under `META-INF`.
- [ ] `build.yml`: triggers, permissions, concurrency and action versions as in newton-fractals. Job `build` on `ubuntu-latest` runs `./gradlew build` and uploads test reports on failure. Job `release` on `ubuntu-latest` needs `build`, runs only on push, has `contents: write`, and runs semantic-release the same way.
- [ ] `.releaserc.json`: branch `master`; `exec` with `"prepareCmd": "./gradlew assemble -PappVersion=${nextRelease.version}"`; GitHub assets `omnius-core/build/libs/*.jar` and `omnius-viewer/build/libs/*.jar`; the same comment and label settings as newton-fractals. Each asset pattern matches only this release's jars in a fresh checkout.
- [ ] `.github/release`: the same versions and lockfile as newton-fractals; the description says the library itself does not use Node.
- [ ] `README.md`: what Omnius is, that the first version is in progress, how to build, the licence, and the table of commit types and version bumps.
- [ ] Verify: `./gradlew build` succeeds, and `./gradlew assemble -PappVersion=9.8.7` gives `omnius-core-9.8.7.jar` plus sources and javadoc jars. An empty module must not break the Javadoc task.
- [ ] Commit.

---

### Task 2: Genomes and brains

**Branch / title:** `feat/genomes-and-brains`, `feat: add genomes and the brains built from them`

**Files:** in `omnius-core/src/main/java/lu/unreal/omnius/`: `genome/{Activation,NodeType,NodeGene,SplitOrigin,ConnectionGene,BrainKind,Genome}.java`, `brain/{Brain,FeedForwardBrain,RecurrentBrain}.java`. Matching tests.

**Produces:**

```java
enum Activation { STEEP_SIGMOID, TANH, RELU, IDENTITY, SINE, GAUSSIAN; double apply(double x) }
enum NodeType { INPUT, BIAS, OUTPUT, HIDDEN }
record SplitOrigin(int connection, int occurrence)              // occurrence starts at 0
record NodeGene(int id, NodeType type, Activation activation, SplitOrigin origin) // origin only for HIDDEN, else null
record ConnectionGene(int innovation, int source, int target, double weight, boolean enabled)
record BrainKind(boolean memory, int stepsPerTick)              // withoutMemory(), withMemory(), withMemory(int)
final class Genome {                                            // equals and hashCode by value
  static Genome of(BrainKind kind, List<NodeGene> nodes, List<ConnectionGene> connections)
  BrainKind brainKind(); int inputs(); int outputs();
  List<NodeGene> nodes();              // sorted by id
  List<ConnectionGene> connections();  // sorted by innovation
}
abstract class Brain {
  static Brain of(Genome genome)
  Genome genome();
  void tick(double[] inputs, double[] outputs);   // no allocation
  double[] tick(double... inputs);
  double[] nodeValues();               // a copy, in the order of genome().nodes()
  void reset();
}
```

- Ids: inputs `0..n-1`, bias `n`, outputs `n+1..n+m`, hidden above that. `Genome.of` checks all of this, plus unique ids and innovations, existing endpoints, no duplicate source/target pair, no connection into an input or bias, finite weights, and no loops when the kind has no memory (disabled connections count, so re-enabling is always safe).
- The package dependency goes from `brain` to `genome` only. There is therefore no `genome.newBrain()`; use `Brain.of(genome)`.
- STEEP_SIGMOID is `1/(1+e^(-4.9x))`; GAUSSIAN is `e^(-x²)`. Bias always has the value 1.
- Node values are limited to ±1e6. Disabled connections carry nothing. A node without incoming connections has the value `activation(0)`.
- Without memory: one pass in dependency order. With memory: values start at 0; inputs apply at once; each step computes all other nodes simultaneously from the previous values.

- [ ] Write failing tests, then implement. Required cases:
  - each activation at 0 and 1; hand-computed outputs for a direct network and one with a hidden node
  - `input → hidden9 → hidden5 → output` works (order follows dependencies, not ids); ids above 127 work
  - with memory: a signal through one hidden node reaches the output on the second tick, or on the first with `withMemory(2)`; a self-loop keeps a value after the input returns to 0; `reset()` clears it
  - an unconnected output gives `activation(0)`
  - a self-loop with weight 1000 and RELU for 1,000 ticks stays finite
  - wrong input or output length and NaN or infinite input throw, leaving the state unchanged
  - each validation rule of `Genome.of` rejects a bad genome
  - lists passed to `Genome.of` can be changed afterwards without affecting it; returned lists are unmodifiable
  - two brains of one genome don't share state
- [ ] `./gradlew build` passes. Commit.

---

### Task 3: Settings, innovation history and mutation

**Branch / title:** `feat/mutation`, `feat: create and mutate genomes with shared innovation numbers`

**Files:** `neat/{Settings,InitialConnections,SeededRandom,InnovationHistory,Mutation,Neat}.java` and tests. `InnovationHistory` and `Mutation` are package-private.

**Consumes:** Task 2.

**Produces:**

```java
final class Settings { static Builder builder(int inputs, int outputs, BrainKind kind); Builder toBuilder(); /* getter per setting */ }
enum InitialConnections { ALL, NONE }
final class SeededRandom implements RandomGenerator {
  SeededRandom(long seed);
  long[] state(); static SeededRandom fromState(long[] state);
  static SeededRandom derived(long seed, long... keys);          // independent, repeatable stream
}
final class Neat {
  static Neat create(Settings settings, long seed);
  Settings settings(); long seed(); SeededRandom random();
  Genome newGenome();
  Genome mutate(Genome parent);
}
```

| Setting | Default |
|---|---|
| `initialConnections` | ALL (every input and bias to every output, random weights) |
| `hiddenActivations` (new hidden nodes pick one at random) | `[STEEP_SIGMOID]` |
| `outputActivation` | STEEP_SIGMOID |
| `mutateWeightsProbability` / `replaceWeightProbability` | 0.8 / 0.1 (other weights are nudged) |
| `addNodeProbability` / `addConnectionProbability` | 0.03 / 0.05 |
| `removeConnectionProbability` / `changeActivationProbability` | 0 / 0 |
| `enableConnectionProbability` | 0.01, may be tuned in Task 6 |
| `weightNudge` (standard deviation) / `weightLimit` | 1.5 / 5, tuned in Task 6 (they were 0.5 / 8) |

- Probabilities must be within 0 to 1. `build()` returns an independent immutable object.
- `mutate` tries each kind of mutation independently with its probability.
- History: connection numbers by (source, target); hidden node ids by (split connection number, occurrence). It lives as long as its `Neat`.
- Add connection picks a random legal missing pair. If one exists it always succeeds; if none exists it does nothing. With memory, any source is legal, including outputs and the target itself. Without memory, outputs are not sources and loops are not allowed.
- Add node picks a random enabled connection, disables it, and adds two: weight 1 in, old weight out. The occurrence is the lowest one whose node is not in the genome.
- Remove connection picks any connection, then drops hidden nodes left without connections. Change activation picks a random hidden node and one of `hiddenActivations`.

- [ ] Write failing tests, then implement. Required cases:
  - the same split in two genomes gives the same node id and connection numbers, also after 1,000 other mutations; splits of different connections never share a node
  - split, re-enable, split again: two different hidden nodes
  - the parent is equal to a copy taken before mutation
  - with a new node, the output for RELU hidden nodes and positive input is unchanged from the unsplit network
  - 2 inputs and 3 outputs, connections NONE: adding connections and splitting never reuses an output id
  - without memory, 2,000 mutations with high structural rates never create a loop (`Genome.of` accepts each)
  - with memory, a self-loop eventually appears
  - weights never exceed `weightLimit`; removal leaves no orphaned hidden nodes
  - the same seed gives the same sequence of genomes; `fromState(state())` continues identically; different `derived` keys give different streams
  - every invalid setting is rejected with a message that names it
- [ ] `./gradlew build` passes. Commit.

---

### Task 4: Breeding, distance and foreign genomes

**Branch / title:** `feat/breeding`, `feat: breed genomes and measure how compatible they are`

**Files:** `neat/{Crossover,Dominance,Distance}.java`, changes to `Neat`, `Settings`, `InnovationHistory`, and tests.

**Produces (on `Neat`):**

```java
enum Dominance { FIRST, SECOND, NEITHER }
Genome crossover(Genome first, Genome second, Dominance dominance);   // no mutation
Genome breed(Genome first, Genome second);                            // NEITHER, then mutate
Genome breed(Genome first, Genome second, Dominance dominance);
double distance(Genome a, Genome b);
boolean compatible(Genome a, Genome b);                               // distance < threshold
void forgetExcept(Collection<Genome> living);
```

New settings: `keepDisabledProbability` 0.75, `excessCoefficient` 1, `disjointCoefficient` 1, `weightCoefficient` 0.4, `smallGenomeSize` 20, `compatibilityThreshold` 3.0.

- Crossover follows the spec. With NEITHER, each non-matching gene is inherited with probability 0.5. The child has all input, bias and output nodes, plus the hidden nodes its connections use. A node in both parents takes its activation from the dominant parent, or a random one with NEITHER. Without memory, a gene that would close a loop is skipped.
- Distance is `c1·E/N + c2·D/N + c3·W`. N is the larger connection count, or 1 if both are below `smallGenomeSize`. W includes disabled genes and is 0 without matching genes. Two genomes without connections have distance 0.
- `mutate`, `crossover`, `breed` and `distance` reject a genome whose input/output counts, brain kind, connection numbers or hidden node origins differ from this `Neat`'s history. A genome that fully agrees with the history is accepted, wherever it came from.
- `forgetExcept` keeps every entry used by the living genomes, including the origins of their hidden nodes, and never lowers the counters. The living genomes must still pass the check afterwards.

- [ ] Write failing tests, then implement. Required cases:
  - hand-computed distances: excess only, disjoint only, weights only, no matching genes, and sizes on both sides of 20
  - FIRST and SECOND give exactly the structure of the dominant parent; NEITHER over many seeds gives genes from both
  - a gene disabled in one parent is disabled in roughly 75% of 10,000 children (within 3 points)
  - neither parent changes; mutating a child changes no parent
  - breeding a genome with itself works; `distance(a, a)` is 0 and distance is symmetric
  - 5,000 random breedings without memory never fail or create loops
  - a foreign genome with conflicting numbers is rejected by all four operations, and `Brain.of` still runs it
  - after `forgetExcept`, living genomes breed as before, a forgotten one is rejected, and new numbers are higher than all earlier ones
- [ ] `./gradlew build` passes. Commit.

---

### Task 5: Species

**Branch / title:** `feat/species`, `feat: group genomes into species`

**Files:** `species/{Speciation,SpeciationSettings,Species}.java` and tests.

**Produces:**

```java
record SpeciationSettings(int targetSpecies, double thresholdStep, double minimumThreshold) // fixed(); towards(int target) uses 0.3 and 0.3
record Species(int id, Genome representative, int size)
final class Speciation {
  static Speciation create(Neat neat, SpeciationSettings settings);
  int[] assign(List<Genome> genomes);     // species id per position
  List<Species> species();                // living species, by id
  double threshold();
  boolean compatible(Genome a, Genome b); // uses threshold()
}
```

- A genome joins the first species, by id, whose representative is within the threshold; otherwise it founds one. Species left empty disappear, and ids are never reused. After assigning, each representative becomes a random current member, chosen with the `Neat`'s random generator.
- `targetSpecies` 0 means the threshold stays fixed. Otherwise, after each `assign`, it moves one step up if there are too many species and one step down if too few, never below the minimum.

- [ ] Write failing tests, then implement. Required cases: similar genomes together and different ones apart; ids kept across calls; the same genome instance listed twice; an empty list; the threshold moving both ways and stopping at the minimum; `Neat.compatible` unaffected by it; same seed, same ids.
- [ ] `./gradlew build` passes. Commit.

---

### Task 6: Trainer

**Branch / title:** `feat/trainer`, `feat: train populations generation by generation`

**Files:** `training/{Trainer,TrainerSettings,Scorer,GroupScorer,Selection,Selections,GenerationReport,SpeciesReport}.java` and tests, including `XorTest`.

**Produces:**

```java
interface Scorer { double score(Genome genome, RandomGenerator random); }
interface GroupScorer { double[] score(List<Genome> genomes, RandomGenerator random); }
interface Selection { int select(double[] scores, RandomGenerator random); }  // scores sorted best first; returns an index
final class Selections { static Selection topShare(double share); static Selection tournament(int size); static Selection proportional(); }
record SpeciesReport(int id, int size, double bestScore, double averageScore, int generationsWithoutImprovement)
record GenerationReport(int generation, List<Genome> genomes, List<Double> scores, List<SpeciesReport> species,
                        Genome best, double bestScore, double averageScore)
final class Trainer {
  static Trainer create(Neat neat, TrainerSettings settings);
  GenerationReport evolve(Scorer scorer);
  GenerationReport evolveTogether(GroupScorer scorer);
  Neat neat(); int generation(); List<Genome> genomes();   // the generation to be scored next
  Genome best(); double bestScore();                       // best ever; IllegalStateException before the first evolve
}
```

`TrainerSettings` has a validating builder: `populationSize` 150, `selection` topShare(0.2), `parallel` true, `eliteMinimumSpeciesSize` 6, `mutationOnlyShare` 0.25, `interspeciesProbability` 0.001, `speciesStagnationLimit` 15 and `populationStagnationLimit` 20 (0 turns either off), `speciation` SpeciationSettings.fixed().

- `best` and `bestScore` in a report are of that generation; `Trainer.best()` is the best ever.
- Generations count from 0. The random generator for a genome is `SeededRandom.derived(neat.seed(), generation, position)`.
- All scores are gathered and checked before anything changes. A failing scorer's exception reaches the caller, as itself or as the cause.
- Offspring: subtract the population's lowest score from every score; a species' share is the average of its members' results; if every share is 0, all species get equal shares. Round with largest remainders, ties by species id, so the total is exact.
- Stagnation uses raw scores. A species that reached its limit gets no offspring, unless it produced the best score ever. When the population reaches its limit, only the two species with the best current scores get offspring, and that counter restarts.
- The parent with the higher raw score dominates; equal scores mean NEITHER.
- `proportional()` handles negative and all-equal scores.

- [ ] Write failing tests, then implement. Required cases:
  - XOR without memory: solved (all four outputs on the correct side of 0.5) for seeds 1 to 10 within 150 generations. Tune only the settings marked as tunable and the selection share, and report the generations needed per seed
  - identical reports for parallel and sequential scoring over 20 generations, with a scorer that uses its random generator
  - all-zero, all-equal and all-negative scores; population sizes 1, 2 and 3 for 30 generations; every next generation has the exact size
  - a throwing scorer, NaN, infinity and a wrong-length group result fail; repeating the call afterwards matches a run that never failed
  - stagnation counts from the best score ever, not from the previous generation; the species with the best score survives; limit 0 turns it off
  - the champion of a species with 6 members is in the next generation unchanged
  - each selection: distribution over many draws, and one candidate
  - `evolveTogether` gets the whole population in the order of `genomes()`
- [ ] `./gradlew build` passes. Commit.

---

### Task 7: Saving and resuming

**Branch / title:** `feat/saving`, `feat: save and resume runs`

**Files:** `save/SaveFormatException.java` (public, unchecked), a small internal JSON helper, additions to the classes below, tests, and fixtures in `omnius-core/src/test/resources/lu/unreal/omnius/saved/v1/`.

**Produces:**

```java
String Genome.toJson();      static Genome Genome.fromJson(String json);
String Neat.toJson();        static Neat Neat.fromJson(String json);
String Brain.stateToJson();  static Brain Brain.of(Genome genome, String stateJson);
String Speciation.toJson();  static Speciation Speciation.fromJson(Neat neat, String json);
String Trainer.toJson();     static Trainer Trainer.fromJson(String json);
                             static Trainer Trainer.fromJson(String json, Selection selection);
```

- Every document is a JSON object with `"format"` (`omnius-genome`, `omnius-neat`, `omnius-brain`, `omnius-speciation`, `omnius-trainer`) and `"version": 1`, so it can be embedded in another JSON file. 64-bit integers are written as strings, because many JSON tools round them.
- A trainer document contains its `Neat`, settings, population, species with their stagnation counters, best genome and score, and generation. Built-in selections are saved. A custom one is marked, and loading it without a `Selection` fails with a message that says what to do.
- Any missing or mistyped field, wrong format, unknown version or value the constructors reject gives a `SaveFormatException` that names the document and the problem.

- [ ] Write failing tests, then implement. Required cases:
  - round trip of each type, with exact doubles
  - trainer: 10 generations straight equals 5, save, load, 5 more, comparing every report
  - simulation style: `Neat`, genomes, brains with memory and `Speciation` saved mid-run and continued identically
  - a history after `forgetExcept` keeps its counters
  - cutting each fixture at every tenth of its length, removing each top-level field, and replacing each top-level value with a string or null: always `SaveFormatException`
  - an unknown version, and the wrong kind of document
  - committed v1 fixtures load and give known results
- [ ] `./gradlew build` passes. Commit.

---

### Task 8: Network viewer

**Branch / title:** `feat/viewer`, `feat: add a viewer for evolved networks`

**Files:** `omnius-viewer/src/main/java/lu/unreal/omnius/viewer/{GenomeView,GenomeLayout,GenomeWindow}.java` and tests.

**Produces:**

```java
final class GenomeView extends JComponent {
  void showGenome(Genome genome);             // clears node values
  void showBrain(Brain brain);                // called by the thread that ticks the brain; copies its values
  void setInputLabels(List<String> labels); void setOutputLabels(List<String> labels);
  void setShowDisabled(boolean show);         // default true
}
final class GenomeWindow { static GenomeWindow open(String title); GenomeView view(); void close(); }
```

- Layout and appearance follow the spec's viewer section. `showGenome`, `showBrain` and the setters are safe from any thread. The layout is only recalculated when the genome changes. Hovering a node shows its id, type, activation and value.
- Positive and negative must be distinguishable for colour-blind users, for example blue and orange.

- [ ] Write failing tests, then implement. Tests draw into a `BufferedImage`, so they run headless: inputs are left of hidden nodes and outputs on the right; no two nodes overlap at 800×600 with 10 inputs, 20 hidden and 5 outputs; no connections, only loops, a size of zero and 300 nodes don't throw; changing the brain after `showBrain` doesn't change the drawn image; wrong label counts are rejected.
- [ ] Save screenshots of a small and a medium network, one with memory and live values, to `docs/images/`. Look at them and fix what is hard to read.
- [ ] `./gradlew build` passes. Commit.

---

### Task 9: Examples

**Branch / title:** `feat/examples`, `feat: add XOR and survival world examples`

**Files:** `omnius-examples/src/main/java/lu/unreal/omnius/examples/xor/Xor.java`, `.../survival/{World,Creature,WorldSettings,WorldSave,SurvivalStatistics,SurvivalMain,SurvivalWindow}.java`, and tests.

- `Xor` trains, prints progress, and opens the result in the viewer unless `--headless` is given.
- The world follows the spec and uses only public API. `World` has no Swing code: `World(WorldSettings, long seed)`, `tick()`, `creatures()`, `statistics()`, `toJson()`, `fromJson(String)`. Creatures choose mates with `Neat.compatible`, and split alone when no mate is near. All randomness comes from the `Neat`'s generator or a saved `SeededRandom`. Call `forgetExcept` now and then.
- `SurvivalWindow` draws the grid, with pause and speed controls. Clicking a creature shows its live brain. The world ticks on one thread, and painting uses snapshots.
- Gradle tasks: `:omnius-examples:runXor` and `:omnius-examples:runSurvival`, with `--headless`, `--seed`, `--ticks`, `--save` and `--load` through `--args`.

- [ ] Write failing tests, then implement. Required cases, with fixed seeds and under 60 seconds in total:
  - the population sustains itself without random newcomers during the second half of the run, for 3 seeds
  - evolved creatures gather at least 1.5 times as much food as random ones, measured by placing each group in the same fresh worlds with breeding turned off
  - same seed, same statistics; save, load and continue equals never stopping
- [ ] If the public API turns out to be awkward or insufficient, report it instead of working around it.
- [ ] Save a screenshot of the survival window to `docs/images/`. `./gradlew build` passes. Commit.

---

### Task 10: Benchmark and documentation

**Branch / title:** `docs/readme-and-benchmark`, `docs: add usage guide and benchmark results`

**Files:** `omnius-core/src/jmh/java/lu/unreal/omnius/brain/BrainBenchmark.java`, `docs/benchmarks/brains.md`, `README.md`.

- [ ] Benchmark ticking 10,000 brains of about 20 nodes and 50 connections, both kinds, on one thread, with the GC profiler. Target: under 16 ms and no allocation per tick. If missed, profile and improve `Brain`, keeping all tests green. Record the machine, JDK and results.
- [ ] README: a short example of each use, choosing brains with or without memory, saving, the viewer with a screenshot, running the examples, using Omnius through `includeBuild '../omnius'` with `implementation 'lu.unreal:omnius-core'`, the Gson note for direct jar users, the guarantee and limits of repeatable runs, and the foreign-genome rule. Remove the "in progress" note.
- [ ] Check the README's Java examples by compiling them in a test, and `includeBuild` with a throwaway project in the scratchpad directory.
- [ ] `./gradlew build` passes. Commit.
