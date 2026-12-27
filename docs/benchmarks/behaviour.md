# Does the behaviour distance keep two strategies alive?

The question: if two strategies are equally good, how long do both survive in one training, with and without a `BehaviourDistance`?

## The rule

It was written before any result was seen. In a setup, the behaviour distance helps if all three parts are met over the 30 seeds 101 to 130:

- The median number of generations in which both strategies survive is at least 3 times as high with it.
- Both survive longer with it in at least 20 of the 30 seeds.
- They survive less long with it in at most 5 of them.

A run ends after 200 generations, so 200 is the highest possible number.

## The game

- A player has two sensors and sees five situations. It answers each with a number from -1, "stand still", to 1, "move".
- Its score is how far the mean of its answers is from 0, plus luck: a normally distributed number with a standard deviation of 0.1. So always
  standing and always moving are equally good, and anything between is worse.
- A player stands if the mean is -0.5 or below, and moves if it is 0.5 or above. A strategy survives as long as at least 10% of the
  generation play it. The run ends with the first generation in which that is no longer so.
- The behaviour signature is the five answers. The weight is 3, which was not tuned.
- Everything else has the default settings of the library, except those that the table names. "No limits" means that
  `speciesStagnationLimit` and `populationStagnationLimit` are 0, and "4 species wanted" is `SpeciationSettings.towards(4)`.

[The code](../../omnius-examples/src/main/java/lu/unreal/omnius/examples/behaviour/TwoStrategies.java) has the details.

## Results

The four setups that were planned with the rule, seeds 101 to 130:

| Setup | Median without | Median with | Longer with | Shorter with | To the end without | To the end with | Rule met |
|---|---|---|---|---|---|---|---|
| fixed threshold, default limits | 27.0 | 49.5 | 23 of 30 | 5 of 30 | 0 | 0 | no, the median is only 1.8 times as high |
| fixed threshold, no limits | 37.0 | 200.0 | 29 of 30 | 1 of 30 | 0 | 25 | yes |
| 4 species wanted, default limits | 30.0 | 47.5 | 24 of 30 | 6 of 30 | 0 | 0 | no, 1.6 times, and shorter in 6 |
| 4 species wanted, no limits | 40.5 | 75.5 | 27 of 30 | 3 of 30 | 0 | 2 | no, 1.9 times |

- **With the default settings, the behaviour distance doesn't keep both strategies.** They survive longer, but one was lost in every run.
- **With a fixed threshold and without the limits, it does**: in 25 of 30 runs, both survived all 200 generations. Without the behaviour
  distance, that happened in none.
- With a wanted number of species, it helps less.

## What gets in the way

These setups were added after the first results, to find out why. So they are hints and not a test of the rule. The weight is 3 again:

| Setup | Median without | Median with | Longer with | Shorter with | To the end without | To the end with |
|---|---|---|---|---|---|---|
| fixed threshold, only the limit for species | 29.5 | 200.0 | 28 of 30 | 2 of 30 | 0 | 21 |
| fixed threshold, only the limit for the population | 31.0 | 67.5 | 24 of 30 | 5 of 30 | 0 | 4 |
| 8 species wanted, no limits | 45.5 | 95.0 | 23 of 30 | 6 of 30 | 1 | 13 |

All setups with a weight of 10:

| Setup | Median without | Median with | Longer with | Shorter with | To the end without | To the end with |
|---|---|---|---|---|---|---|
| fixed threshold, default limits | 27.0 | 56.0 | 22 of 30 | 6 of 30 | 0 | 4 |
| fixed threshold, no limits | 37.0 | 200.0 | 30 of 30 | 0 of 30 | 0 | 30 |
| 4 species wanted, default limits | 30.0 | 37.0 | 20 of 30 | 10 of 30 | 0 | 0 |
| 4 species wanted, no limits | 40.5 | 111.0 | 25 of 30 | 5 of 30 | 0 | 14 |
| fixed threshold, only the limit for species | 29.5 | 200.0 | 30 of 30 | 0 of 30 | 0 | 30 |
| fixed threshold, only the limit for the population | 31.0 | 53.5 | 21 of 30 | 9 of 30 | 0 | 2 |
| 8 species wanted, no limits | 45.5 | 200.0 | 27 of 30 | 3 of 30 | 1 | 23 |

- `populationStagnationLimit` does the harm, not `speciesStagnationLimit`. When it is reached, only the two best species breed. If these play
  the same strategy, the other one is gone. A higher weight doesn't change that.
- With a wanted number of species, the threshold rises while there are too many. Once it is above what the behaviour adds, both strategies
  fit into one species again. A higher weight or more wanted species make this less likely.

## What this doesn't show

- The signature is made of the same five answers that decide the score and the strategy, so it separates the strategies perfectly. That is
  the best case. A signature that shows the strategies less clearly may help less.
- This is one small game, in which both strategies are exactly equal, and easy to find. If one is a little better, it gets more offspring,
  and nothing here says how long the other one lasts then.
- Whether a training with two strategies reaches better scores in the end was not measured. A behaviour distance also has a price: with the same
  threshold there are more and smaller species.

## Repeat it

```
./gradlew :omnius-examples:runTwoStrategies --args="101 30 3"
./gradlew :omnius-examples:runTwoStrategies --args="101 30 10"
```

Measured on 2026-12-27 on one thread of a busy Intel Core i7-7700 with Windows 10 and Oracle JDK 25.0.2, in about 10 minutes for each weight.
The rule is from commit `66a3f9e`, whose program has only the first four setups; the tables are from commit `f5c673b`.
