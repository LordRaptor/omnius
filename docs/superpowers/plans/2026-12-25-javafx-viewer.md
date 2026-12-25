# JavaFX Viewer Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** An optional module `omnius-viewer-javafx` with a JavaFX `GenomeView` that draws the same picture as the Swing one.

**Architecture:** The drawing logic of the Swing `GenomeView` moves to `lu.unreal.omnius.viewer.internal` and draws through an interface `Surface`. Swing implements it with `Graphics2D`, the new module with a JavaFX `Canvas`.

**Tech Stack:** Java 25, Gradle 9.9.4, JUnit 6.1.3, JavaFX (compiled against 25, tested with 26).

**Spec:** `docs/superpowers/specs/2026-12-25-javafx-viewer-design.md`

## Global Constraints

- `omnius-core` and `omnius-viewer` get no new dependency. The public Swing API and its behaviour stay as they are.
- JavaFX is `compileOnly`, version 25. Tests use 26 with `-Dglass.platform=headless`.
- No package is in two jars. The internal package is documented as not part of the API.
- The internal package doesn't use `java.awt.Color`, `Font` or `Graphics`, as they load the native code of AWT into a JavaFX app. `java.awt.geom` is fine. Colours are ARGB `int`s.
- Commit messages follow Conventional Commits. Merge commits only, never squash.

## Review Focus

- A simulation ticks for hours while the view is hidden or not in a window: memory stays bounded.
- The view is made and given a brain before JavaFX has started: no exception, and it is drawn once shown.
- Every tick updates the view: the rest of the app is not laid out again each time.
- The view gets no space, or almost none: no exception, and it recovers when it grows.
- An app sets a font or colour to `null`, for example through a binding: the default is used.

---

### Task 1: Share the drawing code

**Files:**
- Move to `omnius-viewer/src/main/java/lu/unreal/omnius/viewer/internal/`: `GenomeLayout.java`, `Placer.java`
- Create there: `package-info.java`, `Surface.java`, `Content.java`, `ContentHolder.java`, `GenomePainter.java`
- Create: `omnius-viewer/src/main/java/lu/unreal/omnius/viewer/GraphicsSurface.java`
- Modify: `omnius-viewer/src/main/java/lu/unreal/omnius/viewer/GenomeView.java`
- Test: move `GenomeLayoutTest.java` to the internal package; in `GenomeViewTest.java`, only imports change

**Interfaces:**
- Produces:

```java
public interface Surface {
    record TextMetrics(double ascent, double descent, double height) { }
    /** A connection: flat ends, round corners. Without dashes if dash is 0; gaps are 0.8 dashes long. */
    void drawLine(Path2D path, double width, double dash, int color);
    void fillShape(Path2D path, int color);
    void outlineShape(Path2D path, double width, int color);
    void fillCircle(double x, double y, double radius, int color);
    void outlineCircle(double x, double y, double radius, double width, int color);
    /** A box with corners of the given diameter, and a border 1 wide. */
    void drawBox(double x, double y, double width, double height, double corner, int fill, int border);
    double fontSize();
    TextMetrics textMetrics(double fontSize);
    double textWidth(String text, double fontSize);
    /** Writes with the start of the baseline at a point. */
    void drawText(String text, double x, double y, double fontSize, int color);
}
public record Content(Genome genome, double[] values, List<String> inputLabels, List<String> outputLabels, boolean showDisabled)
public final class ContentHolder { // thread-safe; same checks and messages as today
    Content get(); void showGenome(Genome); void showBrain(Brain); void clear();
    void setInputLabels(List<String>); void setOutputLabels(List<String>); void setShowDisabled(boolean);
}
public final class GenomePainter { // belongs to one thread
    public static final int BACKGROUND = 0xFFFAFAF8, FOREGROUND = 0xFF2B3440;
    /** What the picture depends on besides the content. The font is only compared. */
    public record Style(double width, double height, Object font, int background, int foreground) { }
    /** @return whether the connections and labels have to be drawn again */
    public boolean prepare(Content shown, Style style, Surface surface);
    public void drawConnectionsAndLabels(Surface surface);
    public void drawNodes(Surface surface); // with the text box of the node under the mouse
    /** @return whether another node is under the mouse than before */
    public boolean pointAt(double x, double y);
    public boolean pointAway();
    public GenomeLayout layout(); public Placement placement();
    public static List<String> describe(Content shown, int node);
}
```

- [ ] **Step 1:** Run `./gradlew :omnius-viewer:screenshots`, copy `docs/images/viewer-*.png` to the scratchpad as the baseline, and restore the committed files.
- [ ] **Step 2:** Move the code. The Swing view keeps its backdrop image, scale handling and Javadoc.
- [ ] **Step 3:** Run `./gradlew :omnius-viewer:build`. Expected: passes without a changed assertion.
- [ ] **Step 4:** Draw the screenshots again and compare them with `cmp`. Expected: identical to the baseline.
- [ ] **Step 5:** Commit: `refactor: separate the drawing of genomes from Swing`

### Task 2: The JavaFX view

**Files:**
- Modify: `settings.gradle`, `build.gradle` (a shared function for the JavaFX jar of the current system)
- Create: `omnius-viewer-javafx/build.gradle` (`java-library`, `maven-publish`, sources and Javadoc jars)
- Create in `omnius-viewer-javafx/src/main/java/lu/unreal/omnius/viewer/javafx/`: `GenomeView.java`, `CanvasSurface.java`
- Test: `omnius-viewer-javafx/src/test/java/lu/unreal/omnius/viewer/javafx/GenomeViewTest.java`, `BeforeStartTest.java` (starts its own JVM), `FxThread.java` (helper), `Screenshot.java`

**Interfaces:**
- Consumes: everything Task 1 produces.
- Produces: `public final class GenomeView extends Region` with `showGenome(Genome)`, `showBrain(Brain)`, `clear()`, `setInputLabels(List<String>)`, `setOutputLabels(List<String>)`, `setShowDisabled(boolean)`, and the properties `font` (`ObjectProperty<Font>`), `backgroundColor` and `foregroundColor` (`ObjectProperty<Color>`).

**Decisions:**
- The two canvases are in an inner, unmanaged `Region` that draws in `layoutChildren`. JavaFX then draws at most once per frame, and doesn't lay out the parents again.
- A change from another thread calls `Platform.runLater` only if no call is waiting. If JavaFX hasn't started (`IllegalStateException`), nothing is scheduled, as the first layout draws the latest content anyway.
- The preferred size is 640 × 480, the smallest is 0, and there is no largest. Padding is respected.

- [ ] **Step 1:** Write the failing tests, each on a snapshot of a `Scene`: `isEmptyWithoutAGenome`, `colourShowsTheSign`, `nodesShowTheValuesOfABrain`, `disabledConnectionsCanBeHidden`, `labelsAreDrawn`, `labelsMustFitTheGenome`, `pointingDescribesANode` (the picture changes on `MOUSE_MOVED` and is restored on `MOUSE_EXITED`), `followsItsSize`, `respectsPadding`, `linesStandOutFromADarkBackground`, `clearingLeavesNothing`.
- [ ] **Step 2:** Write the failing tests for threads and the Review Focus: `otherThreadsCanChangeEverything`, `aFastSimulationSkipsFrames` (while the JavaFX thread is held, 100,000 calls of `showBrain` leave one task and the last values are shown), `updatesDoNotLayOutTheParentAgain`, `aHiddenViewNeedsLittleMemory`, `tinySizesCanBeDrawn`, `nullMeansTheDefault`, and `BeforeStartTest`.
- [ ] **Step 3:** Run `./gradlew :omnius-viewer-javafx:test`. Expected: fails, as `GenomeView` is missing.
- [ ] **Step 4:** Implement both classes, run the tests again. Expected: all pass.
- [ ] **Step 5:** Draw a picture with `./gradlew :omnius-viewer-javafx:screenshots` to `docs/images/viewer-javafx.png` and compare it by eye with `viewer-memory.png`.
- [ ] **Step 6:** Check the published module: `./gradlew :omnius-viewer-javafx:generatePomFileForMavenPublication`. Expected: the POM lists `omnius-viewer` and no `org.openjfx`. `./gradlew :omnius-viewer:dependencies --configuration runtimeClasspath` lists no `org.openjfx`.
- [ ] **Step 7:** Commit: `feat: add a viewer for JavaFX`

### Task 3: Release and README

**Files:**
- Modify: `.releaserc.json` (asset `omnius-viewer-javafx/build/libs/*.jar`), `README.md`, `omnius-examples/build.gradle`, `omnius-examples/src/test/java/lu/unreal/omnius/examples/ReadmeTest.java`

- [ ] **Step 1:** Add a whole JavaFX program to the Viewer section of the README, and let `ReadmeTest` compile but not run it. The JavaFX jars are only on the test classpath of the examples.
- [ ] **Step 2:** Update the README: all three ways to get Omnius, with JavaFX 25 or later added by the app; the module list; the release section.
- [ ] **Step 3:** Run `./gradlew build`. Expected: passes.
- [ ] **Step 4:** Commit: `docs: explain the JavaFX viewer`

### Task 4: Review and pull request

- [ ] **Step 1:** Have a fresh reviewer check the whole branch, and fix what is real.
- [ ] **Step 2:** Push, open the pull request, and get CI green. If JavaFX can't draw headless on Ubuntu, run the build there with `xvfb-run`.
