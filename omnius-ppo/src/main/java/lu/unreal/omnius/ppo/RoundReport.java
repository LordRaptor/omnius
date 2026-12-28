package lu.unreal.omnius.ppo;

/**
 * What happened in one round of an {@link EnvironmentTrainer}.
 *
 * @param learning what was learned
 * @param games how many games ended or were cut off in this round
 * @param averageReward the rewards of a whole game added up, on average over those games, or {@code NaN} if there were
 *        none
 * @param averageLength how many steps those games lasted on average, or {@code NaN} if there were none
 */
public record RoundReport(LearningReport learning, int games, double averageReward, double averageLength) {
}
