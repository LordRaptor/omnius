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
