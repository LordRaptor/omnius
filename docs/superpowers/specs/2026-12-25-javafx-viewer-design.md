# JavaFX viewer

Status: approved by the owner on 2026-12-25.

Items marked **(call)** were settled by Claude, not by the owner.

## Intent

The owner is building an artificial-life simulation with a JavaFX user interface and wants to show the networks of its creatures there. Whoever doesn't use JavaFX must not have to import it.

## Goals

- A JavaFX node that shows a genome or a running brain, and fits into an app's layout like any other node.
- The same picture as the Swing view: layout, colours, arrowheads, labels, text when pointing at a node.
- `omnius-core` and `omnius-viewer` get no new dependency, and the public Swing API and its behaviour stay as they are.

## Non-goals **(call)**

- A standalone JavaFX window like `GenomeWindow`: the app has its own.
- Styling through CSS, zooming, dragging or selecting nodes.
- Moving the example programs to JavaFX.

## Approaches considered

| | Idea | Trade-off |
|---|---|---|
| **A. One set of drawing code, two thin adapters (picked)** | The drawing goes through a small interface, implemented for Swing and for JavaFX | Refactors the working Swing view |
| B. A separate JavaFX painter | Only the layout is shared | A few hundred lines of similar code to keep in step |
| C. Swing paints an image, JavaFX shows it | Least code | Software drawing and a full copy for each update; text doesn't match the app |

The owner picked A. `SwingNode` was ruled out, as it runs two user interface threads in one app.

## Design

| Module | Package | Contents |
|---|---|---|
| `omnius-viewer` | `lu.unreal.omnius.viewer` | `GenomeView` and `GenomeWindow`, as today |
| `omnius-viewer` | `lu.unreal.omnius.viewer.internal` | Shared, and documented as not part of the API: layout, what to show, drawing, finding the node under the mouse, and the drawing interface |
| `omnius-viewer-javafx` (new, released) | `lu.unreal.omnius.viewer.javafx` | `GenomeView` for JavaFX |

The new module depends on `omnius-viewer`. Swing is part of the JDK, so this adds only a small jar. No package is in two jars, so the module path works too.

**The JavaFX `GenomeView`** is a resizable `Region`:

- It has the methods of the Swing view: `showGenome`, `showBrain`, `clear`, `setInputLabels`, `setOutputLabels`, `setShowDisabled`, with the same checks and exceptions.
- Those can be called from any thread, also before JavaFX has started. `showBrain` copies the values, so it is called from the thread that ticks the brain. At most one redraw waits at a time, so a fast simulation skips frames instead of filling the queue of JavaFX.
- Font, background colour and foreground colour are JavaFX properties, used on the JavaFX thread. Lines get lighter on a dark background, as in Swing.
- It draws on two canvases: connections and labels below, nodes and the text box above. New values only redraw the upper one.

**JavaFX itself** is `compileOnly` **(call)**: the app brings its own version, 25 or later, as a JavaFX app does anyway. The module is compiled against 25, the oldest version supported.

**Release:** the module is published to GitHub Packages like the other two, and its jars join the GitHub release. As JavaFX is `compileOnly`, the published module doesn't list it as a dependency; the README says that the app must add `javafx-graphics` itself, for all three ways to get Omnius. The change is a `feat:`, so the next release is a minor version.

## How we know it works

- The existing Swing tests pass. They may only change where they use classes that moved. The pictures from the `screenshots` task are the same before and after.
- Tests of the JavaFX view cover drawing, labels, resizing, pointing, dark backgrounds, calls from other threads, and skipping of frames.
- They run without a screen, using the headless mode of JavaFX 26 (`-Dglass.platform=headless`). It is a prototype, and drawing a `Canvas` with it is unconfirmed, so this is tried first. If it fails, CI uses a virtual screen (`xvfb`).
- The runtime dependencies of `omnius-core` and `omnius-viewer` contain no JavaFX.
- The owner reviews a picture of the JavaFX view.

## Left to the builder

The shape of the drawing interface, class names in the internal package, property names, and how the README example is tested.
