# Custom mutation and crossover, and averaged weights: design

Status: approved on 2026-12-28, including the release as 2.5.0. Parts marked *(call)* were decided by the author of this document, not
by the project owner.

## What and why

Omnius should be customizable: callers can already write their own `Selection`, but not their own crossover or mutation. In addition,
the standard crossover should be able to average the weights of the parents, as the original NEAT can.

## Goals

- Own strategies work for `neat.mutate`, `neat.crossover`, `neat.breed` and the trainer alike, so for artificial life and training.
- An own mutation can change the structure too, and can't create a genome that doesn't match the `Neat`.
- Without the new features, the same seed gives exactly the results of 2.4.0, and documents stay byte-identical.

## Not part of this

- A `Selection` that sees genomes instead of scores. Own distance functions; `BehaviourDistance` exists.
- Crossover with one or two cutting points: it fits genomes of different structure poorly.

## Approaches

1. **Strategies on the `Neat`, with an editor that gives numbers** (chosen). Serves both uses and allows structural changes.
2. Strategies on the trainer only: simpler, but leaves out artificial life.
3. Plain functions from genome to genome: simplest, but new connections and nodes need numbers that only the `Neat` can give.

## API

In `lu.unreal.omnius.neat`:

- `MutationStrategy`: `void mutate(GenomeEditor genome)`
- `CrossoverStrategy`: `Genome cross(Genome first, Genome second, Dominance dominance, CrossoverContext context)`
- `Strategies`: `standard()`, `withMutation(MutationStrategy)`, `withCrossover(CrossoverStrategy)`; immutable
- `Neat.create(settings, seed, strategies)`, `Neat.fromJson(json, strategies)`
- `GenomeEditor`
  - reads: `settings()`, `random()`, `nodes()`, `connections()` (copies), `hasNode`, `hasConnection`
  - the whole standard mutation: `standard()`
  - its single steps, without their probabilities *(call)*: `mutateWeights()`, `removeRandomConnection()`, `enableRandomConnection()`,
    `addRandomConnection()`, `addRandomNode()`, `changeRandomActivation()`, `changeRandomKeep()`
  - exact changes: `setWeight`, `setEnabled`, `canConnect`, `addConnection`, `removeConnection`, `splitConnection`, `setActivation`,
    `setKeep`, `newWeight`
- `CrossoverContext`: `settings()`, `random()`, `standard(first, second, dominance)`
- `Settings.averageWeightsProbability`, default 0: the probability that a child gets the mean weight for all matching connections
- `Trainer.fromJson(json, selection, behaviour, strategies)`

Rules *(calls)*:

- Weights and `keep` are held within `weightLimit` and `keepLimit`, as the standard mutation does. Other invalid values are rejected.
- `addConnection` allows exactly what the standard mutation could add.
- `removeConnection` returns false for a connection that is gone already, so that loops that prune work *(added after review)*.
- An editor can't be used after its mutation returned.
- The child of an own crossover is checked against the `Neat`. An exception of a strategy is passed on. As with a `Selection`, a trainer
  can't be used after that.

## Saving

Version 5 of the Neat format has `averageWeightsProbability` in its settings, and `customMutation` and `customCrossover` beside them. It is
only written if one of the three isn't 0 or false. A document with a custom strategy only loads if strategies are passed; what is passed
counts from then on, as with a `BehaviourDistance`. The other formats don't change.

## Plan

1. Averaging and format version 5, with tests.
2. Strategies, editor and context, with tests for each operation, repeatability, failures, saving, and the trainer.
3. README, save format, a saved file of 2.5.0, full build, independent review, signatures to the two other sessions, release.
