# Save format

`Genome`, `Neat`, `Brain`, `Speciation` and `Trainer` can each be saved as JSON and loaded again. This page describes the
documents they write, and those of [PPO](#ppo-omnius-ppo) at the end, for people who want to read, check or convert them. To just save and load, call the methods:

| What | Save | Load |
|---|---|---|
| Genome | `genome.toJson()` | `Genome.fromJson(json)` |
| Neat | `neat.toJson()` | `Neat.fromJson(json)`, or `Neat.fromJson(json, strategies)` |
| State of a brain | `brain.stateToJson()` | `Brain.fromJson(genome, json)` |
| Speciation | `speciation.toJson()` | `Speciation.fromJson(neat, json)`, or `Speciation.fromJson(neat, json, behaviour)` |
| Trainer | `trainer.toJson()` | `Trainer.fromJson(json)`, `Trainer.fromJson(json, selection)`, `Trainer.fromJson(json, selection, behaviour)` or `Trainer.fromJson(json, selection, behaviour, strategies)` |

**A trainer** is one document with everything in it, its `Neat` included. Save it between two generations. If your simulation
shares that `Neat`, for example to create genomes of its own, don't save and load it a second time: after loading the trainer, use
`trainer.neat()`. A second copy would draw its own random numbers and number new changes on its own, so that its genomes and the
trainer's would no longer match.

**A simulation** has its own save file and puts the documents into it. Save all of these at the same moment:

- the `Neat`, unless it is part of a trainer's document that you save
- for each creature, its genome and the state of its brain
- the `Speciation`, if there is one
- the state of every random generator of your own. If you draw from `neat.random()`, the `Neat` document covers it. For a
  `SeededRandom` of your own, save the four numbers of `state()` and restore it with `SeededRandom.fromState(...)`. Write them
  as strings, because many JSON tools round numbers of that size.

Everything that is loaded then continues exactly as if it had never stopped, given the same version of this library, the same
JDK and machine, and code of your own that always does the same.

Documents have no line breaks. A genome with 34 connections takes about 3.7 KB. Compressed with gzip, thousands of them shrink to
about an eighth.

## Rules for all documents

- A document is a JSON object that starts with `format`, the kind of document, and `version`, the version of that format. Each of the
  five formats has its own version number. All are 1 now, except that a genome, a speciation and a trainer can also be 2, and a Neat 2 to 6, see below. A document can be a field of any other JSON document. The order of the fields doesn't matter when loading.
- Where a document contains another one, that is complete too, with its own `format` and `version`.
- All fields described below must be there, unless it says otherwise. Fields that are not described here are ignored.
- Numbers are written so that they are read back exactly. 64-bit whole numbers are strings, such as `"seed":"42"`.
- Constants are saved by name, such as `"RELU"`.
- Text that breaks these rules, or whose values don't fit together, gives a `SaveFormatException` that names the document and the
  problem. So does an unknown version.
- A document is written in the oldest version that can hold its values, so that older versions of the library can read it if possible.

**What later versions promise:** every version of this library from 1.0.0 on reads the documents that earlier ones wrote. If that
ever has to end for an old format version, it is a breaking change, with a new major version of the library.

A change to one format raises only the version of that one, even if others contain it. Two kinds of change don't raise it:

- A new optional field, but only if ignoring it can't change how the loaded object behaves, because older versions of the library
  ignore it. A version that reads a document without the field behaves as before the field existed.
- A new name, such as another activation or type of selection. Older versions of the library reject documents that use it, with a
  message that says which name they don't know.

Any other change does. So a new field that changes behaviour, such as the probability of a new kind of mutation, raises the version:
an older version would otherwise load the document, ignore the field and evolve differently without a word.

## Genome: `omnius-genome`

Version 2, since 2.0.0, has the field `keep` for nodes. It is only written if a node has a `keep` other than 0; otherwise the document
is of version 1, exactly as before. Older versions of the library reject version 2, because they would ignore the field. In a document
of version 1, the field means nothing.

```json
{
  "format": "omnius-genome", "version": 1,
  "brainKind": {"memory": true, "stepsPerTick": 1},
  "nodes": [
    {"id": 0, "type": "INPUT", "activation": "IDENTITY"},
    {"id": 1, "type": "BIAS", "activation": "IDENTITY"},
    {"id": 2, "type": "OUTPUT", "activation": "TANH"},
    {"id": 3, "type": "HIDDEN", "activation": "RELU", "origin": {"connection": 0, "occurrence": 0}}
  ],
  "connections": [
    {"innovation": 0, "source": 0, "target": 2, "weight": 0.5, "enabled": false},
    {"innovation": 2, "source": 0, "target": 3, "weight": 1.0, "enabled": true}
  ]
}
```

| Field | Meaning |
|---|---|
| `brainKind` | Whether the network has memory, and its steps per tick, which is 1 without memory |
| `nodes` | All nodes. The ids are the inputs from 0, then the bias, the outputs and the hidden nodes |
| `nodes[].type` | `INPUT`, `BIAS`, `OUTPUT` or `HIDDEN` |
| `nodes[].activation` | `STEEP_SIGMOID`, `TANH`, `RELU`, `IDENTITY`, `SINE` or `GAUSSIAN`; always `IDENTITY` for inputs and the bias |
| `nodes[].keep` | Only in version 2, and only if it isn't 0: how slowly the node forgets, at least 0 and less than 1. Only hidden and output nodes of a network with memory can have it |
| `nodes[].origin` | Only for hidden nodes: the innovation number of the connection that was split to create it, and 0 for the first node made that way, 1 for the second and so on |
| `connections` | All connections; `source` and `target` are node ids |

## Neat: `omnius-neat`

Version 2, since 1.3.0, has the setting `randomInitialConnections`. It is only written if that isn't 0; otherwise the document is of
version 1, exactly as before, unless it needs a later one. Older versions of the library reject version 2, because they would ignore the
setting. In a document of version 1, the field means nothing.

Version 3, since 2.0.0, also has the settings `changeKeepProbability` and `keepLimit`. It is only written if one of them doesn't have its
default, which is 0 and 0.99. A document of version 3 always has all three settings, `randomInitialConnections` too if it is 0. In a
document of version 1 or 2, the two new ones mean nothing.

Version 4, since 2.4.0, also has the settings `mutateWeightShare` and `newWeightRange`. It is only written if one of them doesn't have
its default, which is 1 and 2. A document of version 4 always has all five settings. In a document of an older version, the two new ones
mean nothing.

Version 5, since 2.5.0, also has the setting `averageWeightsProbability` and the fields `customMutation` and `customCrossover`. It is only
written if one of them doesn't have its default, which is 0, false and false. A document of version 5 always has all of these and the five
settings above. In a document of an older version, the three new ones mean nothing.

Version 6, since 2.6.0, has the same fields as version 5, but the `origin` of a hidden node may name a connection that isn't in the
history. It is only written if there is such a node. That can happen if the Neat was made from genomes (`Neat.create(settings, seed,
genomes)`), because no genome may have the connection any more that was once split.

| Field | Meaning |
|---|---|
| `settings` | All values of `Settings`, by the names of its methods. `initialConnections` is `ALL` or `NONE`. `randomInitialConnections` is only there from version 2 on, `changeKeepProbability` and `keepLimit` from version 3 on, `mutateWeightShare` and `newWeightRange` from version 4 on, `averageWeightsProbability` from version 5 on |
| `customMutation`, `customCrossover` | From version 5 on: whether the Neat had a `MutationStrategy` or `CrossoverStrategy` of the caller |
| `seed` | The seed of the run, a string |
| `randomState` | The four numbers of the random generator's state, strings |
| `history.nextInnovation` | The number of the next new connection, above all numbers ever given, or above all in the genomes that the Neat was made from |
| `history.nextNodeId` | The id of the next new hidden node, above all ids ever given, or above all in those genomes |
| `history.connections` | The known connections, each with `innovation`, `source` and `target` |
| `history.hiddenNodes` | The known hidden nodes, each with `id` and an `origin` as in a genome. The connection it names must be among those above; only in version 6 it may be missing, but must be below `nextInnovation`. Every node id of a connection must be known |

After `forgetExcept`, the history is shorter, but the next numbers stay as they are.

Strategies are code, which can't be saved. So a document in which `customMutation` or `customCrossover` is true only loads if you pass
strategies again: `Neat.fromJson(json, strategies)`. What you pass counts from then on, whatever the document says.
`Strategies.standard()` goes on without any of your own.

## State of a brain: `omnius-brain`

| Field | Meaning |
|---|---|
| `nodeValues` | The current value of each node, in the order of the node ids, between -1000000 and 1000000. The bias is 1 |

The genome is not part of it, and nothing in the document says which one it belongs to. Loading only notices a wrong genome if it has
another number of nodes, so keep the two together in your save file.

## Speciation: `omnius-speciation`

Version 2, since 2.2.0, has the field `behaviourWeight`. It is only written if there is a `BehaviourDistance` with a weight above 0;
otherwise the document is of version 1, exactly as before. Older versions of the library reject version 2, because they would ignore
the field. In a document of version 1, the field means nothing.

| Field | Meaning |
|---|---|
| `settings` | `targetSpecies`, `thresholdStep` and `minimumThreshold` |
| `behaviourWeight` | Only in version 2: the weight of the behaviour distance, above 0 |
| `threshold` | The current distance below which genomes belong to one species. If `targetSpecies` is 0, it is fixed and must equal the `compatibilityThreshold` of the Neat; otherwise it must not be below `minimumThreshold` |
| `nextSpeciesId` | The id of the next new species, above all ids ever used and below 2147483647 |
| `species` | The living species by ascending id, each with `id`, `size` (the number of members) and `representative` (a genome document) |

The `Neat` is not part of it, and must know the numbers of the representatives.

The function of a `BehaviourDistance` is code, which can't be saved. So a document of version 2 only loads if you pass a behaviour distance
again: `Speciation.fromJson(neat, json, behaviour)`. What you pass counts from then on, also if its weight is not the saved one, or if the
document is of version 1. `BehaviourDistance.none()` drops the saved one. Signatures are not saved, as they are computed anew at every
assignment. If the function uses inputs that you recorded, save those yourself.

## Trainer: `omnius-trainer`

Version 2, since 2.3.0, has the setting `elitesPerSpecies`. It is only written if that isn't 1; otherwise the document is of version 1,
exactly as before. Older versions of the library reject version 2, because they would ignore the setting. In a document of version 1,
the field means nothing.

| Field | Meaning |
|---|---|
| `neat` | A Neat document |
| `settings` | The values of `TrainerSettings`, by the names of its methods, except `speciation`: those are in the speciation document. `elitesPerSpecies` is only there in version 2 |
| `settings.selection` | `{"type": "TOP_SHARE", "share": 0.2}`, `{"type": "TOURNAMENT", "size": 3}`, `{"type": "PROPORTIONAL"}` or `{"type": "CUSTOM"}` |
| `generation` | The number of the generation to be scored next, starting with 0 and below 2147483647 |
| `generationsWithoutImprovement` | For how many generations the best score of all has not been beaten. It also returns to 0 when it reaches `populationStagnationLimit` and only the two best species breed. Below 2147483647 |
| `best`, `bestScore` | The best genome so far, a genome document, and its score. Missing if `generation` is 0 |
| `speciation` | A speciation document. It has no species if `generation` is 0. After that, it describes the generation that was scored last, so the sizes of its species add up to `populationSize` |
| `speciesProgress` | For each species in the speciation document, in the same order: its id as `species`, its best score ever as `bestScore`, and `generationsWithoutImprovement`, for how many generations it has not beaten that, below 2147483647 |
| `genomes` | The generation to be scored next, genome documents; as many as `populationSize` |

A `Selection` that you wrote yourself is code, which can't be saved. It appears as `CUSTOM`, and you pass it again when loading:
`Trainer.fromJson(json, selection)`.

The same goes for the function of a `BehaviourDistance`, see [above](#speciation-omnius-speciation):
`Trainer.fromJson(json, selection, behaviour)`, where a selection of `null` stands for the saved one. The weight is in the speciation
document. So it doesn't raise the version of the trainer document, but older versions of the library reject it because of the speciation in it.

Strategies belong to the Neat document, see [above](#neat-omnius-neat): `Trainer.fromJson(json, selection, behaviour, strategies)`.

## PPO: `omnius-ppo`

The module `omnius-ppo` has four formats of its own, all with version 1. The rules above apply to them, too.

| What | Save | Load |
|---|---|---|
| Learner | `ppo.toJson()` | `Ppo.fromJson(json)`, or `Ppo.fromJson(json, changed)` with other settings |
| Policy | `policy.toJson()` | `Policy.fromJson(json)` |
| Network | `network.toJson()` | `Network.fromJson(json)` |
| Optimiser | `adam.toJson()` | `Adam.fromJson(json)` |

The learner has these fields:

| Field | Meaning |
|---|---|
| `settings` | An object with all settings, by the names of the methods of `PpoSettings`; the actions are `options` and `continuousValues`. A schedule is an object with `from`, `to` and `rounds` |
| `round`, `totalSteps` | How many rounds were learned from, and how many steps all worlds took together |
| `random` | The state of the random generator, four 64-bit numbers |
| `policy`, `value` | A policy document, and the document of the network that estimates how it goes on |
| `policyAdam`, `valueAdam` | The documents of their optimisers. The one of the policy has one more row, for `logDeviations` |
| `returns` | Only if rewards are normalised: `count`, `averages` and `squares` of the discounted returns, with one element each |
| `runningReturns` | Only if rewards are normalised: for each world, the discounted rewards of its game so far |
| `taken` | How many steps every world has taken in this round |
| `steps` | Only if `taken` isn't 0: those steps, see below |

The arrays in `steps` have the first step of all worlds, then the second, and so on: `observations` as the networks saw them,
`choices`, `values` (the continuous ones), `possible` (1 or 0 for each option; missing if everything always was),
`logProbabilities`, `estimates`, `rewards` as they are learned from, `ends` and `cutOffEstimates`.

### Policy: `omnius-policy`

| Field | Meaning |
|---|---|
| `options`, `continuousValues` | The actions: how many options each choice has, and how many continuous values there are |
| `network` | A network document. Its outputs are one number for each option, whose exponentials are the probabilities up to a factor, then the mean of each continuous value |
| `logDeviations` | For each continuous value, the natural logarithm of its standard deviation |
| `observations` | Only if observations are normalised: `count`, `averages` and `squares`, the sums of squared distances from the average. An input `x` becomes `(x - average) / sqrt((square + 1) / (count + 1))`, limited to -10 to 10 |

### Network: `omnius-network`

| Field | Meaning |
|---|---|
| `inputs`, `hiddenLayers`, `outputs` | The number of nodes in each layer; `hiddenLayers` is an array |
| `activation` | What hidden nodes do: `TANH` or `RELU`. Outputs are just sums |
| `layers` | For each layer after the inputs: `weights`, those of all connections from the first node of the layer before, then from the second, and so on, and `biases` |

### Optimiser: `omnius-adam`

| Field | Meaning |
|---|---|
| `epsilon`, `steps` | The setting, and how many steps were taken, as a string |
| `rows` | For each array of `Network.parameters()`, the running `averages` of the gradient and of its `squares` |
