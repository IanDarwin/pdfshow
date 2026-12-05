package net.rejmi.pdfshow;

import com.darwinsys.locks.SingleAppInstanceLock;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.prefs.Preferences;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;

import static net.rejmi.pdfshow.Constants.*;

public class Main {

	public static boolean debug = false;
    public static boolean isMac = false;

	// One Preferences to configure them all
	public static final Preferences prefs = Preferences.userNodeForPackage(Main.class);

	// Keys for use in preferences are in Constants.java

    // Keep stretching as the default until fit mode has a Settings UI.
    static boolean FIT_PAGE;

    static SwingGUI instance = null;

    public static void main(String[] args) throws Exception {

        // Configure logging
        LoggerSetup.init();

        isMac = System.getProperty("os.name").toLowerCase().startsWith("mac");
        MonitorMode monitorMode = MonitorMode.SINGLE;
		FIT_PAGE = prefs.getBoolean(KEY_FIT_PAGE, Boolean.getBoolean("pdfshow.fitPage"));
		prefs.putBoolean(KEY_FIT_PAGE, FIT_PAGE);	// In case changed via -D in CLI.

        // Open files from command line, if any
        int argsUsed = 0;
        for (String arg : args) {
            if (arg.startsWith("-")) {
                switch (arg) {
					case "-d":
						debug = true;
                        ++argsUsed;
						break;
                    case "-1":
                    case "-s":
                    case "--single":
                        monitorMode = MonitorMode.SINGLE;
                        ++argsUsed;
                        break;
                    case "-2":
                    case "-m":
                    case "--multi-monitor":
                        monitorMode = MonitorMode.MULTI;
                        ++argsUsed;
                        break;
                }
            }
        }
        String[] argsLeft = new String[args.length - argsUsed];
        System.arraycopy(args, argsUsed, argsLeft, 0, argsLeft.length);

        String MAILBOX_FILENAME = "PdfShow";
        if (SingleAppInstanceLock.lockInstance(MAILBOX_FILENAME, opener)) {
			System.out.println( "We're first! Holding the SingleAppInstanceLock");

            // Instantiate main GUI class
            instance = new SwingGUI();
			final SwingGUI gui = new SwingGUI();
			final List<String> held;
			synchronized (startupLock) {
				instance = gui;
				held = new ArrayList<>(earlyRequests);
				earlyRequests.clear();
			}

            instance.setMonitorMode(monitorMode);

			// Requests from other instances that arrived while we were starting up
			held.forEach(opener);

            for (String arg : argsLeft) {
                // Don't try arg parsing here & now.
                if (arg.startsWith("-")) {
                    System.out.println("Ignoring option " + arg + "; main already running.");
                    return;
                }
                final File file = new File(arg);
                if (!file.canRead()) {
                    JOptionPane.showMessageDialog(instance.controlFrame,
                            String.format("Can't read file %s", file));
                    continue;
                }
                instance.recents.openFile(arg); // Open, and include in Recents dropdown
            }
		} else {
            // Just send the filename(s) to the running instance.
			try {
                final Path mailboxPath = Path.of(SingleAppInstanceLock.MAILBOX_DIR_PATH, MAILBOX_FILENAME);
                for (String arg : argsLeft) {
                    // Don't try arg parsing here & now.
                    if (arg.startsWith("-")) {
                        System.out.println("Ignoring option " + arg + "; main already running.");
                        return;
                    }
                    System.out.printf("Subsequent app instance, opening file %s via SingleAppInstanceLock mailbox\n", arg);
					// The running instance has its own working directory,
					// so a relative name would be resolved against the wrong one.
					final String absPath = Path.of(arg).toAbsolutePath().normalize().toString();
					Files.writeString(mailboxPath, absPath);
                    // Thread.sleep(2000);
                }
			} catch (Exception ex) {
				System.err.println(ex);
			}
            // DON'T MAKE AN EMPTY GUI HERE!!!!
            System.exit(0);
		}
    }

    // Requests from other instances that arrive before our GUI exists (the mailbox
    // watcher starts before SwingGUI is built) are held here until it does.
    private static final Object startupLock = new Object();
    private static final List<String> earlyRequests = new ArrayList<>();

    // Used by above code to handle one filename when we are the running instance.
    // Runs on the mailbox watcher thread, and the tasks it submits have their
    // exceptions discarded, so failures must be reported here or nobody ever sees them.
    static Consumer<String> opener = (arg) -> {
        if (arg.isBlank()) {
            return;	// Saw the mailbox mid-write (truncated, not yet written)
        }
        synchronized (startupLock) {
            if (instance == null) {
                earlyRequests.add(arg);
                return;
            }
        }
        Executors.newVirtualThreadPerTaskExecutor().submit(() -> openHere(arg));
    };

    private static void openHere(String arg) {
        try {
            System.out.println("Opening " + arg + " here instead of in new instance");
            // Open, and Include in Recents dropdown
            instance.recents.openFile(arg);
        } catch (Exception e) {
            System.err.println("Failed to open " + arg + ": " + e);
            SwingUtilities.invokeLater(() ->
                JOptionPane.showMessageDialog(instance.controlFrame,
                    String.format("Can't open %s: %s", arg, e.getMessage())));
        }
    }
}
