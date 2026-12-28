package lu.unreal.omnius.training;

import java.lang.reflect.UndeclaredThrowableException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;
import lu.unreal.omnius.genome.Genome;
import lu.unreal.omnius.internal.SaveWriter;
import lu.unreal.omnius.internal.SavedObject;
import lu.unreal.omnius.neat.Dominance;
import lu.unreal.omnius.neat.Neat;
import lu.unreal.omnius.neat.SeededRandom;
import lu.unreal.omnius.neat.Strategies;
import lu.unreal.omnius.save.SaveFormatException;
import lu.unreal.omnius.species.BehaviourDistance;
import lu.unreal.omnius.species.Speciation;
import lu.unreal.omnius.species.Species;

/**
 * Trains a population of genomes generation by generation, as in the NEAT paper. Each call of {@link #evolve} or
 * {@link #evolveTogether} scores the current generation and breeds the next one from it:
 *
 * <ol>
 * <li>The genomes are grouped into species of similar ones. By default only their genes count, but the settings can add
 * their {@linkplain TrainerSettings.Builder#behaviour behaviour}.
 * <li>Each species gets a share of the next generation in proportion to the average score of its members, measured
 * from the lowest score of the whole generation. So new ideas compete within their species first, and a species
 * that scores too low dies out. Species and populations that stopped improving are held back, see
 * {@link TrainerSettings}.
 * <li>The best member of a large enough species survives unchanged, or as many as
 * {@link TrainerSettings.Builder#elitesPerSpecies} says. The rest of its share are children of the members that the
 * {@link Selection} chooses.
 * </ol>
 *
 * <p>The same settings, seed and scores always give the same generations, with one thread or many.
 *
 * <p>Not thread-safe: only one thread may use a trainer, or its {@link Neat}, at a time.
 */
public final class Trainer {
    private static final String FORMAT = "omnius-trainer";
    private static final int FORMAT_VERSION = 2;

    private final Neat neat;
    private final TrainerSettings settings;
    private final Speciation speciation;
    private int generation;
    private List<Genome> genomes;
    /** The history of each living species, by id. */
    private List<Progress> progress = List.of();
    private int generationsWithoutImprovement;
    /** The best genome so far, or {@code null} before the first generation was scored. */
    private Genome best;
    private double bestScore;
    /** Whether the next generation is being bred. This stays true if the selection or a strategy fails. */
    private boolean midGeneration;

    private Trainer(Neat neat, TrainerSettings settings, Speciation speciation, List<Genome> genomes) {
        this.neat = neat;
        this.settings = settings;
        this.speciation = speciation;
        this.genomes = List.copyOf(genomes);
    }

    /**
     * Starts training with a population of {@linkplain Neat#newGenome() new genomes}.
     *
     * @param neat creates and breeds the genomes; the trainer keeps using it
     * @param settings how to train
     * @return the new trainer
     * @throws IllegalArgumentException if an argument is {@code null}, or the species threshold is to be adjusted and
     *         starts below its minimum
     */
    public static Trainer create(Neat neat, TrainerSettings settings) {
        var speciation = speciation(neat, settings);
        var first = new ArrayList<Genome>(settings.populationSize());
        for (int i = 0; i < settings.populationSize(); i++) {
            first.add(neat.newGenome());
        }
        return new Trainer(neat, settings, speciation, first);
    }

    /**
     * Starts training with genomes that exist already, such as the champion of an earlier training or the creatures of a
     * simulation. They form the first generation, unchanged and in the given order. If there are fewer than
     * {@link TrainerSettings#populationSize()}, {@linkplain Neat#mutate mutated} copies of them, of one after the other in
     * turn, fill the other places.
     *
     * <p>The genomes must match the numbers of the given {@link Neat}, so use the one that created them: that of the earlier
     * trainer, for example, or a saved one that was loaded. If an earlier trainer used it, stop using that trainer. If it is
     * lost, make a new one with {@link Neat#create(lu.unreal.omnius.neat.Settings, long, java.util.Collection)}.
     *
     * <p>Everything else starts anew: generation 0, no best genome, and species without a history, whose
     * threshold starts at the {@linkplain lu.unreal.omnius.neat.Settings#compatibilityThreshold() one of the Neat}. As scorers get their
     * random numbers by the seed of the Neat and the generation, they get the same ones again as in the first generations of
     * an earlier trainer with the same Neat.
     *
     * @param neat breeds the genomes; the trainer keeps using it
     * @param settings how to train
     * @param genomes the genomes to start with, at least one and at most as many as the population size
     * @return the new trainer
     * @throws IllegalArgumentException if an argument or a genome is {@code null}, there are no genomes or too many, a genome
     *         doesn't match the Neat, or the species threshold is to be adjusted and starts below its minimum
     * @throws IllegalStateException if a mutated copy needs a new number and there are none left
     */
    public static Trainer create(Neat neat, TrainerSettings settings, List<Genome> genomes) {
        var speciation = speciation(neat, settings);
        if (genomes == null) {
            throw new IllegalArgumentException("genomes must not be null");
        }
        var first = new ArrayList<>(genomes);
        int given = first.size();
        if (given == 0 || given > settings.populationSize()) {
            throw new IllegalArgumentException("there must be 1 to " + settings.populationSize()
                    + " genomes, as many as populationSize at most: " + given);
        }
        for (int i = 0; i < given; i++) {
            check(neat, first.get(i), "genomes[" + i + "]");
        }
        for (int i = given; i < settings.populationSize(); i++) {
            first.add(neat.mutate(first.get(i % given)));
        }
        return new Trainer(neat, settings, speciation, first);
    }

    private static Speciation speciation(Neat neat, TrainerSettings settings) {
        if (neat == null) {
            throw new IllegalArgumentException("neat must not be null");
        }
        if (settings == null) {
            throw new IllegalArgumentException("settings must not be null");
        }
        return Speciation.create(neat, settings.speciation(), settings.behaviour());
    }

    /**
     * Loads a trainer that {@link #toJson} saved, together with its {@link Neat}. With the same scores, it continues
     * exactly as the saved one would have.
     *
     * @param json the JSON text
     * @return the trainer
     * @throws IllegalArgumentException if the text is {@code null}
     * @throws SaveFormatException if the text is not a valid trainer document, or the trainer used a
     *         {@link Selection} that is not one of the {@link Selections} or a {@link BehaviourDistance}; load it with
     *         {@link #fromJson(String, Selection)} or {@link #fromJson(String, Selection, BehaviourDistance)} then. If its
     *         Neat had {@link Strategies} of its own, use
     *         {@link #fromJson(String, Selection, BehaviourDistance, Strategies)}
     */
    public static Trainer fromJson(String json) {
        return read(json, null, null, null);
    }

    /**
     * Loads a trainer that {@link #toJson} saved, and lets it choose parents with the given selection instead of the
     * saved one. A {@link Selection} of your own is code and not part of the document, so pass it here again.
     *
     * @param json the JSON text
     * @param selection how parents are chosen from now on
     * @return the trainer
     * @throws IllegalArgumentException if an argument is {@code null}
     * @throws SaveFormatException if the text is not a valid trainer document, or the trainer used a
     *         {@link BehaviourDistance} or {@link Strategies} of its own; load it with
     *         {@link #fromJson(String, Selection, BehaviourDistance)} or
     *         {@link #fromJson(String, Selection, BehaviourDistance, Strategies)} then
     */
    public static Trainer fromJson(String json, Selection selection) {
        if (selection == null) {
            throw new IllegalArgumentException("selection must not be null");
        }
        return read(json, selection, null, null);
    }

    /**
     * Loads a trainer that {@link #toJson} saved, and lets it use the given behaviour distance. That is code and not part of
     * the document, so pass it here again. With the same function and weight, and the same scores, the trainer continues
     * exactly as the saved one would have. If the function uses inputs that you recorded, save and load those yourself.
     *
     * <p>What you pass counts from now on, whatever the saved trainer used: another function or weight, one where there was
     * none, or {@link BehaviourDistance#none()} to go on without.
     *
     * @param json the JSON text
     * @param selection how parents are chosen from now on, or {@code null} for the saved selection
     * @param behaviour what the behaviour of genomes adds to their distance from now on
     * @return the trainer
     * @throws IllegalArgumentException if the text or the behaviour distance is {@code null}
     * @throws SaveFormatException if the text is not a valid trainer document, or no selection is given and the trainer
     *         used one that is not one of the {@link Selections}, or its Neat had {@link Strategies} of its own; load it with
     *         {@link #fromJson(String, Selection, BehaviourDistance, Strategies)} then
     */
    public static Trainer fromJson(String json, Selection selection, BehaviourDistance behaviour) {
        checkBehaviour(behaviour);
        return read(json, selection, behaviour, null);
    }

    /**
     * Loads a trainer that {@link #toJson} saved, and lets its {@link Neat} use the given strategies. These are code and not
     * part of the document, so pass them here again. With the same code and weight, and the same scores, the trainer
     * continues exactly as the saved one would have.
     *
     * <p>What you pass counts from now on, whatever the saved trainer used.
     *
     * @param json the JSON text
     * @param selection how parents are chosen from now on, or {@code null} for the saved selection
     * @param behaviour what the behaviour of genomes adds to their distance from now on;
     *        {@link BehaviourDistance#none()} if nothing
     * @param strategies how the Neat mutates and crosses genomes from now on; {@link Strategies#standard()} if as usual
     * @return the trainer
     * @throws IllegalArgumentException if the text, the behaviour distance or the strategies are {@code null}
     * @throws SaveFormatException if the text is not a valid trainer document, or no selection is given and the trainer
     *         used one that is not one of the {@link Selections}
     */
    public static Trainer fromJson(String json, Selection selection, BehaviourDistance behaviour,
            Strategies strategies) {
        checkBehaviour(behaviour);
        if (strategies == null) {
            throw new IllegalArgumentException("strategies must not be null; Strategies.standard() has none of your own");
        }
        return read(json, selection, behaviour, strategies);
    }

    private static void checkBehaviour(BehaviourDistance behaviour) {
        if (behaviour == null) {
            throw new IllegalArgumentException("behaviour must not be null; BehaviourDistance.none() turns it off");
        }
    }

    /**
     * Loads a trainer with the given selection, or with the saved one if that is {@code null}. If the behaviour distance is
     * {@code null}, the saved trainer must not have any; the same goes for the strategies.
     */
    private static Trainer read(String json, Selection selection, BehaviourDistance behaviour, Strategies strategies) {
        return SavedObject.read(json, FORMAT, FORMAT_VERSION, saved -> {
            Neat neat = saved.document("neat", text -> strategies == null
                    ? Neat.fromJson(text)
                    : Neat.fromJson(text, strategies));
            Speciation speciation = saved.document("speciation", text -> behaviour == null
                    ? Speciation.fromJson(neat, text)
                    : Speciation.fromJson(neat, text, behaviour));
            SavedObject savedSettings = saved.object("settings");
            int elites = saved.version() == 1 ? TrainerSettings.DEFAULT_ELITES
                    : savedSettings.integer("elitesPerSpecies");
            var settings = TrainerSettings.read(savedSettings, elites, selection, speciation.settings(),
                    behaviour == null ? BehaviourDistance.none() : behaviour);
            var trainer = new Trainer(neat, settings, speciation, saved.documents("genomes", Genome::fromJson));
            trainer.readProgress(saved);
            trainer.checkGenomes();
            trainer.checkBest();
            return trainer;
        });
    }

    private void readProgress(SavedObject saved) {
        if (genomes.size() != settings.populationSize()) {
            throw saved.invalid("it has " + genomes.size() + " genomes, but populationSize is "
                    + settings.populationSize());
        }
        generation = saved.integer("generation");
        generationsWithoutImprovement = saved.integer("generationsWithoutImprovement");
        checkCounter(saved, generation, "generation");
        checkCounter(saved, generationsWithoutImprovement, "generationsWithoutImprovement");
        progress = saved.objects("speciesProgress", one -> new Progress(one.integer("species"),
                one.number("bestScore"), one.integer("generationsWithoutImprovement")));
        List<Integer> living = speciation.species().stream().map(Species::id).toList();
        if (!progress.stream().map(Progress::species).toList().equals(living)) {
            throw saved.invalid("speciesProgress must list the species " + living + " of the speciation, in order");
        }
        boolean scored = generation > 0;
        if (saved.has("best") != scored || saved.has("bestScore") != scored || living.isEmpty() == scored) {
            throw saved.invalid("best, bestScore and species must be there after the first generation, and only "
                    + "then; generation is " + generation);
        }
        long members = speciation.species().stream().mapToLong(Species::size).sum();
        if (scored && members != settings.populationSize()) {
            throw saved.invalid("the sizes of the species add up to " + members + ", but populationSize is "
                    + settings.populationSize());
        }
        if (scored) {
            best = saved.document("best", Genome::fromJson);
            bestScore = saved.number("bestScore");
        }
        for (Progress one : progress) {
            if (one.bestScore > bestScore) {
                throw saved.invalid("the bestScore of species " + one.species + " is above the one of all, "
                        + bestScore + ": " + one.bestScore);
            }
            checkCounter(saved, one.generationsWithoutImprovement,
                    "generationsWithoutImprovement of species " + one.species);
        }
    }

    /** Rejects values that are impossible or could not be counted up any more. */
    private static void checkCounter(SavedObject saved, int value, String name) {
        if (value < 0 || value == Integer.MAX_VALUE) {
            throw saved.invalid(name + " must be at least 0 and below " + Integer.MAX_VALUE + ": " + value);
        }
    }

    /**
     * Saves everything about this trainer as a JSON object, its {@link Neat} included. The object can be part of a
     * larger JSON document. Call this between generations, not while one is being scored.
     *
     * <p>A {@link Selection} that is not one of the {@link Selections} can't be saved and has to be passed to
     * {@link #fromJson(String, Selection)} again. Of a {@link BehaviourDistance}, only the weight is saved, and it has to
     * be passed to {@link #fromJson(String, Selection, BehaviourDistance)} again. {@link Strategies} of your own go to
     * {@link #fromJson(String, Selection, BehaviourDistance, Strategies)}.
     *
     * @return the JSON text, for {@link #fromJson(String)}
     * @throws IllegalStateException if a selection or strategy failed, or if {@link Neat#forgetExcept} was called on the Neat of this
     *         trainer and numbers it needs are gone
     */
    public String toJson() {
        checkBetweenGenerations();
        requireKnownNumbers(() -> {
            checkNextGeneration();
            checkBest();
        });
        int version = settings.elitesPerSpecies() == TrainerSettings.DEFAULT_ELITES ? 1 : FORMAT_VERSION;
        return SaveWriter.document(FORMAT, version, out -> {
            out.document("neat", neat.toJson());
            out.object("settings", settings::write);
            out.integer("generation", generation);
            out.integer("generationsWithoutImprovement", generationsWithoutImprovement);
            if (best != null) {
                out.number("bestScore", bestScore);
                out.document("best", best.toJson());
            }
            out.document("speciation", speciation.toJson());
            out.objects("speciesProgress", progress, (to, one) -> {
                to.integer("species", one.species);
                to.number("bestScore", one.bestScore);
                to.integer("generationsWithoutImprovement", one.generationsWithoutImprovement);
            });
            out.documents("genomes", genomes.stream().map(Genome::toJson).toList());
        });
    }

    private void checkBetweenGenerations() {
        if (midGeneration) {
            throw new IllegalStateException("the trainer is in the middle of a generation, and can't be used any more "
                    + "if its selection, crossover or mutation failed");
        }
    }

    /**
     * Turns the rejection of a genome that this trainer holds into an {@link IllegalStateException}, as only
     * {@link Neat#forgetExcept} can cause it.
     */
    private static void requireKnownNumbers(Runnable check) {
        try {
            check.run();
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("the Neat of this trainer has forgotten numbers that the trainer still "
                    + "needs, so forgetExcept must not be called on it: " + e.getMessage(), e);
        }
    }

    /** Has the Neat check what breeding the next generation needs: the genomes and the species representatives. */
    private void checkNextGeneration() {
        checkGenomes();
        for (Species living : speciation.species()) {
            check(living.representative(), "representative of species " + living.id());
        }
    }

    private void checkGenomes() {
        for (int i = 0; i < genomes.size(); i++) {
            check(genomes.get(i), "genomes[" + i + "]");
        }
    }

    private void checkBest() {
        if (best != null) {
            check(best, "best");
        }
    }

    private void check(Genome genome, String name) {
        check(neat, genome, name);
    }

    private static void check(Neat neat, Genome genome, String name) {
        if (genome == null) {
            throw new IllegalArgumentException(name + " must not be null");
        }
        try {
            neat.distance(genome, genome);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException(name + " was rejected: " + e.getMessage(), e);
        }
    }

    /**
     * Scores the genomes of the current generation one by one, then breeds the next generation. By default, several
     * genomes are scored at the same time on different threads.
     *
     * <p>If scoring fails, the trainer stays as it was, and the call can be repeated. An exception of the scorer is
     * passed on; if there are several, it is the one of the first genome. A checked exception, which scorers in other
     * JVM languages can throw, becomes the cause of an {@link UndeclaredThrowableException}.
     *
     * <p>The function of a {@link BehaviourDistance} is called after scoring. If it fails or gives an invalid signature, the
     * trainer stays as it was as well, but the generation has to be scored again.
     *
     * <p>If the {@link Selection} or one of the {@link Strategies} of the Neat fails, that is passed on too, but the trainer
     * can't be used any more, as it has then partly moved on.
     *
     * @param scorer scores one genome
     * @return what happened in the generation that was scored
     * @throws IllegalArgumentException if the scorer is {@code null}, a score or a behaviour signature is not valid,
     *         or the selection or a
     *         crossover strategy returns something invalid
     * @throws IllegalStateException if the selection or a strategy failed in an earlier call, or the {@link Neat} has forgotten
     *         numbers of the genomes or species representatives because {@link Neat#forgetExcept} was called on it;
     *         the scorer is not called then
     */
    public GenerationReport evolve(Scorer scorer) {
        checkScorer(scorer);
        checkBetweenGenerations();
        requireKnownNumbers(this::checkNextGeneration);
        return advance(scoreEach(scorer));
    }

    /**
     * Scores all genomes of the current generation together, then breeds the next generation.
     *
     * <p>If scoring fails, the trainer stays as it was, and the call can be repeated. An exception of the scorer is
     * passed on.
     *
     * <p>The function of a {@link BehaviourDistance} is called after scoring. If it fails or gives an invalid signature, the
     * trainer stays as it was as well, but the generation has to be scored again.
     *
     * <p>If the {@link Selection} or one of the {@link Strategies} of the Neat fails, that is passed on too, but the trainer
     * can't be used any more, as it has then partly moved on.
     *
     * @param scorer scores a whole generation
     * @return what happened in the generation that was scored
     * @throws IllegalArgumentException if the scorer is {@code null}, does not return one score per genome, a
     *         score is not finite, a behaviour signature is not valid, or the selection or a
     *         crossover strategy returns something invalid
     * @throws IllegalStateException if the selection or a strategy failed in an earlier call, or the {@link Neat} has forgotten
     *         numbers of the genomes or species representatives because {@link Neat#forgetExcept} was called on it;
     *         the scorer is not called then
     */
    public GenerationReport evolveTogether(GroupScorer scorer) {
        checkScorer(scorer);
        checkBetweenGenerations();
        requireKnownNumbers(this::checkNextGeneration);
        double[] scores = scorer.score(genomes, SeededRandom.derived(neat.seed(), generation));
        if (scores == null || scores.length != genomes.size()) {
            throw new IllegalArgumentException("the scorer must return " + genomes.size() + " scores: "
                    + (scores == null ? "null" : "it returned " + scores.length));
        }
        return advance(scores.clone());
    }

    /**
     * The Neat that creates and breeds the genomes.
     *
     * <p>Don't call {@link Neat#forgetExcept} on it. The trainer still needs the numbers of the species
     * representatives, which you can't list, and of the {@link #best} genome. Without them {@link #evolve},
     * {@link #evolveTogether} or {@link #toJson} would throw an {@link IllegalStateException}.
     *
     * @return the Neat this trainer was created with
     */
    public Neat neat() {
        return neat;
    }

    /** {@return the number of the generation to be scored next, starting with 0} */
    public int generation() {
        return generation;
    }

    /** {@return the generation to be scored next; the list cannot be changed} */
    public List<Genome> genomes() {
        return genomes;
    }

    /**
     * The genome with the highest score of all generations so far, the earliest one if there are several.
     *
     * @return the genome
     * @throws IllegalStateException if no generation has been scored yet
     */
    public Genome best() {
        checkScored();
        return best;
    }

    /**
     * The highest score of all generations so far.
     *
     * @return the score of {@link #best()}
     * @throws IllegalStateException if no generation has been scored yet
     */
    public double bestScore() {
        checkScored();
        return bestScore;
    }

    private void checkScored() {
        if (best == null) {
            throw new IllegalStateException("no generation has been scored yet");
        }
    }

    private static void checkScorer(Object scorer) {
        if (scorer == null) {
            throw new IllegalArgumentException("scorer must not be null");
        }
    }

    /**
     * Calls the scorer for every genome. Exceptions are collected instead of thrown on the spot, because a parallel
     * stream would then return while other genomes are still being scored. Genomes after a failed one are skipped.
     */
    private double[] scoreEach(Scorer scorer) {
        int size = genomes.size();
        double[] scores = new double[size];
        var failures = new Throwable[size];
        var firstFailure = new AtomicInteger(size);
        IntStream positions = IntStream.range(0, size);
        (settings.parallel() ? positions.parallel() : positions).forEach(i -> {
            if (i > firstFailure.get()) {
                return;
            }
            try {
                scores[i] = scorer.score(genomes.get(i), SeededRandom.derived(neat.seed(), generation, i));
            } catch (Throwable e) {
                failures[i] = e;
                firstFailure.accumulateAndGet(i, Math::min);
            }
        });
        if (firstFailure.get() < size) {
            switch (failures[firstFailure.get()]) {
                case Error e -> throw e;
                case RuntimeException e -> throw e;
                // Scorers in other JVM languages can throw checked exceptions without declaring them.
                case Throwable e -> throw new UndeclaredThrowableException(e);
            }
        }
        return scores;
    }

    /** Moves on to the next generation. Nothing changes before all scores have been checked. */
    private GenerationReport advance(double[] scores) {
        for (int i = 0; i < scores.length; i++) {
            if (!Double.isFinite(scores[i])) {
                throw new IllegalArgumentException("the score of genome " + i + " must be finite: " + scores[i]);
            }
            // Turns -0.0 into 0.0. The two are equal, but would be sorted as if they were not.
            scores[i] += 0.0;
        }

        int[] speciesIds = speciation.assign(genomes);
        midGeneration = true;
        List<Group> groups = groups(speciesIds, scores);
        int champion = 0;
        for (int i = 1; i < scores.length; i++) {
            if (scores[i] > scores[champion]) {
                champion = i;
            }
        }
        boolean improved = best == null || scores[champion] > bestScore;
        if (improved) {
            best = genomes.get(champion);
            bestScore = scores[champion];
        }
        generationsWithoutImprovement = improved ? 0 : generationsWithoutImprovement + 1;
        progress = groups.stream().map(group -> group.progress).toList();

        var report = new GenerationReport(generation, genomes, Arrays.stream(scores).boxed().toList(),
                groups.stream().map(Group::report).toList(), genomes.get(champion), scores[champion],
                average(scores));
        genomes = breed(breeding(groups), Arrays.stream(scores).min().getAsDouble());
        generation++;
        midGeneration = false;
        return report;
    }

    /** {@return the species of the current generation, by id, with their updated progress} */
    private List<Group> groups(int[] speciesIds, double[] scores) {
        var positions = new TreeMap<Integer, List<Integer>>();
        for (int i = 0; i < speciesIds.length; i++) {
            positions.computeIfAbsent(speciesIds[i], id -> new ArrayList<>()).add(i);
        }
        var groups = new ArrayList<Group>();
        positions.forEach((id, members) -> {
            // The sort is stable, so equal ones stay in the order of their positions.
            members.sort(Comparator.comparingDouble((Integer i) -> scores[i]).reversed());
            double[] sorted = members.stream().mapToDouble(i -> scores[i]).toArray();
            Progress now = progress.stream().filter(earlier -> earlier.species == id).findFirst()
                    .map(earlier -> earlier.after(sorted[0]))
                    .orElse(new Progress(id, sorted[0], 0));
            groups.add(new Group(now, members.stream().map(genomes::get).toList(), sorted));
        });
        return groups;
    }

    /** {@return the species that may have offspring, by id} */
    private List<Group> breeding(List<Group> groups) {
        int populationLimit = settings.populationStagnationLimit();
        if (populationLimit > 0 && generationsWithoutImprovement >= populationLimit) {
            generationsWithoutImprovement = 0;
            return currentlyBest(groups, 2);
        }
        int speciesLimit = settings.speciesStagnationLimit();
        if (speciesLimit == 0) {
            return groups;
        }
        var breeding = new ArrayList<Group>();
        boolean holderFound = false;
        for (Group group : groups) {
            boolean holder = !holderFound && group.progress.bestScore == bestScore;
            holderFound |= holder;
            if (holder || group.progress.generationsWithoutImprovement < speciesLimit) {
                breeding.add(group);
            }
        }
        return breeding.isEmpty() ? currentlyBest(groups, 1) : breeding;
    }

    /** {@return the species with the best scores in this generation, by id; the lower id wins a tie} */
    private static List<Group> currentlyBest(List<Group> groups, int count) {
        return groups.stream()
                .sorted(Comparator.comparingDouble((Group group) -> group.scores[0]).reversed())
                .limit(count)
                .sorted(Comparator.comparingInt(group -> group.progress.species))
                .toList();
    }

    private List<Genome> breed(List<Group> groups, double lowestScore) {
        int[] offspring = offspring(groups, lowestScore);
        var next = new ArrayList<Genome>(settings.populationSize());
        for (int i = 0; i < offspring.length; i++) {
            Group group = groups.get(i);
            int children = offspring[i];
            if (group.members.size() >= settings.eliteMinimumSpeciesSize()) {
                int elites = Math.min(settings.elitesPerSpecies(), Math.min(children, group.members.size()));
                next.addAll(group.members.subList(0, elites));
                children -= elites;
            }
            for (; children > 0; children--) {
                next.add(child(groups, i));
            }
        }
        return List.copyOf(next);
    }

    /**
     * Divides the next generation among the species, in proportion to their average scores above the lowest one.
     * The places left over by rounding down go to the species with the largest remainders, the lower id first if they
     * are equal.
     */
    private int[] offspring(List<Group> groups, double lowestScore) {
        int size = groups.size();
        double[] shares = new double[size];
        for (int i = 0; i < size; i++) {
            // Halved, as the difference of two huge scores can be too large for a double.
            shares[i] = average(Arrays.stream(groups.get(i).scores).map(score -> score / 2 - lowestScore / 2).toArray());
        }
        double highest = Arrays.stream(shares).max().getAsDouble();
        for (int i = 0; i < size; i++) {
            shares[i] = highest == 0 ? 1 : shares[i] / highest;
        }
        double total = Arrays.stream(shares).sum();

        int[] offspring = new int[size];
        long[] remainders = new long[size];
        int left = settings.populationSize();
        for (int i = 0; i < size; i++) {
            double exact = shares[i] / total * settings.populationSize();
            offspring[i] = (int) exact;
            // In steps of 2^-30, so that rounding errors don't make equal remainders differ.
            remainders[i] = Math.round((exact - offspring[i]) * 0x1p30);
            left -= offspring[i];
        }
        IntStream.range(0, size).boxed()
                .sorted(Comparator.comparingLong((Integer i) -> remainders[i]).reversed())
                .limit(left)
                .forEach(i -> offspring[i]++);
        return offspring;
    }

    /** {@return a new child of one of the breeding species} */
    private Genome child(List<Group> groups, int home) {
        SeededRandom random = neat.random();
        Group group = groups.get(home);
        int first = select(group);
        if (group.members.size() == 1 || random.nextDouble() < settings.mutationOnlyProbability()) {
            return neat.mutate(group.members.get(first));
        }
        Group other = group;
        if (groups.size() > 1 && random.nextDouble() < settings.interspeciesProbability()) {
            int position = random.nextInt(groups.size() - 1);
            other = groups.get(position < home ? position : position + 1);
        }
        int second = select(other);
        double firstScore = group.scores[first];
        double secondScore = other.scores[second];
        Dominance dominance = firstScore > secondScore ? Dominance.FIRST
                : firstScore < secondScore ? Dominance.SECOND : Dominance.NEITHER;
        return neat.breed(group.members.get(first), other.members.get(second), dominance);
    }

    private int select(Group group) {
        int chosen = settings.selection().select(group.scores, neat.random());
        if (chosen < 0 || chosen >= group.scores.length) {
            throw new IllegalArgumentException("the selection must return a position below " + group.scores.length
                    + ": " + chosen);
        }
        return chosen;
    }

    private static double average(double[] values) {
        double sum = 0;
        for (double value : values) {
            sum += value;
        }
        if (Double.isFinite(sum)) {
            return sum / values.length;
        }
        // Less exact, but huge values can't add up to infinity.
        double average = 0;
        for (double value : values) {
            average += value / values.length;
        }
        // Rounding can still exceed the range by a hair.
        return Math.clamp(average, -Double.MAX_VALUE, Double.MAX_VALUE);
    }

    /** What is remembered about a species from one generation to the next. */
    private record Progress(int species, double bestScore, int generationsWithoutImprovement) {
        /** {@return the progress after another generation in which the best member had the given score} */
        Progress after(double score) {
            return score > bestScore ? new Progress(species, score, 0)
                    : new Progress(species, bestScore, generationsWithoutImprovement + 1);
        }
    }

    /** A species in the generation that is being scored, with its members and their scores, best first. */
    private record Group(Progress progress, List<Genome> members, double[] scores) {
        SpeciesReport report() {
            return new SpeciesReport(progress.species, scores.length, scores[0], average(scores),
                    progress.generationsWithoutImprovement);
        }
    }
}
