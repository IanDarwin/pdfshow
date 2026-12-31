package net.rejmi.pdfshow;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;
import java.util.logging.Logger;

import javax.swing.JComponent;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollBar;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageTree;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.text.PDFTextStripper;

import static net.rejmi.pdfshow.Main.prefs;

/**
 * A visual rep of one PDF document, for placing within a TabView
 * Page numbers in methods are one-based, but PDFRenderer is
 * zero-based, so subtract 1 when dealing with PDTree etc.
 */
class DocTab extends JPanel {

	static Logger logger = Logger.getLogger("pdfshow.doctab");

	private final JScrollBar sbar;
	private final JComponent pdfComponent;
	private final EndOfShowPane endOfShow;
	/** one--based pageNumber, usually same as document's page numbering */
	private int pageNumber = 1;
	/** The current PDF */
	PDDocument doc;
	/** The disk file we got it from */
	File file;
	/** The PdfBox renderer for it */
	PDFRenderer renderer;
	/** The textStripper for the find command */
	PDFTextStripper textStripper;
	/** Scaling to make the document fit */
	float scaleX, scaleY;
	/** True = keep page aspect ratio, false = stretch to fit window */
	private boolean fitPage = AppSettings.shared().get(Setting.FIT_PAGE);
	/** Our user's annotations for this doc, indexed by page#-1 to get list */
	List<List<GObject>> addIns;
	/** True once annotations were removed or the page structure changed since the last save/load */
	boolean annotationsModified = false;
	
	/** Construct one Document Tab */
	DocTab(File file) throws IOException {
		super();

		// PDF stuff
		this.file = file;
		// Start of "Should be done in a background thread"
		this.doc = Loader.loadPDF(file);

		renderer = new PDFRenderer(doc);
		addIns = new ArrayList<>(getPageCount());
		for (int i = 0; i < getPageCount(); i++) {
			addIns.add(new ArrayList<>());
		}
		// End of "Should be done in a background thread"

		textStripper = new PDFTextStripper();

		// GUI stuff
		setDoubleBuffered(true);
		setLayout(new BorderLayout());
		pdfComponent = new MainComponent();
		pdfComponent.setLayout(new BorderLayout());
		endOfShow = new EndOfShowPane(this::gotoPrev, () -> SwingGUI.instance.closeFile(this));
		endOfShow.addMouseWheelListener(e -> moveBy(e.getWheelRotation()));
		endOfShow.setVisible(false);
		pdfComponent.add(endOfShow);
		add(pdfComponent, BorderLayout.CENTER);
		sbar = new JScrollBar(JScrollBar.VERTICAL, 1, 1, 1, getPageCount() + 1);
		sbar.addAdjustmentListener(e -> {
			if (e.getValueIsAdjusting())
				return;
			gotoPage(e.getValue());
		});
		add(sbar, BorderLayout.EAST);
	}

	/** Get the filename (without a care for the directory) */
	@Override
	public String getName() {
		// Nimbus asks for the component name during super(), before file is assigned.
		return file == null ? super.getName() : file.getName();
	}

	/** Page scale factors in screen axes, including the page's PDF rotation. */
	static PageScale pageScale(PDPage page, Dimension available, boolean fitPage) {
		final PDRectangle cropBox = page.getCropBox();
		final boolean sideways = page.getRotation() % 180 != 0;
		final float width = sideways ? cropBox.getHeight() : cropBox.getWidth();
		final float height = sideways ? cropBox.getWidth() : cropBox.getHeight();
		final float x = available.width / width;
		final float y = available.height / height;
		final float fit = Math.min(x, y);
		return fitPage ? new PageScale(fit, fit) : new PageScale(x, y);
	}

	record PageScale(float x, float y) {}

	PageScale currentPageScale() {
		return pageScaleFor(pageNumber);
	}

	boolean isFitPage() {
		return fitPage;
	}

	void setFitPage(boolean fitPage) {
		if (this.fitPage == fitPage)
			return;
		this.fitPage = fitPage;
		pdfComponent.repaint();
	}

	/** The scale at which the given (one-based) page is shown at the current size. */
	PageScale pageScaleFor(int pageNum) {
		return pageScale(doc.getPage(pageNum - 1), pdfComponent.getSize(), fitPage);
	}

	void gotoPage(int page) {
		if (page < 1 || page > getPageCount() || (page == pageNumber && !isAtEnd()))
			return;
		if (isAtEnd()) {
			endOfShow.setVisible(false);
			requestFocusInWindow();
		}
		pageNumber = page;
		sbar.setValue(pageNumber);
		pdfComponent.repaint();
		pageChanged();
	}

	void pageChanged() {
		if (isAtEnd())
			SwingGUI.instance.slideshowDone = true;
		SwingGUI.instance.updatePageNumbersDisplay();
		if (SwingGUI.instance.previewer != null) {
			SwingGUI.instance.previewer.setPageNumber(pageNumber);
		}
	}

	int getPageNumber() {
		return pageNumber;
	}
	
	/** @return Total size of this document */
	int getPageCount() {
		return doc.getNumberOfPages();
	}
	
	List<GObject> getCurrentAddIns() {
		return addIns.get(pageNumber - 1);
	}
	
	public File getFile() {
		return file;
	}

	void gotoNext() {
		moveBy(1);
	}

	/** A large wheel movement can reach the last page. Only a further step ends the show. */
	void moveBy(int steps) {
		final int last = getPageCount();
		if (steps == 0 || last == 0)
			return;
		// The first backward step from the end screen reveals the last slide.
		if (isAtEnd()) {
			if (steps < 0)
				gotoPage(Math.max(1, last + (steps + 1)));
			return;
		}
		if (steps > 0 && pageNumber == last) {
			endOfShow.setVisible(true);
			endOfShow.focusBackButton();
			pageChanged();
			return;
		}
		gotoPage(Math.clamp((long) pageNumber + steps, 1, last));
	}

	boolean isAtEnd() {
		return endOfShow.isVisible();
	}

	boolean canGoBack() {
		return isAtEnd() || pageNumber > 1;
	}

	void gotoPrev() {
		moveBy(-1);
	}

	/** Insert a new, blank page after the current page */
	void insertNewPage() {
		final PDPageTree pageTree = doc.getPages();
		PDPage curPage = pageTree.get(pageNumber - 1);
		PDPage newPage = new PDPage();
		pageTree.insertAfter(newPage, curPage);
		sbar.setMaximum(getPageCount() + 1);
		addIns.add(pageNumber, new ArrayList<>());
		annotationsModified = true;
		gotoPage(pageNumber + 1);
	}
	
	/** Delete the given page
	 * @param pageNumber the one-origin page number
	 */
	void deletePage(int pageNumber) {
		final PDPageTree pageTree = doc.getPages();
		PDPage curPage = pageTree.get(pageNumber - 1);
		pageTree.remove(curPage);
		sbar.setMaximum(getPageCount() + 1);
		gotoPrev();
	}

	/** Call after annotations are saved or loaded */
	void annotationsSaved() {
		annotationsModified = false;
	}

	int addIn(GObject gobj) {
		int ix = getCurrentAddIns().size();
		gobj.rememberPageScale(currentPageScale());
		getCurrentAddIns().add(gobj);
		return ix;
	}

	/** Replace an object (for rubber-banding) */
	void setIn(int ix, GObject gobj) {
		if (getCurrentAddIns() == null)
			throw new IllegalStateException("setIn with no list!");
		gobj.rememberPageScale(currentPageScale());
		getCurrentAddIns().set(ix, gobj);
	}

	void removeLastIn() {
		List<GObject> l = getCurrentAddIns();
		if (l != null && !l.isEmpty()) {
			l.removeLast();
			annotationsModified = true;
		}
	}

	void removeIn(int ix) {
		getCurrentAddIns().remove(ix);
		annotationsModified = true;
	}

	void deleteAll() {
		getCurrentAddIns().clear();
		annotationsModified = true;
		repaint();
	}

	void deleteSelected() {
		for (GObject obj : getCurrentAddIns()) {
			if (obj.isSelected) {
				getCurrentAddIns().remove(obj);
				annotationsModified = true;
				repaint();
				break;
			}
		}
	}

	public OptionalInt doSearch(String searchStr) {

		logger.finest("Search for " + searchStr);

		for (int pgnum = getPageNumber() + 1; pgnum <= getPageCount(); pgnum++) {
			if (doSearch(pgnum, searchStr)) {
				return OptionalInt.of(pgnum);
			}
		}
		for (int pgnum = 1; pgnum < getPageNumber(); pgnum++) {
			if (doSearch(pgnum, searchStr)) {
				return OptionalInt.of(pgnum);
			}
		}
		return OptionalInt.empty();
	}

	private boolean doSearch(int pgNum, String searchStr) {
		String str = searchStr.toLowerCase();

		textStripper.setStartPage(pgNum);
		textStripper.setEndPage(pgNum);

		try {
			String pageText = textStripper.getText(doc);
			if (pageText.toLowerCase().contains(str)) {
				logger.finest("Found in body on page " + pgNum);
				return true;
			}
		} catch (IOException u) {
			u.printStackTrace();
			return false;
		}
		for (GObject gobj : addIns.get(pgNum - 1)) {
			if (gobj instanceof GText gtx) {
				String text = gtx.getText();
				if (text == null || text.isEmpty()) {
					continue;
				}
				if (text.toLowerCase().contains(str)) {
					logger.finest("Found in gtext on page " + pgNum);
					return true;
				}
			}
		}
		return false;
	}

	void close() {
		try {
			if (doc != null)
				doc.close();
			doc = null;
		} catch (IOException e) {
			System.err.printf("IOException %s, but: Nobody wants to listen to your chuntering.\n", e);
		}
	}

	class MainComponent extends JComponent {
		/**
		 * Draw the stuff on this page, in the correct 1-2-3 order
		 */
		@Override
		protected void paintComponent(Graphics g) {
			if (isAtEnd() || getWidth() <= 0 || getHeight() <= 0) {
				return;
			}
			if (pageNumber < 1 || pageNumber > getPageCount()) {
				throw new IllegalStateException("Ran off end, in paintComponent: pageNumber " + pageNumber);
			}
			try {
				// Use the current page and canvas size so a resize or page turn updates the fit.
				final PageScale scale = pageScale(doc.getPage(pageNumber - 1), getSize(), fitPage);
				scaleX = scale.x();
				scaleY = scale.y();
				// PdfBox leaves the Graphics2D in whatever state it used for the
				// last thing it drew (images set clip and composite, for example).
				// Keep the annotations on the original Swing graphics context.
				final Graphics2D pdfG = (Graphics2D) g.create();
				try {
					if (fitPage) {
						pdfG.setColor(getBackground());
						pdfG.fillRect(0, 0, getWidth(), getHeight());
					}
					renderer.renderPageToGraphics(pageNumber - 1, pdfG, scaleX, scaleY);
				} finally {
					pdfG.dispose();
				}
				// 3) Our annotations, if any
				for (GObject obj : getCurrentAddIns()) {
					obj.draw(g, scale);
				}
			} catch (IOException e) {
				JOptionPane.showMessageDialog(SwingGUI.instance.controlFrame, "Failure: " + e);
			}
		}
	}
}
