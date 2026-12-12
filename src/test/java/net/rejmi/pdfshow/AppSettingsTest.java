package net.rejmi.pdfshow;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import java.util.prefs.Preferences;

import javax.swing.SwingUtilities;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class AppSettingsTest {

	private Preferences node;
	private AppSettings settings;

	@BeforeEach
	void setUp() {
		// Throwaway node so we never touch the user's real preferences
		node = Preferences.userRoot().node("pdfshow-test-" + UUID.randomUUID());
		settings = newStore();
	}

	@AfterEach
	void tearDown() throws Exception {
		settings.close();
		node.removeNode();
		node.flush();
	}

	/** Synchronous listener delivery, flush on every change */
	private AppSettings newStore() {
		return new AppSettings(node, Runnable::run, 0);
	}

	@Test
	void defaultsAreReturnedAndNothingIsWritten() throws Exception {
		assertTrue(settings.get(Setting.ONE_SHOT_TOOLS));
		assertEquals(10, settings.get(Setting.SLIDE_TIME));
		assertEquals(3, settings.get(Setting.LINE_THICKNESS));
		assertTrue(settings.get(Setting.FIT_PAGE));
		assertEquals(0, node.keys().length, "reading must not write");
		assertFalse(settings.isSet(Setting.SLIDE_TIME));
	}

	@Test
	void roundTripEachType() {
		Setting<Boolean> b = Setting.bool("t_bool", true);
		Setting<Integer> i = Setting.integer("t_int", 5, 0, 100);
		Setting<String> s = Setting.string("t_str", "x");

		settings.set(b, false);
		settings.set(i, 42);
		settings.set(s, "hello world");

		// A second store on the same node sees what the first wrote
		AppSettings other = newStore();
		assertFalse(other.get(b));
		assertEquals(42, other.get(i));
		assertEquals("hello world", other.get(s));
	}

	@Test
	void legacyKeysAndFormatsAreCompatible() {
		// What the old code wrote with prefs.putBoolean / putInt
		node.putBoolean("one_shot_draw_tools", false);
		node.putBoolean("fitpage", true);
		assertFalse(settings.get(Setting.ONE_SHOT_TOOLS));
		assertTrue(settings.get(Setting.FIT_PAGE));

		// ...and what we write is readable by the old code
		settings.set(Setting.SAVE_ANNOTATIONS, false);
		assertFalse(node.getBoolean("save annotations", true));
		settings.set(Setting.SLIDE_TIME, 7);
		assertEquals(7, node.getInt("slide_time", -1));
	}

	@Test
	void catalogKeysAreUniqueAndLegal() {
		var seen = new HashSet<String>();
		for (Setting<?> s : Setting.ALL) {
			assertTrue(seen.add(s.key()), "duplicate key " + s.key());
			assertTrue(s.key().length() <= Preferences.MAX_KEY_LENGTH);
		}
	}

	@Test
	void validationRejectsBadValues() {
		assertThrows(IllegalArgumentException.class, () -> settings.set(Setting.SLIDE_TIME, 0));
		assertThrows(IllegalArgumentException.class, () -> settings.set(Setting.SLIDE_TIME, 100_000));
		assertThrows(IllegalArgumentException.class, () -> settings.set(Setting.LINE_THICKNESS, -1));
		assertThrows(IllegalArgumentException.class, () -> settings.set(Setting.ONE_SHOT_TOOLS, null));
		assertThrows(IllegalArgumentException.class, () -> settings.override(Setting.SLIDE_TIME, 0));
		assertEquals(10, (int) settings.get(Setting.SLIDE_TIME), "rejected set must not change anything");
		assertFalse(settings.isSet(Setting.SLIDE_TIME));
	}

	@Test
	void descriptorRejectsBadDefinitions() {
		assertThrows(IllegalArgumentException.class, () -> Setting.integer("k", 500, 0, 10), "default out of range");
		assertThrows(IllegalArgumentException.class, () -> Setting.bool("x".repeat(81), true), "key too long for Preferences");
		assertThrows(IllegalArgumentException.class, () -> Setting.bool("", true));
	}

	@Test
	void malformedOrOutOfRangeStoredValuesFallBackToDefault() {
		node.put("slide_time", "banana");
		node.put("one_shot_draw_tools", "maybe");
		node.put("line_thickness", "9999");	// parses, but out of range

		assertEquals(10, settings.get(Setting.SLIDE_TIME));
		assertTrue(settings.get(Setting.ONE_SHOT_TOOLS));
		assertEquals(3, settings.get(Setting.LINE_THICKNESS));

		// and a good write replaces the junk
		settings.set(Setting.SLIDE_TIME, 12);
		assertEquals(12, settings.get(Setting.SLIDE_TIME));
	}

	@Test
	void listenersFireOnlyOnRealChange() {
		List<Integer> seen = new ArrayList<>();
		settings.addListener(Setting.SLIDE_TIME, seen::add);

		settings.set(Setting.SLIDE_TIME, 10);	// equals default: no change
		assertTrue(seen.isEmpty());
		settings.set(Setting.SLIDE_TIME, 20);
		settings.set(Setting.SLIDE_TIME, 20);	// same again
		settings.set(Setting.SLIDE_TIME, 30);
		assertEquals(List.of(20, 30), seen);

		settings.reset(Setting.SLIDE_TIME);	// back to default 10: a change
		assertEquals(List.of(20, 30, 10), seen);
		settings.reset(Setting.SLIDE_TIME);	// already default: no event
		assertEquals(3, seen.size());
	}

	@Test
	void listenersAreIndependentAndRemovable() {
		List<String> log = new ArrayList<>();
		// The "boom" listener below logs a deliberate warning; keep test output clean
		var settingsLogger = java.util.logging.Logger.getLogger("pdfshow.settings");
		var oldLevel = settingsLogger.getLevel();
		settingsLogger.setLevel(java.util.logging.Level.OFF);
		try {
			checkIndependenceAndRemoval(log);
		} finally {
			settingsLogger.setLevel(oldLevel);
		}
	}

	private void checkIndependenceAndRemoval(List<String> log) {
		Runnable removeA = settings.addListener(Setting.ONE_SHOT_TOOLS, v -> log.add("A" + v));
		settings.addListener(Setting.ONE_SHOT_TOOLS, v -> { throw new IllegalStateException("boom"); });
		settings.addListener(Setting.ONE_SHOT_TOOLS, v -> log.add("C" + v));
		settings.addListener(Setting.FIT_PAGE, v -> log.add("WRONG"));

		settings.set(Setting.ONE_SHOT_TOOLS, false);
		assertEquals(List.of("Afalse", "Cfalse"), log, "throwing listener must not block others");

		removeA.run();
		settings.set(Setting.ONE_SHOT_TOOLS, true);
		assertEquals(List.of("Afalse", "Cfalse", "Ctrue"), log);
	}

	@Test
	void bindDeliversCurrentValueThenChanges() {
		settings.set(Setting.SLIDE_TIME, 15);
		List<Integer> seen = new ArrayList<>();
		settings.bind(Setting.SLIDE_TIME, seen::add);
		settings.set(Setting.SLIDE_TIME, 16);
		assertEquals(List.of(15, 16), seen);
	}

	@Test
	void overridesWinButAreNeverPersisted() throws Exception {
		settings.set(Setting.FIT_PAGE, false);
		List<Boolean> seen = new ArrayList<>();
		settings.addListener(Setting.FIT_PAGE, seen::add);

		settings.override(Setting.FIT_PAGE, true);
		assertTrue(settings.get(Setting.FIT_PAGE));
		assertFalse(settings.getStored(Setting.FIT_PAGE));
		assertTrue(settings.isOverridden(Setting.FIT_PAGE));
		assertEquals("false", node.get("fitpage", null), "store must be untouched by override");
		assertEquals(List.of(true), seen);

		// storing while overridden doesn't change what the session sees
		settings.set(Setting.FIT_PAGE, true);
		assertEquals(List.of(true), seen, "no spurious event; effective value unchanged");
		settings.set(Setting.FIT_PAGE, false);
		assertTrue(settings.get(Setting.FIT_PAGE));
		assertEquals(List.of(true), seen);

		settings.clearOverride(Setting.FIT_PAGE);
		assertFalse(settings.get(Setting.FIT_PAGE));
		assertEquals(List.of(true, false), seen);

		// a fresh store (next run) never saw the override
		assertFalse(newStore().get(Setting.FIT_PAGE));
	}

	@Test
	void overrideDoesNotCreateStoredKey() throws Exception {
		settings.override(Setting.SLIDE_TIME, 99);
		assertEquals(99, settings.get(Setting.SLIDE_TIME));
		assertEquals(0, node.keys().length);
	}

	@Test
	void resetRemovesStoredValue() throws Exception {
		settings.set(Setting.LINE_THICKNESS, 8);
		assertTrue(settings.isSet(Setting.LINE_THICKNESS));
		settings.reset(Setting.LINE_THICKNESS);
		assertFalse(settings.isSet(Setting.LINE_THICKNESS));
		assertEquals(3, settings.get(Setting.LINE_THICKNESS));
		assertNull(node.get("line_thickness", null));
	}

	@Test
	void resetAllClearsEverything() throws Exception {
		settings.set(Setting.LINE_THICKNESS, 8);
		settings.set(Setting.ONE_SHOT_TOOLS, false);
		settings.set(Setting.FILECHOOSER_DIR, "/tmp");
		settings.resetAll();
		assertEquals(0, node.keys().length);
	}

	@Test
	void debouncedFlushStillWritesOnClose() throws Exception {
		// 1-minute debounce: only an explicit flush/close can get it to the store in time
		AppSettings slow = new AppSettings(node, Runnable::run, 60_000);
		slow.set(Setting.SLIDE_TIME, 33);
		slow.close();
		assertEquals(33, node.getInt("slide_time", -1));
	}

	@Test
	void listenersRunOnTheEdtByDefault() throws Exception {
		AppSettings edt = new AppSettings(node);	// default executor
		try {
			boolean[] onEdt = { false };
			var latch = new java.util.concurrent.CountDownLatch(1);
			edt.addListener(Setting.ONE_SHOT_TOOLS, v -> {
				onEdt[0] = SwingUtilities.isEventDispatchThread();
				latch.countDown();
			});
			edt.set(Setting.ONE_SHOT_TOOLS, false);	// from the test (non-EDT) thread
			assertTrue(latch.await(5, java.util.concurrent.TimeUnit.SECONDS));
			assertTrue(onEdt[0]);
		} finally {
			edt.close();
		}
	}

	@Test
	void concurrentSetsAreSafe() throws Exception {
		int threads = 8, perThread = 200;
		var pool = java.util.concurrent.Executors.newFixedThreadPool(threads);
		var fired = new java.util.concurrent.atomic.AtomicInteger();
		settings.addListener(Setting.SLIDE_TIME, v -> fired.incrementAndGet());
		var futures = new ArrayList<java.util.concurrent.Future<?>>();
		for (int t = 0; t < threads; t++) {
			final int base = t * perThread;
			futures.add(pool.submit(() -> {
				for (int n = 0; n < perThread; n++) settings.set(Setting.SLIDE_TIME, 11 + base + n);
			}));
		}
		for (var f : futures) f.get(30, java.util.concurrent.TimeUnit.SECONDS);
		pool.shutdown();
		int v = settings.get(Setting.SLIDE_TIME);
		assertTrue(v >= 11 && v < 11 + threads * perThread);
		assertEquals(v, (int) newStore().get(Setting.SLIDE_TIME), "store and view agree");
		assertTrue(fired.get() > 0);
	}
}
