package net.rejmi.pdfshow;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.image.BufferedImage;
import java.nio.file.Path;

import javax.swing.JComponent;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PageScaleTest {

	@Test
	void fitUsesTheSmallerScaleInEitherWindowOrientation() {
		final PDPage page = new PDPage(new PDRectangle(200, 100));

		assertEquals(new DocTab.PageScale(1, 1), DocTab.pageScale(page, new Dimension(500, 100), true));
		assertEquals(new DocTab.PageScale(1.5f, 1.5f), DocTab.pageScale(page, new Dimension(300, 300), true));
	}

	@Test
	void stretchUsesEachAxisWithoutFitMode() {
		final PDPage page = new PDPage(new PDRectangle(200, 100));

		assertEquals(new DocTab.PageScale(1.5f, 3), DocTab.pageScale(page, new Dimension(300, 300), false));
	}

	@Test
	void rotatedPageFitsUsingItsVisibleCropBox() {
		final PDPage page = new PDPage(new PDRectangle(400, 200));
		page.setCropBox(new PDRectangle(200, 100));
		page.setRotation(90);

		assertEquals(new DocTab.PageScale(1.5f, 1.5f), DocTab.pageScale(page, new Dimension(200, 300), true));
		assertEquals(new DocTab.PageScale(2, 1.5f), DocTab.pageScale(page, new Dimension(200, 300), false));
	}

	@Test
	void repaintAfterResizeUsesTheNewCanvasSize(@TempDir Path tempDir) throws Exception {
		final Path file = createRedSlide(tempDir.resolve("slide.pdf"));
		verifyResizeAndAnnotations(file, true);
		verifyResizeAndAnnotations(file, false);
	}

	private static void verifyResizeAndAnnotations(Path file, boolean fitPage) throws Exception {
		final DocTab tab = new DocTab(file.toFile());
		tab.setFitPage(fitPage);
		tab.setBackground(Color.BLUE);
		final JComponent canvas = (JComponent) tab.getComponent(0);
		try (PDDocument ignored = tab.doc) {
			final BufferedImage first = paint(canvas, 200, 100);
			assertEquals(Color.RED.getRGB(), first.getRGB(190, 90));
			assertEquals(1f, tab.scaleX);
			assertEquals(1f, tab.scaleY);

			final GRectangle annotation = new GRectangle(40, 20, 20, 20);
			annotation.lineColor = Color.GREEN;
			tab.addIn(annotation);
			assertEquals(Color.GREEN.getRGB(), paint(canvas, 200, 100).getRGB(40, 30));

			final BufferedImage resized = paint(canvas, 300, 100);
			assertEquals(fitPage ? Color.BLUE.getRGB() : Color.RED.getRGB(), resized.getRGB(280, 50));
			assertEquals(fitPage ? 1f : 1.5f, tab.scaleX);
			assertEquals(1f, tab.scaleY);

			final BufferedImage enlarged = paint(canvas, 400, 300);
			final int outlineY = fitPage ? 60 : 90;
			assertEquals(Color.GREEN.getRGB(), enlarged.getRGB(80, outlineY));
			assertEquals(Color.RED.getRGB(), enlarged.getRGB(40, outlineY));
			final Point hit = annotation.fromView(100, outlineY, tab.currentPageScale());
			assertEquals(new Point(50, 30), hit);
			assertTrue(annotation.contains(hit.x, hit.y));

			final Point moved = annotation.fromView(160, outlineY, tab.currentPageScale());
			annotation.x = moved.x;
			annotation.y = moved.y;
			assertEquals(Color.GREEN.getRGB(), paint(canvas, 200, 100).getRGB(80, 40));
		}
	}

	@Test
	void fitPageChangeTakesEffectImmediatelyPerDocument(@TempDir Path tempDir) throws Exception {
		final Path file1 = createRedSlide(tempDir.resolve("doc1.pdf"));
		final Path file2 = createRedSlide(tempDir.resolve("doc2.pdf"));

		final DocTab tab1 = new DocTab(file1.toFile());
		final DocTab tab2 = new DocTab(file2.toFile());
		tab1.setBackground(Color.BLUE);
		tab2.setBackground(Color.BLUE);
		final JComponent canvas1 = (JComponent) tab1.getComponent(0);
		final JComponent canvas2 = (JComponent) tab2.getComponent(0);

		try (PDDocument ignored1 = tab1.doc; PDDocument ignored2 = tab2.doc) {
			tab1.setFitPage(true);
			tab2.setFitPage(false);

			assertTrue(tab1.isFitPage());
			assertFalse(tab2.isFitPage());

			// tab1 preserves aspect ratio while tab2 stretches independently
			assertEquals(Color.BLUE.getRGB(), paint(canvas1, 300, 100).getRGB(280, 50));
			assertEquals(new DocTab.PageScale(1f, 1f), tab1.currentPageScale());
			assertEquals(Color.RED.getRGB(), paint(canvas2, 300, 100).getRGB(280, 50));
			assertEquals(new DocTab.PageScale(1.5f, 1f), tab2.currentPageScale());

			// Toggling tab1 takes effect immediately without affecting tab2
			tab1.setFitPage(false);
			assertFalse(tab1.isFitPage());
			assertEquals(Color.RED.getRGB(), paint(canvas1, 300, 100).getRGB(280, 50));
			assertEquals(new DocTab.PageScale(1.5f, 1f), tab1.currentPageScale());

			tab2.setFitPage(true);
			assertTrue(tab2.isFitPage());
			assertEquals(Color.BLUE.getRGB(), paint(canvas2, 300, 100).getRGB(280, 50));
			assertEquals(new DocTab.PageScale(1f, 1f), tab2.currentPageScale());
			assertFalse(tab1.isFitPage());
		}
	}

	@Test
	void newDocumentInheritsDefaultFitPageSettingWithoutRestart(@TempDir Path tempDir) throws Exception {
		assertFalse(Setting.FIT_PAGE.restartRequired());
		final Path file = createRedSlide(tempDir.resolve("default.pdf"));
		final AppSettings settings = AppSettings.shared();
		try {
			settings.override(Setting.FIT_PAGE, false);
			final DocTab stretched = new DocTab(file.toFile());
			try (PDDocument ignored1 = stretched.doc) {
				assertFalse(stretched.isFitPage());

				settings.override(Setting.FIT_PAGE, true);
				final DocTab fitted = new DocTab(file.toFile());
				try (PDDocument ignored2 = fitted.doc) {
					assertTrue(fitted.isFitPage());
					// Existing document keeps its own setting
					assertFalse(stretched.isFitPage());
				}
			}
		} finally {
			settings.clearOverride(Setting.FIT_PAGE);
		}
	}

	private static Path createRedSlide(Path file) throws Exception {
		try (PDDocument doc = new PDDocument()) {
			final PDPage page = new PDPage(new PDRectangle(200, 100));
			doc.addPage(page);
			try (PDPageContentStream content = new PDPageContentStream(doc, page)) {
				content.setNonStrokingColor(Color.RED);
				content.addRect(0, 0, 200, 100);
				content.fill();
			}
			doc.save(file.toFile());
		}
		return file;
	}

	private static BufferedImage paint(JComponent canvas, int width, int height) {
		canvas.setSize(width, height);
		final BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
		final Graphics2D graphics = image.createGraphics();
		try {
			canvas.paint(graphics);
		} finally {
			graphics.dispose();
		}
		return image;
	}
}
