# PPO

## Why

Omnius should also train networks of a fixed shape by gradient, with PPO (Proximal Policy Optimization), as a general toolkit and as
a first step towards a general neural network library. The first user is an AI player for Asteroids, but nothing here is made for one
game. NEAT and its saved documents stay exactly as they are.

## Approaches

1. **A module of its own, `omnius-ppo`, that depends on core (chosen).** Shares the random generator and the code for saving. Those
   who only use NEAT get nothing new.
2. Part of `omnius-core`. One dependency fewer, but everyone gets both, and two unrelated ways to describe a network side by side.
3. A repository of its own. The cleanest split, but with its own releases and copies of shared code.

## Packages

**`lu.unreal.omnius.network`** knows nothing of PPO, so other ways of learning can use it.

```java
enum HiddenActivation { TANH, RELU }
record NetworkShape(int inputs, List<Integer> hiddenLayers, int outputs, HiddenActivation activation)
final class Network {
    static Network create(NetworkShape shape, double outputGain, RandomGenerator random); // orthogonal
    NetworkShape shape();
    double weight(int layer, int from, int to);  double bias(int layer, int to);
    double[][] parameters();      // the live arrays
    double[][] newGradient();     // zeros in the same shape
    Network copy();  String toJson();  static Network fromJson(String json);
}
final class NetworkPass {         // the values of one run; one per thread
    NetworkPass(Network network);
    double[] forward(double[] inputs);
    void backward(double[] outputGradient, double[][] gradient); // adds to it
    double value(int layer, int node);
}
final class Adam { static Adam create(double[][] parameters, double epsilon); void step(double[][] parameters, double[][] gradient, double learningRate); }
```

**`lu.unreal.omnius.ppo`**

```java
ActionSpace.choices(3, 2, 2)   ActionSpace.continuous(2)   ActionSpace.mixed(new int[] {2}, 1)
final class Action { int choice(int decision); double value(int index); }
enum StepEnd { RUNNING, ENDED, CUT_OFF }

PpoSettings.builder(int inputs, ActionSpace actions, int worlds)...build()

final class Ppo {
    static Ppo create(PpoSettings settings, long seed);
    static Ppo create(PpoSettings settings, long seed, Policy start);
    List<Action> act(double[][] observations);
    List<Action> act(double[][] observations, boolean[][] possible);
    void reward(double[] rewards, StepEnd[] ends, double[][] lastObservations); // rows only needed for CUT_OFF
    boolean readyToLearn();
    LearningReport learn(double[][] observations);  // where the games go on
    void discard();                                 // drops the steps since the last round
    Policy policy();
    String toJson();  static Ppo fromJson(String json);  static Ppo fromJson(String json, PpoSettings changed);
}

final class Policy { PolicyPlayer newPlayer(); Network network(); String toJson(); static Policy fromJson(String json); ... }
final class PolicyPlayer {      // allocation-free; one per thread
    Action best(double[] observation);
    Action sample(double[] observation, RandomGenerator random);   // both also with a mask
    double probability(int decision, int option);  double mean(int index);  double deviation(int index);
    NetworkPass pass();         // node values, to show the network
}
```

For those who can put their game behind an interface, `Environment` (`reset`, `step`, `mask`) and `EnvironmentTrainer`
(`learnRound()`) write the loop for them, with the games running in parallel.

## Decisions

- **Learning is a call of its own.** The caller decides when it happens, and gives the observations at which the games go on. That
  gives the value after the last step without running a game further.
- **Actions** are independent decisions, categorical, continuous or both. Their log probabilities and entropies are added. A
  continuous value has a normal distribution, whose deviation is learned but doesn't depend on the observation. It has no limits;
  the game clamps it.
- **Masks** take impossible options out of the distribution, when playing and when learning.
- **Two networks, two optimisers.** Gradients are clipped for each on its own, so a large value error can't slow down the policy,
  and there is no weight of the value loss, which would have no effect. When the target KL is exceeded, only the policy stops
  learning for the round.
- **Schedules** (constant, or linear over a number of rounds) for learning rate, clip range and entropy bonus.
- **`double`, not `float`:** the gradient checks then test the code that is used, and saving is exact.
- **Repeatable with any number of threads:** a minibatch is cut into parts of a fixed size, whose gradients are added in order. All
  random numbers are drawn on the thread of the caller.
- **Normalisation** of observations is part of the policy document. Stored steps keep the observation as the policy saw it.
- **Rewards are normalised by default.** In CartPole, whose returns come close to 100, the value network otherwise drove all its
  tanh nodes to their limits and then gave the same estimate for every state, while the score fell again. Nothing reported an error.
- **Changed settings** when loading: anything but the shape of the networks, the actions, the worlds, the steps per round and which
  normalisations are on.
- **Failure:** wrong input is rejected before anything changes. A gradient that isn't finite throws.

## Saved documents

`omnius-network`, `omnius-policy` and `omnius-ppo`, each with version 1, under the rules in `docs/save-format.md`.

## Proof

Numerical gradients of the networks, and of the whole loss with every kind of action; Adam and GAE against values computed by hand;
the same result with and without threads, and with saving in between; learning a bandit, a delayed reward, a cut-off game, a
continuous target and CartPole with several seeds.

## Not included

Networks with memory, imitation of recorded decisions, state-dependent deviations, GPU, and pictures in the viewer.
