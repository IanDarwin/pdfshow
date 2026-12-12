package net.rejmi.pdfshow;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.Timer;
import java.util.TimerTask;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executor;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.prefs.BackingStoreException;
import java.util.prefs.Preferences;

import javax.swing.SwingUtilities;

/**
 * The one place user settings are read and written. Backed by a
 * {@link Preferences} node (injected, so tests can use a throwaway node).
 * <p>
 * Effective value precedence: session override (e.g. a -D or command-line flag;
 * never persisted) &gt; stored value &gt; the {@link Setting}'s default.
 * Out-of-range stored values are logged once and treated as absent; unparseable
 * ones quietly yield the default (that is what Preferences' typed getters do).
 * Listeners fire only when the <em>effective</em> value actually changes, and are
 * delivered via the listener executor (by default, the Swing EDT).
 * Thread-safe.
 */
public class AppSettings {

	private static final Logger logger = Logger.getLogger("pdfshow.settings");
	static final long DEFAULT_FLUSH_DELAY_MS = 500;

	private final Preferences prefs;
	private final Executor listenerExecutor;
	private final long flushDelayMs;

	private final Object lock = new Object();
	private final Map<String, Object> overrides = new HashMap<>();
	private final Set<String> warned = new HashSet<>();
	private final Map<String, List<Consumer<?>>> listeners = new java.util.concurrent.ConcurrentHashMap<>();
	private Timer flushTimer;	// lazily created daemon, guarded by lock
	private TimerTask pendingFlush;

	private static AppSettings shared;

	/** The app-wide instance; same node as Main.prefs so stored values carry over. */
	public static synchronized AppSettings shared() {
		if (shared == null) {
			shared = new AppSettings(Preferences.userNodeForPackage(Main.class));
		}
		return shared;
	}

	public AppSettings(Preferences prefs) {
		this(prefs, AppSettings::onEdt, DEFAULT_FLUSH_DELAY_MS);
	}

	/**
	 * @param listenerExecutor where listener callbacks run
	 * @param flushDelayMs debounce before writing to the backing store; &lt;= 0 means flush on every change
	 */
	public AppSettings(Preferences prefs, Executor listenerExecutor, long flushDelayMs) {
		this.prefs = Objects.requireNonNull(prefs);
		this.listenerExecutor = Objects.requireNonNull(listenerExecutor);
		this.flushDelayMs = flushDelayMs;
	}

	private static void onEdt(Runnable r) {
		if (SwingUtilities.isEventDispatchThread()) r.run(); else SwingUtilities.invokeLater(r);
	}

	// ---- reading ----

	public <T> T get(Setting<T> s) {
		synchronized (lock) {
			return effective(s);
		}
	}

	/** @return the stored value ignoring any override, or the default */
	public <T> T getStored(Setting<T> s) {
		synchronized (lock) {
			return stored(s);
		}
	}

	/** @return true if the user has explicitly stored a (valid) value for s */
	public boolean isSet(Setting<?> s) {
		synchronized (lock) {
			return storedOrNull(s) != null;
		}
	}

	public boolean isOverridden(Setting<?> s) {
		synchronized (lock) {
			return overrides.containsKey(s.key());
		}
	}

	@SuppressWarnings("unchecked")
	private <T> T effective(Setting<T> s) {
		Object o = overrides.get(s.key());
		return o != null ? (T) o : stored(s);
	}

	private <T> T stored(Setting<T> s) {
		T v = storedOrNull(s);
		return v != null ? v : s.defaultValue();
	}

	/** @return the valid stored value, or null if absent or out of range. */
	@SuppressWarnings("unchecked")
	private <T> T storedOrNull(Setting<T> s) {
		String key = s.key();
		if (prefs.get(key, null) == null) return null;
		// Preferences' own typed getters do the parsing; for garbage they return the default.
		Object v = switch (s.type()) {
			case BOOLEAN -> prefs.getBoolean(key, (Boolean) s.defaultValue());
			case INT -> prefs.getInt(key, (Integer) s.defaultValue());
			case STRING -> prefs.get(key, (String) s.defaultValue());
		};
		T t = (T) v;
		if (s.isValid(t)) return t;
		warnOnce(s, String.valueOf(t), null);
		return null;
	}

	private void warnOnce(Setting<?> s, String raw, Exception e) {
		if (warned.add(s.key())) {
			logger.log(Level.WARNING, "Ignoring bad stored value for %s: '%s'".formatted(s.key(), raw), e);
		}
	}

	// ---- writing ----

	/**
	 * Store a new value.
	 * @throws IllegalArgumentException if the value is null or fails the setting's validation
	 */
	public <T> void set(Setting<T> s, T value) {
		if (!s.isValid(value)) {
			throw new IllegalArgumentException("Invalid value for %s: %s".formatted(s.key(), value));
		}
		T before, after;
		synchronized (lock) {
			before = effective(s);
			switch (s.type()) {
				case BOOLEAN -> prefs.putBoolean(s.key(), (Boolean) value);
				case INT -> prefs.putInt(s.key(), (Integer) value);
				case STRING -> prefs.put(s.key(), (String) value);
			}
			warned.remove(s.key());
			after = effective(s);
			scheduleFlush();
		}
		fireIfChanged(s, before, after);
	}

	/** Remove the stored value so the default applies again. */
	public <T> void reset(Setting<T> s) {
		T before, after;
		synchronized (lock) {
			before = effective(s);
			prefs.remove(s.key());
			warned.remove(s.key());
			after = effective(s);
			scheduleFlush();
		}
		fireIfChanged(s, before, after);
	}

	public void resetAll() {
		for (Setting<?> s : Setting.ALL) reset(s);
	}

	/** Session-only value (e.g. from a command-line flag). Never written to the store. */
	public <T> void override(Setting<T> s, T value) {
		if (!s.isValid(value)) {
			throw new IllegalArgumentException("Invalid override for %s: %s".formatted(s.key(), value));
		}
		T before, after;
		synchronized (lock) {
			before = effective(s);
			overrides.put(s.key(), value);
			after = effective(s);
		}
		fireIfChanged(s, before, after);
	}

	public <T> void clearOverride(Setting<T> s) {
		T before, after;
		synchronized (lock) {
			before = effective(s);
			overrides.remove(s.key());
			after = effective(s);
		}
		fireIfChanged(s, before, after);
	}

	// ---- listeners ----

	/** @return a Runnable that removes the listener */
	public <T> Runnable addListener(Setting<T> s, Consumer<? super T> l) {
		Objects.requireNonNull(l);
		List<Consumer<?>> list = listeners.computeIfAbsent(s.key(), k -> new CopyOnWriteArrayList<>());
		list.add(l);
		return () -> list.remove(l);
	}

	/** Like addListener, but also delivers the current value once, via the listener executor. */
	public <T> Runnable bind(Setting<T> s, Consumer<? super T> l) {
		Runnable remover = addListener(s, l);
		T now = get(s);
		listenerExecutor.execute(() -> l.accept(now));
		return remover;
	}

	@SuppressWarnings("unchecked")
	private <T> void fireIfChanged(Setting<T> s, T before, T after) {
		if (Objects.equals(before, after)) return;
		List<Consumer<?>> list = listeners.get(s.key());
		if (list == null) return;
		for (Consumer<?> l : list) {
			listenerExecutor.execute(() -> {
				try {
					((Consumer<T>) l).accept(after);
				} catch (RuntimeException e) {	// one bad listener must not break the others
					logger.log(Level.WARNING, "Listener for " + s.key() + " failed", e);
				}
			});
		}
	}

	// ---- persistence ----

	private void scheduleFlush() {	// caller holds lock
		if (flushDelayMs <= 0) {
			flushQuietly();
			return;
		}
		if (pendingFlush != null) return;	// already scheduled; it will pick up this change too
		if (flushTimer == null) flushTimer = new Timer("pdfshow-settings-flush", true);
		pendingFlush = new TimerTask() {
			@Override public void run() { flushNow(); }
		};
		flushTimer.schedule(pendingFlush, flushDelayMs);
	}

	/** Write any pending changes to the backing store now. Call at shutdown. */
	public void flushNow() {
		synchronized (lock) {
			if (pendingFlush != null) {
				pendingFlush.cancel();
				pendingFlush = null;
			}
			flushQuietly();
		}
	}

	private void flushQuietly() {
		try {
			prefs.flush();
		} catch (BackingStoreException e) {
			logger.log(Level.WARNING, "Could not save settings", e);
		}
	}

	/** Flush and stop the background timer. */
	public void close() {
		flushNow();
		synchronized (lock) {
			if (flushTimer != null) {
				flushTimer.cancel();
				flushTimer = null;
			}
		}
	}
}
