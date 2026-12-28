# Omnius

A Java library that evolves and trains neural networks, to put AI players and creatures into games and simulations.

Most of it is about NEAT (NeuroEvolution of Augmenting Topologies): networks start small, and evolution adds nodes and connections
where they help. There are two ways to use it:

- **Artificial life:** creatures eat, breed and die whenever your simulation says so. There are no scores and no generations.
- **Training:** a population of networks plays your game, each gets a score, and the next generation is bred from the best.

A module of its own trains networks of a fixed size with [PPO](#ppo) instead, without evolution.

![A small world with creatures, and the network of one of them](docs/images/survival.png)

This is the survival world, one of the [examples](#examples).

## Three words to know

- A **genome** describes a network: its nodes and connections. It never changes; breeding and mutating create new ones.
- A **brain** is a running network, built from a genome. You give it inputs, it gives you outputs.
- A **`Neat`** creates and breeds all genomes of one run. It holds the settings and the random generator, and numbers every new
  node and connection, so that genomes can be compared.

## Example: artificial life

In every tick, food is on the left or on the right of each creature. Those that go there live and have children.

```java
// Life.java
import java.util.ArrayList;
import java.util.List;
import lu.unreal.omnius.brain.Brain;
import lu.unreal.omnius.genome.*;
import lu.unreal.omnius.neat.*;

static class Creature {
    final Brain brain;
    double energy;

    Creature(Genome genome, double energy) {
        brain = Brain.of(genome);
        this.energy = energy;
    }

    Genome genome() {
        return brain.genome();
    }
}

void main() {
    Settings settings = Settings.builder(1, 1, BrainKind.withoutMemory()) // 1 input, 1 output
            .outputActivation(Activation.TANH) // outputs between -1 and 1
            .removeConnectionProbability(0.04) // brains can shrink, too
            .build();
    Neat neat = Neat.create(settings, 42); // the seed
    List<Creature> creatures = new ArrayList<>();
    for (int i = 0; i < 100; i++) {
        creatures.add(new Creature(neat.newGenome(), 10));
    }

    double[] senses = new double[1];
    double[] actions = new double[1];
    for (int tick = 1; tick <= 500; tick++) {
        double portion = 200.0 / creatures.size(); // the more creatures, the less for each
        int fed = 0;
        List<Creature> children = new ArrayList<>();
        for (Creature creature : creatures) {
            senses[0] = neat.random().nextBoolean() ? 1 : -1; // where the food is
            creature.brain.tick(senses, actions);
            if (senses[0] * actions[0] > 0) {
                creature.energy += portion;
                fed++;
            }
            creature.energy -= 1 + 0.01 * creature.genome().connections().size(); // large brains cost more
            if (creature.energy > 20) {
                creature.energy /= 2;
                Creature mate = creatures.get(neat.random().nextInt(creatures.size()));
                Genome child = neat.compatible(creature.genome(), mate.genome())
                        ? neat.breed(creature.genome(), mate.genome())
                        : neat.mutate(creature.genome());
                children.add(new Creature(child, creature.energy));
            }
        }
        if (tick == 1 || tick % 100 == 0) {
            IO.println("tick " + tick + ": " + fed + " of " + creatures.size() + " found food");
        }
        creatures.removeIf(creature -> creature.energy <= 0);
        creatures.addAll(children);
    }
}
```

## Example: training

A player learns to move to a target and to stop there.

```java
// Training.java
import java.nio.file.Files;
import java.nio.file.Path;
import lu.unreal.omnius.brain.Brain;
import lu.unreal.omnius.genome.*;
import lu.unreal.omnius.neat.*;
import lu.unreal.omnius.training.*;

void main() throws Exception {
    Settings settings = Settings.builder(2, 1, BrainKind.withoutMemory()) // 2 inputs, 1 output
            .outputActivation(Activation.TANH) // outputs between -1 and 1
            .build();
    Trainer trainer = Trainer.create(Neat.create(settings, 42), TrainerSettings.builder().build());
    for (int i = 0; i < 50; i++) {
        GenerationReport report = trainer.evolve((genome, random) -> play(genome));
        if (i % 10 == 0) {
            IO.println("generation " + i + ": best score " + report.bestScore());
        }
    }
    IO.println("best score of all: " + trainer.bestScore());
    Files.writeString(Path.of("best.json"), trainer.best().toJson());
}

double play(Genome genome) {
    Brain brain = Brain.of(genome);
    double score = 0;
    for (double target : new double[] {-9, -4, 2, 7}) {
        double position = 0;
        double speed = 0;
        for (int step = 0; step < 50; step++) {
            double push = brain.tick(target - position, speed)[0];
            speed += push;
            position += speed;
            score -= Math.abs(target - position); // higher is better, and negative is fine
        }
    }
    return score;
}
```

Your game loads the best network with `Brain.of(Genome.fromJson(...))`.

## Use it in your project

You need JDK 25. Omnius is not in a package registry. There are two ways to get it.

**From source**, with Gradle. Clone this repository next to your project and add one line to your `settings.gradle`:

```groovy
includeBuild '../omnius'
```

Then add what you need to your `build.gradle`, without a version. Gradle builds Omnius together with your project:

```groovy
dependencies {
    implementation 'lu.unreal:omnius-core'
    implementation 'lu.unreal:omnius-viewer' // only if you want to show networks
    implementation 'lu.unreal:omnius-ppo' // only for PPO
}
```

If your program uses JavaFX, take `omnius-viewer-javafx` instead of `omnius-viewer`; see [Viewer](#viewer).

Your project also needs `repositories { mavenCentral() }`, because Gson comes from there.

**From GitHub Packages**, with Gradle. GitHub asks for a token even though the packages are public. Add this to your `build.gradle`:

```groovy
repositories {
    mavenCentral() // Gson comes from here
    maven {
        url = 'https://maven.pkg.github.com/LordRaptor/omnius'
        credentials {
            username = System.getenv('GITHUB_ACTOR') ?: findProperty('packagesUser')
            password = System.getenv('GITHUB_TOKEN') ?: findProperty('packagesToken')
        }
        content { includeGroup 'lu.unreal' }
    }
}

dependencies {
    implementation 'lu.unreal:omnius-core:VERSION'
    implementation 'lu.unreal:omnius-viewer:VERSION' // only if you want to show networks
    implementation 'lu.unreal:omnius-ppo:VERSION' // only for PPO, from 2.7.0 on
}
```

Replace `VERSION` with a [release](https://github.com/LordRaptor/omnius/releases) after 1.0.0, which is not in GitHub Packages.

In GitHub Actions, the token that every workflow has is enough. Pass it to the step that runs Gradle:

```yaml
- run: ./gradlew build
  env:
    GITHUB_TOKEN: ${{ github.token }}
```

On your computer, create a personal access token (classic) with the scope `read:packages`. Put it into
`~/.gradle/gradle.properties`, together with your GitHub name:

```properties
packagesUser=...
packagesToken=...
```

**As jars** from the releases on GitHub: `omnius-core`, and `omnius-viewer` or `omnius-ppo` if you want them. For JavaFX you need
`omnius-viewer-javafx` as well as the other two. Then you must also add
[Gson](https://github.com/google/gson) 2.15.0 yourself. Without it, saving and loading fail.

## With or without memory

You choose the kind of brain in the settings. All genomes of a run have the same kind.

| | `BrainKind.withoutMemory()` | `BrainKind.withMemory()` |
|---|---|---|
| Outputs depend on | the current inputs only | also what happened before |
| Loops | none | allowed, also from a node to itself |
| One tick | carries the inputs all the way to the outputs | moves every signal by one connection |
| Good for | reacting to what is there now | creatures that should remember something |

With memory, a signal needs several ticks to pass through hidden nodes. If that is too slow, `BrainKind.withMemory(3)` makes three
steps in every tick. Call `brain.reset()` before a new game, so that nothing is left of the last one.

Different brains can tick on different threads, but only one thread at a time may use the same brain. A `Neat` and everything that
uses it, such as a `Speciation`, also belong to one thread at a time. So brains can think in parallel, but breeding can't. The one
exception is comparing: `neat.distance(a, b)` and `neat.compatible(a, b)` may run on many threads at once, as long as nothing else
uses the `Neat` meanwhile.

`tick(inputs, outputs)` with two arrays allocates no memory. 10,000 brains of about 20 nodes and 50 connections tick in about 6 ms on
one core of an older desktop computer, or 9 ms if all their nodes [forget slowly](#nodes-that-forget-slowly); see the
[measurements](docs/benchmarks/brains.md).
There are also [measurements of how well they remember](docs/benchmarks/memory.md).

### Nodes that forget slowly

In a brain with memory, every step replaces the value of a node by a new one. With `keep`, a node holds on to a part of its old
value: it becomes `keep * old value + (1 - keep) * new result`. Each hidden and output node has a `keep` of its own, from 0 to less
than 1. At 0, the node forgets at once. At 0.99, a value has halved after about 69 steps.

This is off by default: new genomes start with a `keep` of 0 everywhere, and evolution only changes it if you set
`changeKeepProbability`, which needs a brain with memory:

```java
Settings settings = Settings.builder(3, 2, BrainKind.withMemory()) // 3 inputs, 2 outputs
        .changeKeepProbability(0.3) // the default is 0
        .build();
Neat neat = Neat.create(settings, 42);
```

- **Turn it on if your players or creatures have to count** what they notice at different moments, such as on which side more
  enemies went by. We [measured](docs/benchmarks/memory.md) such a task, "which side had more signals?", with 50 runs of
  training each. With 3 signals, 44 runs solved it with `keep` and 19 without. With 7 signals, it was 35 and none.
- **You don't need it to remember a single thing**, such as on which side the food was. Memory alone solved that task in every run,
  even after 100 to 200 ticks. With `keep`, it took fewer generations: a median of 26.5 instead of 31 for the long wait.
- Only these two kinds of task were measured, with a `changeKeepProbability` of 0.3. For anything else, try it with and without.
- `keep` applies to each step, not to each tick. With `BrainKind.withMemory(3)`, a node forgets three times in every tick, so it
  remembers for a third as many ticks.
- `keepLimit` is the highest `keep` that evolution gives a node, 0.99 by default.

## Settings

Everything but the inputs, the outputs and the kind of brain has a default. The Javadoc of `Settings` and `TrainerSettings` explains
all of them. You may want to change these first:

- `outputActivation`: outputs are between 0 and 1 by default. `TANH` gives -1 to 1.
- `initialConnections`: new genomes connect every input to every output. With many inputs, start with `InitialConnections.NONE`, and with a few random ones of `randomInitialConnections` if you like.
- `compatibilityThreshold`: how different two genomes can be and still count as similar.
- `smallGenomeSize`: genomes with fewer connections than this, 20 by default, are compared by the number of differing genes instead of their share. So distances suddenly get much smaller when genomes grow past it, and species can merge. If your genomes start with few connections, set it to 0 and choose a smaller threshold.
- `mutateWeightShare`: a mutation of the weights changes all of them by default. With 0.2, for example, it changes about one in five, so large networks change in smaller steps.
- `newWeightRange`: new weights are between -2 and 2 by default. If you raise `weightLimit`, you may want to raise this, too.
- `averageWeightsProbability`: how often a child gets the mean of its parents' weights instead of each weight from one of them. The default is 0. It can help with fine-tuning, but makes a population more alike.
- `changeKeepProbability`: with memory, lets evolution find [nodes that forget slowly](#nodes-that-forget-slowly). Good for counting.

The library adds one input of its own to every network, the bias, which is always 1.

## Artificial life

Your simulation holds the creatures and decides who breeds and when. `Neat` has the tools:

| Call | Gives |
|---|---|
| `neat.newGenome()` | A genome with random weights |
| `neat.breed(mother, father)` | A child of two genomes, with mutations |
| `neat.mutate(parent)` | A child of one genome |
| `neat.compatible(a, b)` | Whether two genomes are similar enough to mate |

- **Keep brains small.** By default, genomes only grow. Set `removeConnectionProbability`, and let large brains cost something, such
  as energy per connection. You need both.
- **Tidy up in long runs.** `Neat` remembers every new node and connection. Call `forgetExcept` from time to time, such as every
  1000 ticks. Genomes that you don't list can still run, but if they have a forgotten number, they can no longer breed.
- **Species** are optional. A `Speciation` sorts your creatures into groups of similar ones when you call `assign`. If you use one,
  list its representatives too when you tidy up:

```java
List<Genome> needed = new ArrayList<>(living); // the genomes of all living creatures
speciation.species().forEach(species -> needed.add(species.representative()));
neat.forgetExcept(needed);
```

## Training

- `evolve` calls your code once for each genome, by default several at the same time on different threads. So it must not change
  anything shared. `parallel(false)` in the `TrainerSettings` turns this off. If your game needs chance, use the `random` that it
  is given.
- `evolveTogether` gives you the whole generation at once, for games in which the players share a world.
- `Selections` has other ways to choose parents, and you can write your own.
- The best member of a species with at least 6 members survives unchanged, unless the species may not breed or gets no place in the next
  generation. `elitesPerSpecies` keeps more of them, or none with 0.
- Don't call `forgetExcept` on the `Neat` of a trainer.

### Starting with existing genomes

A trainer can also start with genomes you already have, such as a champion, the creatures of a simulation, or players that learned an
easier level. If there are too few, mutated copies of them fill the population:

```java
trainer.evolve((genome, random) -> Brain.of(genome).tick(1, 0)[0]);
TrainerSettings settings = TrainerSettings.builder().elitesPerSpecies(3).build(); // may differ from those before
Trainer next = Trainer.create(trainer.neat(), settings, List.of(trainer.best())); // or trainer.genomes() for all
```

- Use the `Neat` that the genomes come from, and stop using the old trainer.
- Generations, the best genome and the history of the species start anew. If you use a wanted number of species, the threshold starts
  anew, too, so there can be fewer or more species at first.

### Species that behave differently

If two strategies are about equally good, training often loses one of them: species are told apart by their genes only, so both can end
up in the same one. A `BehaviourDistance` adds what the genomes do. You write a function that describes a genome by a list of numbers,
its signature, such as the outputs for a few situations. The mean difference of two signatures, times a weight, is added to the
distance of the genomes:

```java
double[][] situations = {{0, 1}, {1, 0}, {1, 1}};
Behaviour reactions = genome -> {
    Brain player = Brain.of(genome); // a new one, so that nothing is remembered from elsewhere
    return Arrays.stream(situations)
            .flatMapToDouble(inputs -> Arrays.stream(player.tick(inputs)))
            .toArray();
};
BehaviourDistance behaviour = BehaviourDistance.of(reactions, 5); // the weight
Trainer trainer = Trainer.create(neat, TrainerSettings.builder()
        .behaviour(behaviour)
        .populationStagnationLimit(0) // see below
        .build());
trainer.evolve((genome, random) -> Brain.of(genome).tick(1, 0)[0]);
Trainer resumed = Trainer.fromJson(trainer.toJson(), null, behaviour); // null keeps the saved selection
```

- **It doesn't promise that both survive.** We [measured](docs/benchmarks/behaviour.md) a small game with two equally good
  strategies. With the default limits, one was still lost in nearly every run, only later. Without `populationStagnationLimit` and with the
  default fixed threshold, both lasted all 200 generations in most runs. Whether that gives better scores in the end was not measured.
- **Turn off `populationStagnationLimit`**, or raise it. When the best score hasn't improved for that long, only the two best species breed,
  and these may well play the same strategy.
- **Watch the threshold** if you use a wanted number of species. It rises while there are too many, and above the weight's effect the
  strategies share a species again. With outputs between 0 and 1, the behaviour adds at most the weight; with `TANH` outputs, which
  are between -1 and 1, at most twice the weight.
- The function must work for any genome at any time, because the trainer also compares with genomes of the generation before. It runs at
  most once per genome in every generation, after scoring, on one thread. The Javadoc of `Behaviour` has the other rules.
- The situations may change between generations, for example to inputs recorded in the newest games. Save those yourself.
- A `Speciation` of your own takes one too: `Speciation.create(neat, settings, behaviour)`. `neat.compatible` doesn't know about it, but
  `speciation.compatible` does, and runs the function for both genomes in every call.

## Your own mutation and crossover

If the settings aren't enough, write your own mutation, crossover or both, and pass them to the `Neat`. They then apply to
`neat.mutate`, `neat.breed` and a trainer alike:

```java
Strategies strategies = Strategies.standard()
        .withMutation(genome -> {
            genome.standard(); // the usual mutation; leave it out to replace it
            boolean small = genome.connections().size() < 10;
            if (small && genome.random().nextDouble() < 0.1) {
                genome.addRandomNode(); // small brains grow faster
            }
        })
        .withCrossover((first, second, dominance, context) ->
                context.random().nextDouble() < 0.5
                        ? first // only mutated afterwards
                        : context.standard(first, second, dominance));

Neat custom = Neat.create(Settings.builder(2, 1, BrainKind.withMemory()).build(), 1, strategies);
Genome child = custom.breed(custom.newGenome(), custom.newGenome());
Neat loaded = Neat.fromJson(custom.toJson(), strategies); // code can't be saved, so pass it again
```

- A mutation gets a `GenomeEditor`. It can do the single steps of the usual mutation, such as `addRandomConnection`, and change
  certain connections and nodes, such as with `setWeight` or `splitConnection`. It gives new ones their numbers and rejects what would
  make the genome invalid. Removing a connection can remove others with it, those into nodes that no longer lead anywhere.
- A crossover returns the child, built with `Genome.of` from the genes of the parents. New connections and nodes are the task of a
  mutation, as only that can give them numbers.
- Take random numbers only from `genome.random()` or `context.random()`, so that runs can be repeated.
- To load a trainer: `Trainer.fromJson(json, selection, behaviour, strategies)`, with `null` for the saved selection and
  `BehaviourDistance.none()` if you use none.
- How a trainer chooses parents is separate: write your own `Selection` for the `TrainerSettings`.

## Genomes from elsewhere

Any genome can run anywhere. But a `Neat` only breeds, mutates and compares genomes whose numbers it gave itself. In another `Neat`,
the same number can mean another connection, so genomes that don't match are rejected with an `IllegalArgumentException`. To continue
breeding later, save the `Neat` along with the genomes.

If you only have the genomes, make a new `Neat` that takes over their numbers:

```java
Genome champion = Genome.fromJson(living.get(0).toJson()); // saved earlier, without its Neat
Settings settings = Settings.builder(2, 1, BrainKind.withMemory()).build(); // inputs, outputs and brain must fit
Neat next = Neat.create(settings, 7, List.of(champion));
Trainer training = Trainer.create(next, TrainerSettings.builder().build(), List.of(champion));
```

List all genomes you want to go on with, and only those of one earlier `Neat`. If they contradict each other, they are rejected. But small
genomes of different ones often happen to fit together, so don't rely on that to notice a mix. A single genome always works.

## PPO

PPO (Proximal Policy Optimization) is another way to train AI players. A network of a fixed size plays many games side by side, and
after every round of play, its weights change a little so that what paid off gets more likely. NEAT only needs a score for a whole
game; PPO needs a reward for every step, and learns from each of them. It is in the module `omnius-ppo` and has nothing to do with
genomes.

Here the player sees where a target is, and learns to walk there:

```java
// Walk.java
import java.util.random.RandomGenerator;
import lu.unreal.omnius.ppo.*;

static class Game implements Environment {
    double distance;
    int time;

    @Override
    public void reset(RandomGenerator random, double[] observation) {
        distance = random.nextInt(-5, 6);
        time = 0;
        observation[0] = distance / 5;
    }

    @Override
    public StepResult step(Action action, double[] observation) {
        distance += action.choice(0) - 1; // left, stay or right
        observation[0] = distance / 5;
        double reward = distance == 0 ? 1 : 0;
        return ++time < 20 ? StepResult.running(reward) : StepResult.cutOff(reward);
    }
}

void main() {
    PpoSettings settings = PpoSettings.builder(1, ActionSpace.choices(3), 16) // 1 input, 1 choice of 3 options, 16 worlds
            .learningRate(Schedule.linear(0.003, 0, 50)) // falls to 0 over 50 rounds
            .build();
    EnvironmentTrainer trainer = EnvironmentTrainer.create(Ppo.create(settings, 42), Game::new, 42);
    for (int round = 0; round < 50; round++) {
        IO.println("Round " + round + ": " + trainer.learnRound().averageReward());
    }

    PolicyPlayer player = trainer.ppo().policy().newPlayer();
    IO.println("At 0.4 it goes " + player.best(new double[] {0.4}).choice(0)); // 0 is left
}
```

A game is **ended** if it is over, for example because the player died, and **cut off** if you only stop it, for example at a time
limit. Tell them apart: after a cut-off, PPO estimates what the rest would still have brought.

**What a player decides** is an `ActionSpace`: any number of choices, such as `choices(3, 2)` for steering and firing, any number of
continuous values, such as `continuous(1)` for how far to turn a wheel, or both with `mixed`. If some options aren't always possible,
an `Environment` can take them out with `restrict`.

**If your game doesn't fit behind an `Environment`**, run it yourself and call `Ppo` directly. The game decides when it calls what:

```java
int worlds = ppo.settings().worlds();
double[][] observations = new double[worlds][2]; // what the player of each world sees
double[] rewards = new double[worlds];
StepEnd[] ends = new StepEnd[worlds];
double[][] lastObservations = new double[worlds][]; // only needed for worlds that were cut off
for (int step = 0; step < 1000; step++) {
    List<Action> actions = ppo.act(observations);
    for (int world = 0; world < worlds; world++) {
        rewards[world] = actions.get(world).choice(1); // play here, and update the observation
        ends[world] = StepEnd.RUNNING; // if the game doesn't go on, start another one
    }
    ppo.reward(rewards, ends, lastObservations);
    if (ppo.readyToLearn()) {
        LearningReport report = ppo.learn(observations);
    }
}
```

**To play** with what was learned, take a `Policy`. It is small and never changes, so you can also keep some from the training as
opponents. A `PolicyPlayer` decides with it, without creating any objects:

```java
Files.writeString(Path.of("policy.json"), ppo.policy().toJson());
Policy policy = Policy.fromJson(Files.readString(Path.of("policy.json")));
PolicyPlayer player = policy.newPlayer(); // one for each thread
int steering = player.best(observation).choice(0); // the most likely action; sample(...) draws one, as in the training
double probability = player.probability(0, steering);
```

- **Observations** should be about -1 to 1. If yours aren't, turn on `normalizeObservations`.
- **If it doesn't learn,** look at the `LearningReport`: `approximateKl` says whether it learns too fast, `entropy` whether it still
  tries things, and `explainedVariance` whether it can foresee rewards.
- **To save a training**, use `ppo.toJson()` and `Ppo.fromJson(json)`. Your games aren't in it. With an `EnvironmentTrainer`, save
  between two rounds, and give it another seed when you go on. If you run the games yourself and can't save them, cut them all off in the
  last step of a round, learn, save, and start new ones, whether you go on or load.
- **All settings** are in the documentation of `PpoSettings.Builder`, with the usual values.

The networks are in the package `lu.unreal.omnius.network`. It has what it takes to train them, gradients and the Adam optimiser, but
knows nothing of PPO, so you can use it for something else.

## Saving

`Genome`, `Neat`, `Speciation` and `Trainer` have `toJson` and `fromJson`. The document of a trainer includes its `Neat` and the
population:

```java
Files.writeString(Path.of("trainer.json"), trainer.toJson());
Trainer resumed = Trainer.fromJson(Files.readString(Path.of("trainer.json")));
```

Code that you wrote yourself is not in it, such as a way to choose parents. Pass it again when you load the trainer:
`Trainer.fromJson(json, selection)`. The same goes for the function of a [`BehaviourDistance`](#species-that-behave-differently):
`Trainer.fromJson(json, selection, behaviour)`. Without it, a trainer that was saved with one doesn't load. It is the same for your
[own mutation and crossover](#your-own-mutation-and-crossover).

A simulation puts these documents into its own save file. This example uses Gson, which your project must then list as a dependency
of its own:

```java
JsonObject world = new JsonObject();
world.add("neat", JsonParser.parseString(neat.toJson()));
JsonArray creatures = new JsonArray();
for (Brain brain : brains) {
    JsonObject creature = new JsonObject(); // also add what else a creature has, such as its energy
    creature.add("genome", JsonParser.parseString(brain.genome().toJson()));
    creature.add("brain", JsonParser.parseString(brain.stateToJson()));
    creatures.add(creature);
}
world.add("creatures", creatures);
Files.writeString(Path.of("world.json"), world.toString());

JsonObject saved = JsonParser.parseString(Files.readString(Path.of("world.json"))).getAsJsonObject();
Neat loadedNeat = Neat.fromJson(saved.get("neat").toString());
List<Brain> loadedBrains = new ArrayList<>();
for (JsonElement element : saved.getAsJsonArray("creatures")) {
    JsonObject creature = element.getAsJsonObject();
    Genome genome = Genome.fromJson(creature.get("genome").toString());
    loadedBrains.add(Brain.fromJson(genome, creature.get("brain").toString()));
}
```

- Keep the state of a brain together with its genome. It only holds the values of the nodes and doesn't say which genome it belongs
  to.
- Save everything at the same moment, between two ticks or generations.
- Later versions of Omnius read the files of earlier ones, from 1.0.0 on. The other way round, it depends on what is in the file: for
  example, versions before 2.0.0 reject genomes with a `keep` and a `Neat` that changes it, versions before 2.2.0 reject species that
  were assigned with a `BehaviourDistance`, versions before 2.3.0 reject trainers whose
  `elitesPerSpecies` isn't 1, versions before 2.4.0 reject a `Neat` with another `mutateWeightShare` or `newWeightRange` than the
  default, versions before 2.5.0 reject one with an `averageWeightsProbability` or a mutation or crossover of your own, and versions before
  2.6.0 reject one that was made [from genomes](#genomes-from-elsewhere) which had lost some of their old connections.

`Ppo`, `Policy` and `Network` are saved in the same way, see [PPO](#ppo).

The [save format](docs/save-format.md) describes the documents and what else a simulation has to save.

## Repeatable runs

The same seed gives the same run, with one thread or many, and also if you save, load and continue in between. This holds for:

- the same version of Omnius, the same JDK and the same machine
- code of yours that always does the same: take random numbers from `neat.random()`, from the `random` that a scorer is given, or
  from a `SeededRandom` of your own, and don't let the time, the order of threads or the order of a `HashMap` decide anything

If you save a run that has a `SeededRandom` of its own, save that too: `state()` gives its state, and `SeededRandom.fromState(...)`
continues from there. The generator of a `Neat` is saved with it.

## Viewer

`omnius-viewer` draws networks with Swing. `GenomeView` is a component for your own window, and `GenomeWindow` is a window that has
one. This shows a brain with two inputs and one output:

```java
GenomeWindow window = GenomeWindow.open("My creature");
window.view().showBrain(brain); // call it again after a tick to update the values
window.view().setInputLabels(List.of("food left", "food right")); // one for each input, without the bias
window.view().setOutputLabels(List.of("move"));
```

Call `showBrain` from the thread that ticks the brain. To show a network that isn't running, use `showGenome`.

![A network with memory](docs/images/viewer-memory.png)

| You see | It means |
|---|---|
| Nodes on the left, on the right, in between | Inputs and the bias, outputs, hidden nodes |
| Blue or orange line | Positive or negative weight |
| Thick or thin line | Strong or weak weight |
| Dashed line | Disabled connection: part of the genome, but without effect |
| Arrowhead | The direction of the connection; in crowded pictures, some have none |
| Fill of a node | Its current value: white is 0, blue positive, orange negative, and stronger colours are further from 0. Grey: only a genome is shown, without values |

If a brain has many inputs and uses only some of them, `setShowUnusedInputs(false)` leaves out those without a visible connection. The
others keep their labels. An input that has only disabled connections goes too if you also call `setShowDisabled(false)`.

Point at a node with the mouse to see its exact value, and its [`keep`](#nodes-that-forget-slowly) if that isn't 0.

### JavaFX

`omnius-viewer-javafx` has a `GenomeView` for programs that use JavaFX. It draws the same picture, resizes with the layout around it,
and has the same methods. You can call them from any thread, so a simulation can show a brain after every tick:

```java
// CreatureApp.java
import java.util.List;
import javafx.application.Application;
import javafx.scene.Scene;
import javafx.scene.layout.BorderPane;
import javafx.scene.paint.Color;
import javafx.stage.Stage;
import lu.unreal.omnius.brain.Brain;
import lu.unreal.omnius.genome.BrainKind;
import lu.unreal.omnius.neat.Neat;
import lu.unreal.omnius.neat.Settings;
import lu.unreal.omnius.viewer.javafx.GenomeView;

public class CreatureApp extends Application {
    @Override
    public void start(Stage stage) {
        GenomeView view = new GenomeView();
        view.setInputLabels(List.of("food left", "food right"));
        view.setOutputLabels(List.of("move"));
        view.setBackgroundColor(Color.web("#202428")); // optional, as are the foreground colour and the font
        view.setForegroundColor(Color.web("#E8EAED"));
        stage.setScene(new Scene(new BorderPane(view)));
        stage.show();
        Thread.ofPlatform().daemon().start(() -> simulate(view));
    }

    private static void simulate(GenomeView view) {
        Neat neat = Neat.create(Settings.builder(2, 1, BrainKind.withMemory()).build(), 1);
        Brain brain = Brain.of(neat.newGenome());
        while (true) {
            brain.tick(Math.random(), Math.random());
            view.showBrain(brain); // from the thread that ticks the brain; frames in between are skipped
        }
    }
}
```

The module doesn't bring JavaFX with it, so your program chooses the version, from 25 on. It needs `javafx-graphics`, which every
JavaFX program has. With the [JavaFX plugin](https://github.com/openjfx/javafx-gradle-plugin) for Gradle:

```groovy
plugins {
    id 'application'
    id 'org.openjfx.javafxplugin' version '0.1.0'
}

javafx {
    version = '26'
    modules = ['javafx.graphics'] // or others that need it, such as javafx.controls
}
```

## Examples

The programs are in [`omnius-examples`](omnius-examples/src/main/java/lu/unreal/omnius/examples).

| Command | Does |
|---|---|
| `./gradlew :omnius-examples:runXor` | Trains a network to compute XOR, the usual first test for NEAT, and shows it |
| `./gradlew :omnius-examples:runCartPole` | Trains a network with PPO to balance a pole, and prints how it gets better |
| `./gradlew :omnius-examples:runSurvival` | Opens a world of creatures that search for food, breed and die. Click one to see its brain |
| `./gradlew :omnius-examples:runMemory` | Measures how well evolved brains remember, and prints a table. It takes a while |
| `./gradlew :omnius-examples:runTwoStrategies` | Measures how long two equally good strategies live side by side, and prints a table. It takes a while |

Add options with `--args`:

| Option | Does | For |
|---|---|---|
| `--seed` | Starts another run. In the memory benchmark, the seed of the first run, 1 if not given | XOR, survival world, memory benchmark |
| `--headless` | Opens no window | XOR, survival world |
| `--ticks` | Runs this many ticks, before the window opens if there is one | survival world |
| `--save`, `--load` | Saves the world at the end, or continues a saved one | survival world |
| `--level` | Only this task: `short-recall`, `long-recall`, `short-counting` or `long-counting` | memory benchmark |
| `--variant` | Only this kind of brain: `without-memory`, `memory` or `keep` | memory benchmark |
| `--runs` | Trains this many runs of each task and brain, 10 if not given | memory benchmark |
| `--generations` | The most generations that a run trains, 300 if not given | memory benchmark |

```
./gradlew :omnius-examples:runSurvival --args="--seed 3 --save world.json"
```

`runTwoStrategies` takes three numbers instead, which can all be left out: the first seed, the number of runs and the weight of the
behaviour distance, such as `--args="101 30 3"`. The [results](docs/benchmarks/behaviour.md) have their own page.

## Building

You need JDK 25. The wrapper downloads Gradle. The commands work as written in PowerShell; in cmd, use `gradlew.bat`.

| Command | Does |
|---|---|
| `./gradlew build` | Compiles everything and runs the tests, which include the Java examples on this page |
| `./gradlew assemble` | Makes the jars, in the `build/libs` folder of each module |
| `./gradlew :omnius-core:jmh` | Measures how long 10,000 brains take, in about two and a half minutes |

There are five modules:

- `omnius-core`: the library. Its only dependency is Gson.
- `omnius-ppo`: trains networks of a fixed size with PPO; depends on core.
- `omnius-viewer`: shows networks with Swing; depends on core.
- `omnius-viewer-javafx`: shows networks with JavaFX; depends on the other viewer, which has the code that both share.
- `omnius-examples`: programs that use the library and the Swing viewer. Not part of a release.

The [design](docs/superpowers/specs/2026-12-24-omnius-redesign-design.md) explains why things are the way they are.

## Releases

Every change on `master` that passes all checks can become a release: [semantic-release](https://semantic-release.gitbook.io) reads
the commit messages since the last one, chooses the version, writes the notes, attaches the jars of core, PPO and the viewers,
and publishes them to GitHub Packages.

| Commit message | New version |
|---|---|
| starts with `fix:` or `perf:` | 1.0.0 → 1.0.1 |
| starts with `feat:` | 1.0.0 → 1.1.0 |
| starts with `docs:`, `test:`, `refactor:`, `build:`, `ci:` or `chore:` | none |
| of any type, with a line `BREAKING CHANGE: ...` at the end | 1.0.0 → 2.0.0 |

## License

[Apache License 2.0](LICENSE)
