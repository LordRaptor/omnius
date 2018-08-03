package lu.unreal.omnius.neat;

import java.util.HashSet;
import java.util.Set;
import java.util.TreeSet;

import com.google.common.collect.HashMultimap;
import com.google.common.collect.Multimap;

import lu.unreal.omnius.neat.genome.ConnectionGene;
import lu.unreal.omnius.neat.genome.Genome;

public class GenomeHelper {

  public static boolean hasCycle(Genome genome) {
    // Create connection map to avoid looping more than once over the
    // connections
    Multimap<Integer, ConnectionGene> connectionMap = HashMultimap.create();
    for (ConnectionGene c : genome.getConnections().values()) {
      if (c.isExpressed()) {
        connectionMap.put(c.getSourceNode(), c);
      }
    }

    Set<Integer> whiteSet = new TreeSet<>();
    Set<Integer> graySet = new TreeSet<>();
    Set<Integer> blackSet = new TreeSet<>();

    genome.getNodes().stream()
        .forEach(n -> whiteSet.add(n.getId()));

    while (!whiteSet.isEmpty()) {
      Integer current = whiteSet.iterator().next();
      if (dfs(current, whiteSet, graySet, blackSet, connectionMap)) {
        return true;
      }

    }

    return false;

  }

  public static boolean hasDuplicateConnections(Genome g) {
    return new HashSet<>(g.getConnections().values()).size() != g.getConnections().size();
  }

  private static boolean dfs(Integer current, Set<Integer> whiteSet, Set<Integer> graySet, Set<Integer> blackSet,
      Multimap<Integer, ConnectionGene> connectionMap) {
    move(current, whiteSet, graySet);

    for (ConnectionGene c : connectionMap.get(current)) {
      Integer target = c.getTargetNode();
      if (blackSet.contains(target)) {
        continue;
      }
      if (graySet.contains(target)) {
        return true;
      }
      if (dfs(target, whiteSet, graySet, blackSet, connectionMap)) {
        return true;
      }
    }

    move(current, graySet, blackSet);

    return false;
  }

  private static void move(Integer current, Set<Integer> source, Set<Integer> target) {
    source.remove(current);
    target.add(current);
  }
}
