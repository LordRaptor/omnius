package lu.unreal.omnius.ppo;

/** How a game stands after a step. */
public enum StepEnd {
    /** It goes on. */
    RUNNING,
    /** It is over, for example because the player died. Nothing more could be won or lost. */
    ENDED,
    /**
     * It was stopped although it could have gone on, for example at a time limit. What it would still have brought is
     * estimated from the last observation.
     */
    CUT_OFF
}
