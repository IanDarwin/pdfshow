package net.rejmi.pdfshow;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.OptionalInt;
import java.util.function.LongSupplier;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.prefs.BackingStoreException;
import java.util.prefs.Preferences;

/**
 * Remembers the last page viewed in each PDF file, keyed by the file's full path.
 * <p>
 * Keys are a hash of the absolute path (so they always fit within
 * {@link Preferences#MAX_KEY_LENGTH}, however long or odd the file name),
 * values are "page,lastUsedMillis". Only the newest {@link #MAX_ENTRIES} are kept.
 * Uses its own Preferences node, so it never mixes with {@link AppSettings}.
 */
public class PageMemory {

	private static final Logger logger = Logger.getLogger("pdfshow.pagememory");
	static final int MAX_ENTRIES = 200;
	private static final String LEGACY_PREFIX = "PAGE#";

	private final Preferences node;
	private final LongSupplier clock;
	private final int maxEntries;

	/** The app's instance: uses a "pages" child of the settings node, after removing old-style entries. */
	public static PageMemory forApp(Preferences settingsNode) {
		removeLegacyKeys(settingsNode);
		return new PageMemory(settingsNode.node("pages"));
	}

	public PageMemory(Preferences node) {
		this(node, MAX_ENTRIES, System::currentTimeMillis);
	}

	/** For tests: choose the cap and the time source */
	PageMemory(Preferences node, int maxEntries, LongSupplier clock) {
		this.node = node;
		this.maxEntries = maxEntries;
		this.clock = clock;
	}

	/** @return the remembered page for this file, if any */
	public synchronized OptionalInt get(File file) {
		String v = node.get(keyFor(file), null);
		if (v == null) return OptionalInt.empty();
		try {
			int page = Integer.parseInt(v.split(",", 2)[0].trim());
			return page >= 0 ? OptionalInt.of(page) : OptionalInt.empty();
		} catch (NumberFormatException e) {
			return OptionalInt.empty();
		}
	}

	/** Remember the page, and trim to the newest maxEntries. */
	public synchronized void put(File file, int page) {
		if (page < 0) return;
		node.put(keyFor(file), page + "," + clock.getAsLong());
		prune();
		flush();
	}

	public synchronized void forget(File file) {
		node.remove(keyFor(file));
		flush();
	}

	/** Remove everything remembered. */
	public synchronized void clear() {
		try {
			node.clear();
			node.flush();
		} catch (BackingStoreException e) {
			logger.log(Level.WARNING, "Could not clear page memory", e);
		}
	}

	/** Number of files remembered */
	public synchronized int size() {
		try {
			return node.keys().length;
		} catch (BackingStoreException e) {
			return 0;
		}
	}

	/**
	 * Delete the old "PAGE#filename" entries that earlier versions put directly in
	 * the given (settings) node. Safe to call on every start.
	 */
	public static void removeLegacyKeys(Preferences settingsNode) {
		try {
			boolean any = false;
			for (String k : settingsNode.keys()) {
				if (k.startsWith(LEGACY_PREFIX)) {
					settingsNode.remove(k);
					any = true;
				}
			}
			if (any) settingsNode.flush();
		} catch (BackingStoreException e) {
			logger.log(Level.WARNING, "Could not remove old page entries", e);
		}
	}

	static String keyFor(File file) {
		return "p_" + pathHash(file);
	}

	/** 16 hex digits of SHA-256 of the file's absolute, normalized path; stable across runs. */
	static String pathHash(File file) {
		String path;
		try {
			path = file.getAbsoluteFile().toPath().normalize().toString();
		} catch (java.nio.file.InvalidPathException e) {	// name not representable in the platform encoding
			path = file.getAbsolutePath();
		}
		try {
			byte[] d = MessageDigest.getInstance("SHA-256").digest(path.getBytes(StandardCharsets.UTF_8));
			return HexFormat.of().formatHex(d, 0, 8);
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);	// every JRE has SHA-256
		}
	}

	private void prune() {
		try {
			String[] keys = node.keys();
			if (keys.length <= maxEntries) return;
			record Entry(String key, long when) {}
			List<Entry> all = new ArrayList<>(keys.length);
			for (String k : keys) {
				all.add(new Entry(k, timestampOf(node.get(k, ""))));
			}
			all.sort((a, b) -> Long.compare(a.when(), b.when()));	// oldest first
			for (int i = 0; i < all.size() - maxEntries; i++) {
				node.remove(all.get(i).key());
			}
		} catch (BackingStoreException e) {
			logger.log(Level.WARNING, "Could not prune page memory", e);
		}
	}

	private static long timestampOf(String v) {
		String[] parts = v.split(",", 2);
		if (parts.length < 2) return 0;	// malformed: first to go
		try {
			return Long.parseLong(parts[1].trim());
		} catch (NumberFormatException e) {
			return 0;
		}
	}

	private void flush() {
		try {
			node.flush();
		} catch (BackingStoreException e) {
			logger.log(Level.WARNING, "Could not save page memory", e);
		}
	}
}
