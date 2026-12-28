package lu.unreal.omnius.ppo;

/**
 * What happened in one round of learning. Losses, entropy and clip share are averages over all minibatches; those of the
 * policy end with the one at which the target KL stopped it, if it did.
 *
 * @param round the number of the round, starting with 0
 * @param totalSteps how many steps all worlds have taken together since the start
 * @param policyLoss what the policy made smaller, without the bonus for entropy. It says little about how good the
 *        policy is
 * @param valueLoss half the average squared error of the value network, for normalised rewards if those are on
 * @param entropy how undecided the policy is, on average, all decisions added. If it falls
 *        early to about 0, for choices, or keeps falling below it, for continuous values, the policy hardly explores any
 *        more; raise the entropy bonus
 * @param approximateKl how far the policy moved in this round, measured in the last epoch in which it learned. Usual are
 *        about 0.003 to 0.03; much more means that it learns too fast
 * @param clipShare the share of steps for which the policy had already moved as far as the clip range allows
 * @param explainedVariance how well the value network foresaw the returns before it learned from them: 1 is perfectly, 0
 *        no better than always guessing the average, and below 0 worse. {@code NaN} if all returns were the same
 * @param policyGradientNorm the average length of the gradient of the policy, before clipping
 * @param valueGradientNorm the average length of the gradient of the value network, before clipping
 * @param policyUpdates how many times the policy was changed. Fewer than epochs times minibatches if the target KL
 *        stopped it
 */
public record LearningReport(int round, long totalSteps, double policyLoss, double valueLoss, double entropy,
        double approximateKl, double clipShare, double explainedVariance, double policyGradientNorm,
        double valueGradientNorm, int policyUpdates) {
}
