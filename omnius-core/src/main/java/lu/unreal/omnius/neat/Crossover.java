package lu.unreal.omnius.neat;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lu.unreal.omnius.genome.ConnectionGene;
import lu.unreal.omnius.genome.Genome;
import lu.unreal.omnius.genome.NodeGene;
import lu.unreal.omnius.genome.NodeType;

/**
 * Combines the genes of two genomes, which must use the numbers of one history. Takes time in proportion to the size
 * of the parents, except when their genes would form loops without memory.
 */
final class Crossover {
    private final Settings settings;
    private final SeededRandom random;

    Crossover(Settings settings, SeededRandom random) {
        this.settings = settings;
        this.random = random;
    }

    Genome cross(Genome first, Genome second, Dominance dominance) {
        List<ConnectionGene> a = first.connections();
        List<ConnectionGene> b = second.connections();
        var genes = new ArrayList<ConnectionGene>(Math.max(a.size(), b.size()));
        // If weights are never averaged, no number is drawn, so that the same seed gives the same as before that existed.
        boolean average = settings.averageWeightsProbability() > 0
                && random.nextDouble() < settings.averageWeightsProbability();
        // The positions in genes of those that only one parent has, and whose parents they are.
        var unmatched = new BitSet();
        boolean fromFirst = false;
        boolean fromSecond = false;
        int i = 0;
        int j = 0;
        while (i < a.size() || j < b.size()) {
            ConnectionGene one = i < a.size() ? a.get(i) : null;
            ConnectionGene other = j < b.size() ? b.get(j) : null;
            if (one != null && other != null && one.innovation() == other.innovation()) {
                ConnectionGene chosen = average ? mean(one, other) : random.nextBoolean() ? one : other;
                genes.add(inherit(chosen, !one.enabled() || !other.enabled()));
                i++;
                j++;
            } else if (other == null || one != null && one.innovation() < other.innovation()) {
                if (inherits(Dominance.FIRST, dominance)) {
                    unmatched.set(genes.size());
                    genes.add(inherit(one, !one.enabled()));
                    fromFirst = true;
                }
                i++;
            } else {
                if (inherits(Dominance.SECOND, dominance)) {
                    unmatched.set(genes.size());
                    genes.add(inherit(other, !other.enabled()));
                    fromSecond = true;
                }
                j++;
            }
        }
        // The genes of one parent, with or without the matching ones, are part of its network and form no loop.
        List<ConnectionGene> connections = !settings.brainKind().memory() && fromFirst && fromSecond
                ? withoutLoops(genes, unmatched)
                : genes;
        return Genome.of(first.brainKind(), nodes(first, second, dominance, connections), connections);
    }

    /** {@return the first gene with the mean of both weights; halved first, as the sum can be too large for a double} */
    private static ConnectionGene mean(ConnectionGene one, ConnectionGene other) {
        return new ConnectionGene(one.innovation(), one.source(), one.target(), one.weight() / 2 + other.weight() / 2,
                one.enabled());
    }

    private boolean inherits(Dominance parent, Dominance dominance) {
        return dominance == Dominance.NEITHER ? random.nextBoolean() : dominance == parent;
    }

    /** {@return the gene for the child, given whether it is disabled in a parent} */
    private ConnectionGene inherit(ConnectionGene gene, boolean disabledInAParent) {
        boolean enabled = !disabledInAParent || random.nextDouble() >= settings.keepDisabledProbability();
        return enabled == gene.enabled() ? gene : new ConnectionGene(gene.innovation(), gene.source(), gene.target(),
                gene.weight(), enabled);
    }

    private List<NodeGene> nodes(Genome first, Genome second, Dominance dominance,
            List<ConnectionGene> connections) {
        var used = new HashSet<Integer>();
        for (ConnectionGene connection : connections) {
            used.add(connection.source());
            used.add(connection.target());
        }
        List<NodeGene> a = first.nodes();
        List<NodeGene> b = second.nodes();
        var nodes = new ArrayList<NodeGene>(Math.max(a.size(), b.size()));
        int i = 0;
        int j = 0;
        while (i < a.size() || j < b.size()) {
            NodeGene one = i < a.size() ? a.get(i) : null;
            NodeGene other = j < b.size() ? b.get(j) : null;
            NodeGene node;
            if (one != null && other != null && one.id() == other.id()) {
                boolean takeFirst = dominance == Dominance.FIRST || dominance == Dominance.NEITHER
                        && (one.activation() == other.activation() && one.keep() == other.keep()
                                || random.nextBoolean());
                node = takeFirst ? one : other;
                i++;
                j++;
            } else if (other == null || one != null && one.id() < other.id()) {
                node = one;
                i++;
            } else {
                node = other;
                j++;
            }
            if (node.type() != NodeType.HIDDEN || used.contains(node.id())) {
                nodes.add(node);
            }
        }
        return nodes;
    }

    /**
     * Skips genes that would close a loop. The matching genes are all kept, as they alone form none; the unmatched
     * ones are then added in the order of their numbers, each unless it closes a loop with those before it.
     */
    private static List<ConnectionGene> withoutLoops(List<ConnectionGene> genes, BitSet unmatched) {
        Set<Integer> looping = onOrBehindLoops(genes);
        if (looping.isEmpty()) {
            return genes;
        }
        // Only a gene between two of these nodes can be part of a loop.
        var targets = new HashMap<Integer, List<Integer>>();
        for (int i = 0; i < genes.size(); i++) {
            ConnectionGene gene = genes.get(i);
            if (!unmatched.get(i) && looping.contains(gene.source()) && looping.contains(gene.target())) {
                targets.computeIfAbsent(gene.source(), id -> new ArrayList<>()).add(gene.target());
            }
        }
        var kept = new ArrayList<ConnectionGene>(genes.size());
        for (int i = 0; i < genes.size(); i++) {
            ConnectionGene gene = genes.get(i);
            if (unmatched.get(i) && looping.contains(gene.source()) && looping.contains(gene.target())) {
                if (reaches(targets, gene.target(), gene.source())) {
                    continue;
                }
                targets.computeIfAbsent(gene.source(), id -> new ArrayList<>()).add(gene.target());
            }
            kept.add(gene);
        }
        return kept;
    }

    /** Removes nodes without incoming connections until none are left, and returns the ids of the rest. */
    private static Set<Integer> onOrBehindLoops(List<ConnectionGene> genes) {
        var targets = new HashMap<Integer, List<Integer>>();
        var incoming = new HashMap<Integer, Integer>();
        for (ConnectionGene gene : genes) {
            targets.computeIfAbsent(gene.source(), id -> new ArrayList<>()).add(gene.target());
            incoming.merge(gene.target(), 1, Integer::sum);
        }
        var ready = new ArrayDeque<Integer>();
        for (int source : targets.keySet()) {
            if (!incoming.containsKey(source)) {
                ready.add(source);
            }
        }
        // The order in which nodes are taken doesn't change which of them are left.
        while (!ready.isEmpty()) {
            for (int target : targets.getOrDefault(ready.remove(), List.of())) {
                if (incoming.merge(target, -1, Integer::sum) == 0) {
                    incoming.remove(target);
                    ready.add(target);
                }
            }
        }
        return incoming.keySet();
    }

    private static boolean reaches(Map<Integer, List<Integer>> targets, int from, int to) {
        var seen = new HashSet<Integer>();
        var open = new ArrayDeque<Integer>();
        open.add(from);
        while (!open.isEmpty()) {
            int node = open.remove();
            if (node == to) {
                return true;
            }
            for (int target : targets.getOrDefault(node, List.of())) {
                if (seen.add(target)) {
                    open.add(target);
                }
            }
        }
        return false;
    }
}
