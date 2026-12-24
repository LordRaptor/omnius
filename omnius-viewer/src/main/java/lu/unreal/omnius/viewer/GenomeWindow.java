package lu.unreal.omnius.viewer;

import java.awt.GraphicsEnvironment;
import java.awt.HeadlessException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import javax.swing.JFrame;
import javax.swing.SwingUtilities;
import javax.swing.WindowConstants;

/**
 * A window with a {@link GenomeView}, for programs without a user interface of their own.
 *
 * <p>All methods can be called from any thread. Closing the window, by the user or with {@link #close}, never ends the
 * program. The view can still be used afterwards, but nobody sees it. While a window is open, Java keeps the program
 * running, even if everything else has finished.
 */
public final class GenomeWindow {
    private final JFrame frame;
    private final GenomeView view;

    private GenomeWindow(String title) {
        view = new GenomeView();
        frame = new JFrame(title);
        frame.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        frame.add(view);
        frame.pack();
        frame.setLocationByPlatform(true);
        frame.setVisible(true);
    }

    /**
     * Opens a window that is empty until its view is given a genome or a brain. Waits until the window is there, so
     * don't call this while holding a lock that Swing's thread needs.
     *
     * @param title the text in the title bar
     * @return the window
     * @throws IllegalArgumentException if the title is {@code null}
     * @throws HeadlessException if there is no screen to open it on
     */
    public static GenomeWindow open(String title) {
        if (title == null) {
            throw new IllegalArgumentException("title must not be null");
        }
        if (GraphicsEnvironment.isHeadless()) {
            throw new HeadlessException("a GenomeWindow needs a screen, but this program runs without one");
        }
        var opening = new FutureTask<>(() -> new GenomeWindow(title));
        if (SwingUtilities.isEventDispatchThread()) {
            opening.run();
        } else {
            SwingUtilities.invokeLater(opening);
        }
        return result(opening);
    }

    /** Waits even if the thread is interrupted, as nobody could close a window that opens after giving up. */
    private static GenomeWindow result(FutureTask<GenomeWindow> opening) {
        boolean interrupted = false;
        try {
            while (true) {
                try {
                    return opening.get();
                } catch (InterruptedException e) {
                    interrupted = true;
                } catch (ExecutionException e) {
                    if (e.getCause() instanceof HeadlessException headless) {
                        throw headless;
                    }
                    throw new IllegalStateException("the window could not be opened", e.getCause());
                }
            }
        } finally {
            if (interrupted) {
                Thread.currentThread().interrupt();
            }
        }
    }

    /** {@return the view in this window} */
    public GenomeView view() {
        return view;
    }

    /** Closes the window. Does nothing if it is closed already. */
    public void close() {
        if (SwingUtilities.isEventDispatchThread()) {
            frame.dispose();
        } else {
            SwingUtilities.invokeLater(frame::dispose);
        }
    }
}
