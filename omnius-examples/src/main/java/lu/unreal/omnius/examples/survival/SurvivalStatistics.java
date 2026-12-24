package lu.unreal.omnius.examples.survival;

/**
 * What happened in a world so far, and how its creatures are now.
 *
 * @param tick how many ticks have passed
 * @param population the living creatures
 * @param births the children born so far
 * @param deaths the creatures that starved so far
 * @param newcomers the random creatures added so far because too few were left, not counting the first ones
 * @param foodEaten the pieces of food eaten so far
 * @param deepestGeneration the longest line of ancestors of a living creature; random creatures have 0
 * @param averageConnections the average number of connections in the living creatures' genomes, or 0 without creatures
 */
public record SurvivalStatistics(long tick, int population, long births, long deaths, long newcomers, long foodEaten,
        int deepestGeneration, double averageConnections) { }
