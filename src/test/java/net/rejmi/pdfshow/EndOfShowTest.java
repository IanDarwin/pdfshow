package net.rejmi.pdfshow;

import static org.junit.jupiter.api.Assertions.*;

import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseWheelEvent;
import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.function.Consumer;

import javax.swing.JComponent;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class EndOfShowTest {
	// Keep the real PDF and scroll bar, without opening any windows.
	private static class TestTab extends DocTab {
		int prompts;

		TestTab(File file) throws IOException {
			super(file);
		}

		@Override
		void pageChanged() {
			if (isAtEnd())
				prompts++;
		}
	}

	private void withSlides(Path dir, int count, Consumer<TestTab> check) throws Exception {
		File file = dir.resolve("slides.pdf").toFile();
		try (PDDocument doc = new PDDocument()) {
			for (int i = 0; i < count; i++)
				doc.addPage(new PDPage());
			doc.save(file);
		}
		TestTab tab = new TestTab(file);
		try (PDDocument ignored = tab.doc) {
			SwingUtilities.invokeAndWait(() -> check.accept(tab));
		}
	}

	@Test
	void nextOnOnlyPageKeepsTheRealPage(@TempDir Path dir) throws Exception {
		withSlides(dir, 1, tab -> {
			var annotations = tab.getCurrentAddIns();
			tab.addIn(new GRectangle(1, 2, 3, 4));
			tab.gotoNext();
			assertEquals(1, tab.prompts);
			assertEquals(1, tab.getPageNumber());
			assertEquals(1, tab.getPageCount());
			assertSame(annotations, tab.getCurrentAddIns());
			assertEquals(1, annotations.size());
			assertTrue(tab.canGoBack());
			tab.gotoPrev();
			assertFalse(tab.isAtEnd());
			assertFalse(tab.canGoBack());
			assertSame(annotations, tab.getCurrentAddIns());
		});
	}

	@Test
	void onlyAdvancingPastTheLastPagePrompts(@TempDir Path dir) throws Exception {
		withSlides(dir, 3, tab -> {
			tab.gotoPage(3);
			assertEquals(0, tab.prompts);
			tab.gotoPrev();
			tab.gotoNext();
			assertEquals(3, tab.getPageNumber());
			assertEquals(0, tab.prompts);
			tab.gotoNext();
			assertEquals(1, tab.prompts);
			assertEquals(3, tab.getPageNumber());
			tab.gotoNext();
			assertEquals(1, tab.prompts);
			tab.gotoPage(3);
			assertFalse(tab.isAtEnd());
		});
	}

	@Test
	void wheelOvershootStopsOnLastPageFirst(@TempDir Path dir) throws Exception {
		withSlides(dir, 3, tab -> {
			tab.moveBy(5);
			tab.moveBy(0);
			tab.gotoPage(4);
			assertEquals(3, tab.getPageNumber());
			assertEquals(0, tab.prompts);
			tab.moveBy(2);
			assertEquals(1, tab.prompts);
			tab.moveBy(-5);
			assertEquals(1, tab.getPageNumber());
		});
	}

	@Test
	void previousReturnsToTheLastPageBeforeMovingBack(@TempDir Path dir) throws Exception {
		withSlides(dir, 3, tab -> {
			tab.gotoPage(3);
			tab.gotoNext();
			tab.gotoPrev();
			assertEquals(3, tab.getPageNumber());
			tab.gotoPrev();
			assertEquals(2, tab.getPageNumber());
		});
	}

	@Test
	void wheelCountsTheEndScreenAsOneStep(@TempDir Path dir) throws Exception {
		withSlides(dir, 5, tab -> {
			tab.gotoPage(5);
			tab.gotoNext();
			var canvas = (JComponent) tab.getComponent(0);
			var pane = (EndOfShowPane) canvas.getComponent(0);
			pane.dispatchEvent(new MouseWheelEvent(pane, MouseWheelEvent.MOUSE_WHEEL, 0,
				0, 10, 10, 0, false, MouseWheelEvent.WHEEL_UNIT_SCROLL, 1, -3));
			assertFalse(tab.isAtEnd());
			assertEquals(3, tab.getPageNumber());
		});
	}

	@Test
	void insertingAfterTheEndShowsTheNewPage(@TempDir Path dir) throws Exception {
		withSlides(dir, 1, tab -> {
			tab.gotoNext();
			tab.insertNewPage();
			assertFalse(tab.isAtEnd());
			assertEquals(2, tab.getPageNumber());
			assertEquals(2, tab.getPageCount());
		});
	}

	@Test
	void backKeysReturnWithoutClosingTheTab() throws Exception {
		SwingUtilities.invokeAndWait(() -> {
			boolean[] returned = {false};
			var pane = new EndOfShowPane(() -> returned[0] = true, () -> fail("Closed tab"));
			for (int key : new int[]{KeyEvent.VK_ESCAPE, KeyEvent.VK_UP, KeyEvent.VK_BACK_SPACE, KeyEvent.VK_K}) {
				returned[0] = false;
				var action = pane.getActionForKeyStroke(KeyStroke.getKeyStroke(key, 0));
				assertNotNull(action);
				action.actionPerformed(new ActionEvent(pane, ActionEvent.ACTION_PERFORMED, "back"));
				assertTrue(returned[0]);
			}
		});
	}
}
