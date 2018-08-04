package lu.unreal.omnius.neat.persistence;

import java.io.BufferedReader;
import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.Charset;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import lu.unreal.omnius.neat.genome.Genome;

public class GenomeReader implements Closeable {
  private final BufferedReader reader;
  private boolean closed = false;
  private final Gson gson;

  public GenomeReader(InputStream instream) {
    this.reader = new BufferedReader(new InputStreamReader(instream, Charset.forName("UTF-8")));
    gson = new GsonBuilder()
        .setPrettyPrinting()
        .serializeSpecialFloatingPointValues()
        .create();
  }

  public Genome readGenome() throws IOException {
    if (closed) {
      throw new IOException("Stream closed");
    }

    StringBuilder stringBuilder = new StringBuilder();

    String line = null;
    while ((line = reader.readLine()) != null && !PopulationWriter.SEPERATOR.equalsIgnoreCase(line)) {
      stringBuilder.append(line);
    }

    if (stringBuilder.length() > 0) {
      return gson.fromJson(stringBuilder.toString(), Genome.class);
    }
    return null;
  }

  @Override
  public void close() throws IOException {
    closed = true;
    reader.close();
  }

}
