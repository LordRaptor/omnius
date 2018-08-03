package lu.unreal.omnius.neat.population;

import com.google.common.collect.HashBasedTable;
import com.google.common.collect.Table;

public class InnovationGenerator {

  private Table<Integer, Integer, Integer> innovationTable = HashBasedTable.create();

  private int innovationNumber = 0;
  private int speciesNumber = 0;
  private int nodeNumber = 0;

  public void reset() {
    innovationTable.clear();
  }

  public int getNextInnovationNumber(int source, int target) {
    if (innovationTable.contains(source, target)) {
      return innovationTable.get(source, target);
    }

    innovationTable.put(source, target, innovationNumber);

    return innovationNumber++;
  }

  public int getNextSpeciesNumber() {
    return speciesNumber++;
  }

  public int getNextNodeNumber() {
    return nodeNumber++;
  }

  @Override
  public String toString() {
    StringBuilder builder = new StringBuilder();
    builder.append("InnovationGenerator [innovationNumber=");
    builder.append(innovationNumber);
    builder.append(", speciesNumber=");
    builder.append(speciesNumber);
    builder.append(", nodeNumber=");
    builder.append(nodeNumber);
    builder.append("]");
    return builder.toString();
  }

}
