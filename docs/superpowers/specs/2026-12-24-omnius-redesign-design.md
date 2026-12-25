# Omnius redesign

Status: approved by the owner on 2026-12-24.

Items marked **(call)** were settled by Claude, not by the owner. Everything else was decided or agreed in conversation.

## Intent

Omnius is a Java library that evolves neural networks with NEAT (NeuroEvolution of Augmenting Topologies: networks start small, and evolution adds nodes and connections). The owner wants to use it in self-written games and simulations to evolve AI players and creatures. Earlier attempts were never finished. This is a fresh start.

It serves two uses equally:

1. **Artificial life.** Creatures eat, breed and die at any moment. There is no score. The simulation decides who breeds and when. The owner's first real project is one of these; it isn't designed yet.
2. **Training.** A population of networks plays a game, each gets a score, and the next generation is bred from the best.

## Goals

- Both uses work through a small, documented public API.
- The training tools (selection, species, breeding, mutation) also work on their own.
- Networks can have memory: loops whose state lasts between ticks.
- Runs are repeatable from a seed, and can be saved and resumed without changing the outcome.
- An optional viewer shows an evolved network.
- The project builds with Gradle and Java 25, has CI, and releases through semantic-release.

## Non-goals for the first version

- Continuous score-based replacement (rtNEAT), learning within a lifetime, HyperNEAT, novelty search, GPU support. The design shouldn't block them.
- A live registry of all creatures, family trees, or species tracking that needs births and deaths reported.
- Publishing to Maven Central, GitHub Packages or any other registry.
- Designing the artificial-life simulation itself.
- Compatibility with the old code or its files.

## Anti-goals

- The library takes over the consumer's main loop.
- A simulation has to invent scores or generations to use it.
- A game has to carry the viewer or Swing code when it only wants the core.

## Approaches considered

| | Idea | Trade-off |
|---|---|---|
| **A. Toolkit with a trainer on top (picked)** | Small independent pieces; the trainer uses only their public API | The simulation does its own bookkeeping |
| B. Central population object | The library holds every living individual | Creatures exist in two places that must stay in sync |
| C. General evolution framework | NEAT is one plug-in | More abstract and more work, for unrequested flexibility |

The owner picked A: the world stays in charge of its creatures, and neither use pays for the other. An optional tracking helper can be added later.

For distribution, the owner chose GitHub releases plus building from source, over Maven Central and GitHub Packages.

## Project layout

Gradle modules **(call)**. The `omnius-` prefix matters: `newton-fractals` already has a module that resolves to `lu.unreal:core`, and Gradle matches source builds by group and module name.

| Module | Contents | Released |
|---|---|---|
| `omnius-core` | Genomes, brains, evolution tools, trainer, saving. No UI | yes |
| `omnius-viewer` | Swing component; depends on core | yes |
| `omnius-examples` | XOR and the survival world | no |

- Root package `lu.unreal.omnius`, group `lu.unreal`.
- The only runtime dependency of core is Gson, for saving. It is not visible in the public API **(call)**.
- The old sources and `pom.xml` are deleted; git history keeps them. No code is copied from the old packages or from other projects.

## Core concepts

Names are suggestions. The behaviour is what matters.

```java
Neat neat = Neat.create(settings, seed);

// Artificial life
Genome first = neat.newGenome();
Genome child = neat.breed(mother, father);   // crossover, then mutation
Genome clone = neat.mutate(parent);          // splitting, no mate
boolean canMate = neat.compatible(a, b);
Brain brain = Brain.of(child);
brain.tick(senses, actions);

// Training
Trainer trainer = Trainer.create(neat, trainerSettings);
GenerationReport report = trainer.evolve((genome, random) -> play(genome, random));
Genome best = trainer.best();
```

### Settings

Immutable, created through a builder, validated when built with messages that name the bad setting. Everything has a default except three things: the number of inputs, the number of outputs, and whether brains have memory. The last has no default because the two uses need different answers **(call)**. Defaults follow the 2002 NEAT paper where it gives a value.

### Neat

Holds the settings, the random generator and the innovation history. It has no static state, so several can coexist. It isn't thread-safe: breeding happens on one thread at a time **(call)**.

### Genome

- Immutable. Breeding and mutation always return a new genome and never affect a living parent.
- Contains node genes (input, bias, hidden, output; hidden and output nodes have an activation function) and connection genes (innovation number, source, target, weight, enabled).
- Bias is one always-on input node added by the library, as in the original NEAT **(call)**. Consumers never supply its value.
- All input, bias and output nodes are always present, connected or not.
- New genomes start with every input and the bias connected to every output, with random weights. A setting starts them unconnected instead, for creatures with many senses **(call)**.

### Innovation history

- Gives the same structural change the same number, whichever genome it happens in and whenever. It is never reset, because a living world has no generations. Stanley's NEAT FAQ says this is fine.
- A connection is identified by its source and target nodes. A new hidden node is identified by the connection it splits. If a genome already contains that node, a further split of the same connection gets the next occurrence of it, so a genome never holds duplicate nodes.
- `neat.forgetExcept(livingGenomes)` drops entries that no living genome uses, for very long simulations. Numbers are never reused **(call)**.
- Any genome can run on its own, anywhere. Breeding, mutating or comparing needs genomes that match this `Neat`'s history; others are rejected with a clear exception instead of silently mixing unrelated genes. This covers genomes from another `Neat` and ones already forgotten **(call)**.
- To make that check reliable, each hidden node gene records which connection it split. Importing foreign genomes can then be added later without changing the save format.

### Mutation

Weights, add connection, add node, re-enable connection, remove connection, change activation. Each has a probability.

- Paper values: 80% of genomes have weights mutated (per weight: 90% nudged, 10% replaced); add node 0.03; add connection 0.05.
- Removing connections and changing activations default to 0, so the default is classic NEAT. Removal also drops hidden nodes that no longer lead to another node, with the connections into them, repeatedly until none is left. This never changes the outputs. Disabled connections count as connections.
- Splitting a connection disables it. The new incoming weight is 1 and the outgoing weight is the old one.
- Weights stay within a configurable limit.
- Nudge size, weight limit and the re-enable rate are not in the paper. The builder tunes the defaults on XOR.

### Crossover

- Genes match by innovation number. Matching genes come from either parent at random. The rest come from the dominant parent.
- The caller says which parent dominates: first, second or neither. `breed(a, b)` means neither, and each non-matching gene is then inherited at random. No score is needed.
- A gene disabled in either parent has a 75% chance of being disabled in the child; otherwise it is enabled.
- In networks without memory, an inherited gene that would create a loop is skipped.

### Distance and species

- `distance(a, b)` uses the paper's formula and coefficients (1, 1, 0.4), dividing by the larger genome's gene count, or by 1 if both have fewer than 20 genes. With no matching genes the weight term is 0.
- `compatible(a, b)` compares the distance to the threshold in the settings (default 3.0). That threshold never changes during a run.
- `Speciation` groups any list of genomes, optionally continuing from earlier species so that they keep their identity. A simulation can call it on its living creatures whenever it likes; the trainer uses the same code.
- A `Speciation` object holds its species and current threshold, and can be saved. It has its own `compatible` check that follows its current threshold, for simulations that want mating and species to agree **(call)**.
- Optionally, the threshold adjusts itself towards a target number of species. Off by default.

### Brain

- Compiled once from a genome into flat arrays. A tick allocates no memory.
- Two kinds, chosen in the settings:
  - **Without memory:** no loops. A tick carries inputs all the way to the outputs, evaluated in dependency order.
  - **With memory:** any connection is allowed, including a node to itself. Each step uses the values from the step before, so a signal moves one connection per step. Steps per tick is a setting, default 1 **(call)**.
- Each brain owns its state. `reset()` clears it. Different brains can tick on different threads; one brain can't.
- Finite inputs always give finite outputs: node values are limited to a large fixed range. Non-finite inputs or wrong array lengths throw an exception **(call)**.
- Built-in activations: the paper's steep sigmoid (default), tanh, ReLU, identity, sine, Gaussian. Outputs can use a different one from hidden nodes, for example tanh for actions between -1 and 1. Custom activations are left out because they can't be saved **(call)**.

## Trainer

- The caller drives it one generation at a time. `evolve` scores the current generation, updates species and statistics, then breeds the next one.
- Two ways to score: one genome at a time, run in parallel by default, or the whole generation at once for games where players share a world.
- Per-genome scoring passes a random generator derived from the seed, generation and position, so results don't depend on thread timing.
- Higher is better. Negative and all-equal scores work. NaN or infinite scores, and exceptions in scoring, fail the call and leave the trainer as it was before.
- `best()` is the best genome ever scored. The report has scores, species sizes, and the best and average score. The library never prints.
- Each generation: scores are shared within species, species get offspring in proportion, and the total always equals the population size exactly.
- Paper defaults: population 150; the best of each species with more than 5 members survives unchanged; 25% of offspring come from mutation alone; interspecies mating 0.001; a species without improvement for 15 generations stops breeding, unless it holds the best genome; after 20 generations without overall improvement only the top two species breed. Improvement means beating the best raw score so far. Both limits can be turned off.
- Parent selection is replaceable. Built in: top share of the species (default), tournament, and score-proportional.

## Saving and resuming

- `Neat`, `Genome`, `Brain` state, `Speciation` and `Trainer` can each be written as JSON and read back. A simulation puts these inside its own save file.
- `Neat` includes settings, random generator state and innovation history. A trainer save also includes its `Neat`, population, species, best genome and counters.
- Trainers are saved between generations, not in the middle of scoring.
- The random generator's state can be saved, and the class is public so that a simulation can use it for its own randomness **(call)**.
- A custom selection strategy is code, so the caller supplies it again when loading.
- **The guarantee:** saving, loading and continuing gives exactly the same result as never stopping, given the same library version, JDK and machine, and deterministic consumer code.
- Every document has a format version. Unknown versions and damaged or inconsistent data give a clear exception. From 1.0.0 on, dropping support for an old format is a breaking change **(call)**.

## Viewer

A Swing component to embed in a game or open in its own window.

```
 food left  (o)───────────\
                           (o)━━━━(o) turn
 food right (o)━━━━━━━━━━━/       /
 energy     (o)- - - - - - - - (o) move
 bias       (o)───────────────/
```

- Inputs left, outputs right, hidden nodes between, loops visible.
- Line thickness shows strength, colour shows sign, and disabled connections are dashed and can be hidden.
- Inputs and outputs can be labelled.
- Given a running brain, nodes show their current values. The simulation thread hands over a snapshot, so the viewer never reads a brain while it is ticking.
- The exact look is the builder's; the owner reviews screenshots.

## Examples

- **XOR:** the standard check that NEAT works and grows structure.
- **Survival world:** a small grid with food. Creatures sense nearby food and their own energy, move, eat, breed when they have enough energy, and die without it. No scores. Larger brains cost slightly more energy, which limits growth. If too few remain, new random creatures are added. It runs headless with a seed, and can save and resume. It can also run in a simple window that draws the grid, with pause and speed controls; clicking a creature shows its live brain in the viewer **(call)**.

The survival world may use only the public API. If it needs more, the API is wrong.

## Build, CI and releases

Follow the `newton-fractals` project, which has all of this working:

- Its Gradle wrapper (9.9.4), Groovy DSL, Java 25 toolchain, JUnit 6.1.3, `.gitattributes`, JMH plugin for benchmarks, and `-PappVersion` for the release number.
- Released modules use `java-library` and also produce source and Javadoc jars.
- `.github/workflows/build.yml` builds and tests on pull requests and pushes to `master`, on Ubuntu **(call)**. A release job follows on pushes to `master`.
- semantic-release tooling lives in `.github/release`. Versions come from Conventional Commits and exist only as tags. Releases carry the core and viewer jars.
- Other projects use omnius from source with `includeBuild '../omnius'` and a dependency on `lu.unreal:omnius-core`. The README shows this. It also says that anyone using the downloaded core jar directly must add Gson themselves.
- Apache-2.0 `LICENSE`, and a README with a short example of each use and the table of commit types.

The rewrite stays on the branch `LordRaptor/Rewrite` until the first version is usable. Merging it to `master` creates release 1.0.0.

The repository is private today. **Making it public is a separate step that needs the owner's explicit go-ahead at that time**, because it also publishes the old history.

## How we know it works

- XOR is solved for a fixed set of seeds within 150 generations.
- In the survival world, for fixed seeds, the population sustains itself without new random creatures, and evolved creatures gather clearly more food than random ones.
- Same seed, same result: with one thread or many, and with a save and load in the middle, for both uses.
- 10,000 brains of about 20 nodes and 50 connections tick in under 16 ms on one core of the owner's machine, measured with JMH **(call)**. This is a target to report on, not a CI check.
- Each bug found in the old projects has a test:
  - changing a child never changes its parent
  - the same mutation in two genomes gets the same number; unrelated ones never share a node
  - node ids above 127 work
  - splitting a connection that leads to a hidden node still carries the signal
  - unconnected outputs work
  - zero, negative and equal scores work
  - species stagnation compares with the best score ever
  - genomes without matching genes have a finite distance
  - saved files contain everything needed to load them

## Left to the builder

Class and package names, file structure, the random generator algorithm, array layouts, the JSON layout, the values the paper doesn't give, viewer drawing details, and the numbers in the survival world.
