package net.rejmi.pdfshow;

import static org.junit.jupiter.api.Assertions.*;

import java.io.File;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import java.util.prefs.Preferences;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class PageMemoryTest {

	private Preferences root;	// throwaway
	private Preferences node;
	private AtomicLong now;
	private PageMemory mem;

	@BeforeEach
	void setUp() {
		root = Preferences.userRoot().node("pdfshow-pagetest-" + UUID.randomUUID());
		node = root.node("pages");
		now = new AtomicLong(1000);
		mem = new PageMemory(node, 5, now::incrementAndGet);
	}

	@AfterEach
	void tearDown() throws Exception {
		root.removeNode();
		root.flush();
	}

	@Test
	void unknownFileHasNoPage() {
		assertTrue(mem.get(new File("/no/such/a.pdf")).isEmpty());
	}

	@Test
	void roundTripSurvivesNewInstance() {
		File f = new File("/docs/talk.pdf");
		mem.put(f, 17);
		assertEquals(17, mem.get(f).getAsInt());
		assertEquals(17, new PageMemory(node).get(f).getAsInt());
		mem.put(f, 0);	// page zero is a real answer
		assertEquals(0, mem.get(f).getAsInt());
	}

	@Test
	void sameNameInDifferentDirectoriesAreIndependent() {
		mem.put(new File("/a/slides.pdf"), 3);
		mem.put(new File("/b/slides.pdf"), 9);
		assertEquals(3, mem.get(new File("/a/slides.pdf")).getAsInt());
		assertEquals(9, mem.get(new File("/b/slides.pdf")).getAsInt());
	}

	@Test
	void equivalentPathsShareAnEntry() {
		mem.put(new File("/a/b/../b/x.pdf"), 4);
		assertEquals(4, mem.get(new File("/a/b/x.pdf")).getAsInt());
	}

	@Test
	void veryLongAndUnusualNamesWork() {
		File longName = new File("/tmp/" + "x".repeat(300) + ".pdf");
		assertTrue(PageMemory.keyFor(longName).length() <= Preferences.MAX_KEY_LENGTH);
		mem.put(longName, 5);
		assertEquals(5, mem.get(longName).getAsInt());

		File odd = new File("/tmp/résumé – 日本語 #1, final.pdf");
		mem.put(odd, 6);
		assertEquals(6, mem.get(odd).getAsInt());
	}

	@Test
	void keepsOnlyTheNewestEntries() {
		for (int i = 0; i < 8; i++) {
			mem.put(new File("/f" + i + ".pdf"), i + 1);
		}
		assertEquals(5, mem.size());
		for (int i = 0; i < 3; i++) assertTrue(mem.get(new File("/f" + i + ".pdf")).isEmpty(), "old " + i);
		for (int i = 3; i < 8; i++) assertEquals(i + 1, mem.get(new File("/f" + i + ".pdf")).getAsInt());
	}

	@Test
	void reopeningRefreshesAgeSoItSurvivesPruning() {
		File keeper = new File("/keeper.pdf");
		mem.put(keeper, 1);
		for (int i = 0; i < 4; i++) mem.put(new File("/f" + i + ".pdf"), 1);
		mem.put(keeper, 2);	// now the newest
		mem.put(new File("/extra.pdf"), 1);	// forces one out: should be /f0
		assertEquals(2, mem.get(keeper).getAsInt());
		assertTrue(mem.get(new File("/f0.pdf")).isEmpty());
	}

	@Test
	void malformedStoredValuesAreIgnoredAndPrunedFirst() throws Exception {
		File f = new File("/bad.pdf");
		node.put(PageMemory.keyFor(f), "banana");
		assertTrue(mem.get(f).isEmpty());
		node.put(PageMemory.keyFor(f), "-4,5");
		assertTrue(mem.get(f).isEmpty());
		node.put(PageMemory.keyFor(f), "7");	// no timestamp but a usable page
		assertEquals(7, mem.get(f).getAsInt());
		for (int i = 0; i < 5; i++) mem.put(new File("/g" + i + ".pdf"), 1);
		assertTrue(mem.get(f).isEmpty(), "undated entry is the first to be pruned");
	}

	@Test
	void forgetAndClear() {
		File f = new File("/x.pdf");
		mem.put(f, 2);
		mem.put(new File("/y.pdf"), 3);
		mem.forget(f);
		assertTrue(mem.get(f).isEmpty());
		assertEquals(1, mem.size());
		mem.clear();
		assertEquals(0, mem.size());
	}

	@Test
	void negativePageIsIgnored() {
		File f = new File("/x.pdf");
		mem.put(f, -1);
		assertTrue(mem.get(f).isEmpty());
	}

	@Test
	void legacyKeysAreRemovedAndOthersKept() throws Exception {
		root.put("PAGE#old one.pdf", "12");
		root.put("PAGE#" + "y".repeat(70), "3");
		root.putInt("slide_time", 9);
		PageMemory.removeLegacyKeys(root);
		assertNull(root.get("PAGE#old one.pdf", null));
		assertEquals(1, root.keys().length);
		assertEquals(9, root.getInt("slide_time", -1));
		PageMemory.removeLegacyKeys(root);	// idempotent
	}

	@Test
	void forAppUsesPagesChildAndPurgesLegacyKeys() throws Exception {
		root.put("PAGE#old.pdf", "5");
		root.putInt("slide_time", 8);
		PageMemory app = PageMemory.forApp(root);
		assertNull(root.get("PAGE#old.pdf", null));
		app.put(new File("/z.pdf"), 2);
		assertEquals(2, new PageMemory(root.node("pages")).get(new File("/z.pdf")).getAsInt());
		assertEquals(8, root.getInt("slide_time", -1));
	}
}
