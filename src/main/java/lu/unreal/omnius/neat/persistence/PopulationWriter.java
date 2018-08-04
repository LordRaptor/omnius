package lu.unreal.omnius.neat.persistence;

import java.io.Closeable;
import java.io.Flushable;
import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.Charset;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import lu.unreal.omnius.neat.population.Population;

public class PopulationWriter implements Closeable, Flushable {

  static final String SEPERATOR = "EOL";

  private final OutputStreamWriter writer;
  private boolean closed = false;
  private final Gson gson;

  public PopulationWriter(OutputStream outstream) {
    this.writer = new OutputStreamWriter(outstream, Charset.forName("UTF-8"));
    gson = new GsonBuilder()
        .setPrettyPrinting()
        .serializeSpecialFloatingPointValues()
        .create();
  }

  public void write(Population population) throws IOException {
    if (closed) {
      throw new IOException("Stream closed");
    }
    String json = gson.toJson(population);

    writer.write(json);
    writer.write("\n");
    writer.write(SEPERATOR);

  }

  @Override
  public void flush() throws IOException {
    writer.flush();
  }

  @Override
  public void close() throws IOException {
    closed = true;
    writer.close();
  }

}
