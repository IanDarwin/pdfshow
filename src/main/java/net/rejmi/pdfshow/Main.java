package net.rejmi.pdfshow;

import com.darwinsys.locks.SingleAppInstanceLock;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.prefs.Preferences;
import javax.swing.JOptionPane;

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

            // Instantiate main class
            instance = new SwingGUI();
            instance.setMonitorMode(monitorMode);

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
                    Files.writeString(mailboxPath, arg);
                    Thread.sleep(2000);
                }
			} catch (Exception ex) {
				System.err.println(ex);
			}
            // DON'T MAKE AN EMPTY GUI HERE!!!!
            System.exit(0);
		}
    }

    // Used by above code to handle one filename when we are the running instance
    static Consumer<String> opener = (arg) -> {
        Executors.newVirtualThreadPerTaskExecutor().submit(
                () -> {
                    try {
                        System.out.println("Opening " + arg + " here instead of in new instance");
                        // Open, and Include in Recents dropdown
                        instance.recents.openFile(arg);
                    } catch (IOException e) {
                        throw new RuntimeException(e);
                    }
                });
    };
}
