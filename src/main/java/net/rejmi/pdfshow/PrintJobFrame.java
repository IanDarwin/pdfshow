package net.rejmi.pdfshow;

import java.awt.*;
import java.awt.geom.Rectangle2D;
import java.awt.print.PageFormat;
import java.awt.print.Pageable;
import java.awt.print.Printable;
import java.awt.print.PrinterException;
import java.awt.print.PrinterJob;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.InvocationTargetException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.swing.*;
import javax.print.*;
import javax.print.attribute.HashPrintRequestAttributeSet;
import javax.print.attribute.PrintRequestAttributeSet;
import javax.print.attribute.standard.Copies;

import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.rendering.RenderDestination;

/**
 * The "Print Current Tab" dialog, and the code that does the printing.
 */
public class PrintJobFrame extends JFrame {

	private static final String ALL = "All pages", CURRENT = "Current page",
		EVEN = "Even", ODD = "Odd", CUSTOM = "Custom...";
	private static final String[] LAYOUTS = { "Full Page", "2 up", "4 up", "8 up" };
	/** Pages per sheet of paper, corresponding to LAYOUTS */
	private static final int[] PAGES_PER_SHEET = { 1, 2, 4, 8 };

	JFrame parent;

	/** The tab being printed: whichever was current when we were opened */
	private final DocTab tab;
	private final PrintService[] printers = PrintServiceLookup.lookupPrintServices(null, null);

	// UI Controls
	private final JComboBox<String> printerComboBox = new JComboBox<>();
	private final JSpinner copiesSpinner = new JSpinner(new SpinnerNumberModel(1, 1, 100, 1));
	private final JCheckBox annotationsCheckBox = new JCheckBox();
	private final JComboBox<String> layoutComboBox = new JComboBox<>();
	private final JComboBox<String> pageRangeComboBox = new JComboBox<>();
	private final JTextField customRangeField = new JTextField(14);

	PrintJobFrame(JFrame parent) {
		super("Print Current Tab");
		this.parent = parent;
		this.tab = SwingGUI.instance == null ? null : SwingGUI.instance.currentTab;
		if (tab != null) {
			setTitle("Print " + tab.getName());
		}

        JPanel mainPanel = new JPanel(new GridBagLayout());
		// (an "Include Annotations" checkbox that is defaulted to Selected),

        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(8, 12, 8, 12);
        gbc.anchor = GridBagConstraints.WEST;

		if (printers.length == 0) {
			JOptionPane.showMessageDialog(this, "No printers found!", "Error", JOptionPane.ERROR_MESSAGE);
		}
		for (PrintService ps : printers) {
			printerComboBox.addItem(ps.getName());
		}
		final PrintService defaultPrinter = PrintServiceLookup.lookupDefaultPrintService();
		if (defaultPrinter != null) {
			printerComboBox.setSelectedItem(defaultPrinter.getName());
		}

		annotationsCheckBox.setSelected(true);

		List.of(ALL, CURRENT, EVEN, ODD, CUSTOM).forEach(pageRangeComboBox::addItem);
		customRangeField.setToolTipText("Pages and ranges, e.g. 1-3, 5, 8-  (a missing end means the last page)");
		customRangeField.setEnabled(false);
		pageRangeComboBox.addActionListener(e -> {
			final boolean custom = CUSTOM.equals(pageRangeComboBox.getSelectedItem());
			customRangeField.setEnabled(custom);
			if (custom) {
				customRangeField.requestFocusInWindow();
			}
		});

		for (String s : LAYOUTS) {
			layoutComboBox.addItem(s);
		}

        int row = 0;
		addTitleRow(mainPanel, gbc, row++, "Printer and Copies");
        addRow(mainPanel, gbc, row++, "Printer?", printerComboBox);
        addRow(mainPanel, gbc, row++, "Copies?", copiesSpinner);
		addRow(mainPanel, gbc, row++, "Include annotations?", annotationsCheckBox);

		addTitleRow(mainPanel, gbc, row++, "Layout and Pages");
		addRow(mainPanel, gbc, row++, "Pages/Sheet", layoutComboBox);
		addRow(mainPanel, gbc, row++, "Page Range", pageRangeComboBox);
		addRow(mainPanel, gbc, row++, "Custom Pages", customRangeField);

		var bottomPanel = new JPanel();
		var printButton = new JButton("Print");
		printButton.setEnabled(printers.length > 0);
		printButton.addActionListener(e -> doPrinting());
		var cancelButton = new JButton("Cancel");
		cancelButton.addActionListener(e -> dispose());
		getRootPane().setDefaultButton(printButton);

		bottomPanel.add(printButton);
		bottomPanel.add(cancelButton);

		add(mainPanel, BorderLayout.CENTER);
		add(bottomPanel, BorderLayout.SOUTH);

		pack();
		setLocationRelativeTo(parent);
		setVisible(true);
	}

	/*
	 * Add a Title row.
	 */
	private void addTitleRow(JPanel panel, GridBagConstraints gbc, int row, String titleText) {
        gbc.gridy = row;

        // Column 0: Label
        gbc.gridx = 0;
        gbc.weightx = 0.0;
        gbc.fill = GridBagConstraints.NONE;
        JLabel label = new JLabel(titleText);
		Font defaultFont = label.getFont();
		label.setFont(defaultFont.deriveFont(Font.BOLD, defaultFont.getSize() * 1.4F));
        panel.add(label, gbc);
	}

	/*
     * Helper to add a label and any JComponent (JCheckBox, JTextField, JComboBox)
     * in a consistent two-column layout.
     */
    private void addRow(JPanel panel, GridBagConstraints gbc, int row, String labelText, JComponent control) {
        gbc.gridy = row;

        // Column 0: Label
        gbc.gridx = 0;
        gbc.weightx = 0.0;
        gbc.fill = GridBagConstraints.NONE;
        JLabel label = new JLabel(labelText);
        label.setLabelFor(control);
        panel.add(label, gbc);

        // Column 1: Control
        gbc.gridx = 1;
        gbc.weightx = 1.0;
        gbc.fill = (control instanceof JTextField) ? GridBagConstraints.HORIZONTAL : GridBagConstraints.NONE;
        panel.add(control, gbc);
    }

	/**
	 * Gather the settings, and start the job.
	 * The (possibly slow) spooling happens on its own thread; see {@link SheetPrinter}
	 * for how that stays safe with the rest of the program.
	 */
	private void doPrinting() {
		if (tab == null) {
			JOptionPane.showMessageDialog(this, "Nothing to print: no document is open.");
			return;
		}
		final int printerIx = printerComboBox.getSelectedIndex();
		if (printerIx < 0) {
			JOptionPane.showMessageDialog(this, "Please choose a printer.");
			return;
		}
		final List<Integer> pages;
		try {
			pages = selectedPages();
		} catch (IllegalArgumentException ex) {
			JOptionPane.showMessageDialog(this, ex.getMessage(), "Page Range", JOptionPane.ERROR_MESSAGE);
			return;		// Stay open, so the user can fix it
		}

		// Snapshot the annotations now, while we are on the EDT with the user's
		// attention, rather than whenever the print thread gets to them.
		final Map<Integer, List<GObject>> notes = new HashMap<>();
		if (annotationsCheckBox.isSelected()) {
			for (int p : pages) {
				notes.put(p, new ArrayList<>(tab.addIns.get(p)));
			}
		}
		final int perSheet = PAGES_PER_SHEET[layoutComboBox.getSelectedIndex()];
		final int copies = ((Number) copiesSpinner.getValue()).intValue();

		try {
			final PrinterJob job = PrinterJob.getPrinterJob();
			job.setPrintService(printers[printerIx]);
			job.setJobName(tab.getName());
			job.setPageable(new SheetPrinter(tab, pages, notes, perSheet, job.defaultPage()));
			final PrintRequestAttributeSet attrs = new HashPrintRequestAttributeSet();
			attrs.add(new Copies(copies));
			final String where = printers[printerIx].getName();
			Thread.ofPlatform().name("PdfShow print job").start(() -> {
				try {
					SwingGUI.logger.info("Printing %d page(s), %d copies, to \"%s\" via %s".formatted(
						pages.size(), copies, where, job.getClass().getName()));
					job.print(attrs);
					// For CUPS this only means "handed to the system": see lpstat -W all
					SwingGUI.logger.info("Print job for \"%s\" handed to the system".formatted(where));
				} catch (Exception ex) {	// The JDK's print code can throw more than PrinterException
					SwingGUI.logger.log(java.util.logging.Level.WARNING, "Printing failed", ex);
					SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(parent,
						"Printing failed: " + ex, "Print Error", JOptionPane.ERROR_MESSAGE));
				}
			});
			dispose();
		} catch (PrinterException ex) {
			JOptionPane.showMessageDialog(this, "Could not start print job: " + ex.getMessage(),
				"Print Error", JOptionPane.ERROR_MESSAGE);
		}
	}

	/** @return The zero-based indexes of the pages the user asked for, in print order */
	private List<Integer> selectedPages() {
		final int count = tab.getPageCount();
		final List<Integer> pages = new ArrayList<>();
		switch ((String) pageRangeComboBox.getSelectedItem()) {
			case CURRENT -> pages.add(tab.getPageNumber() - 1);
			case EVEN -> {		// Page NUMBERS 2, 4, ... are indexes 1, 3, ...
				for (int i = 1; i < count; i += 2) pages.add(i);
			}
			case ODD -> {
				for (int i = 0; i < count; i += 2) pages.add(i);
			}
			case CUSTOM -> pages.addAll(parsePageRange(customRangeField.getText(), count));
			default -> {
				for (int i = 0; i < count; i++) pages.add(i);
			}
		}
		if (pages.isEmpty()) {
			throw new IllegalArgumentException("There are no such pages in this document.");
		}
		return pages;
	}

	/**
	 * Parse a page range like "1-3, 5, 8-" (a missing start means 1, a missing end the last page).
	 * @param spec The user's text
	 * @param pageCount How many pages the document has
	 * @return Zero-based page indexes, in the order given, without duplicates
	 * @throws IllegalArgumentException with a message fit to show the user
	 */
	static List<Integer> parsePageRange(String spec, int pageCount) {
		final Set<Integer> result = new LinkedHashSet<>();
		if (spec != null) {
			for (String part : spec.trim().split("\\s*,\\s*")) {
				if (part.isEmpty()) {
					continue;
				}
				int from, to;
				try {
					final int dash = part.indexOf('-');
					if (dash < 0) {
						from = to = Integer.parseInt(part);
					} else {
						final String a = part.substring(0, dash).trim(), b = part.substring(dash + 1).trim();
						from = a.isEmpty() ? 1 : Integer.parseInt(a);
						to = b.isEmpty() ? pageCount : Integer.parseInt(b);
					}
				} catch (NumberFormatException e) {
					throw new IllegalArgumentException("Can't understand \"" + part + "\" as a page or a range of pages.");
				}
				if (from < 1 || to > pageCount || from > to) {
					throw new IllegalArgumentException(
						"\"%s\" is not within this document's pages, 1-%d.".formatted(part, pageCount));
				}
				for (int p = from; p <= to; p++) {
					result.add(p - 1);
				}
			}
		}
		if (result.isEmpty()) {
			throw new IllegalArgumentException("Please enter the pages to print, such as 1-3, 5, 8-");
		}
		return new ArrayList<>(result);
	}

	/** @return {width, height} in points, of a page as displayed (after any /Rotate) */
	static double[] displayedSize(PDPage page) {
		final PDRectangle box = page.getCropBox();
		final boolean sideways = page.getRotation() % 180 != 0;
		return sideways ?
			new double[] { box.getHeight(), box.getWidth() } :
			new double[] { box.getWidth(), box.getHeight() };
	}

	/** @return {columns, rows} of pages on a sheet. Slides are normally landscape, so sheets
	 * of them are portrait and are stacked; the reverse for portrait pages. */
	static int[] gridFor(int perSheet, boolean landscapePaper) {
		return switch (perSheet) {
			case 2 -> landscapePaper ? new int[] { 2, 1 } : new int[] { 1, 2 };
			case 4 -> new int[] { 2, 2 };
			case 8 -> landscapePaper ? new int[] { 4, 2 } : new int[] { 2, 4 };
			default -> new int[] { 1, 1 };
		};
	}

	/**
	 * The print job: one "page" for the printer is one sheet, holding 1, 2, 4 or 8 of our pages.
	 * <p>
	 * Threading: PdfBox's renderer and document are not thread-safe, and the GUI paints from
	 * the same ones. So the job runs on its own thread (spooling can be slow), but each sheet
	 * is drawn on the EDT, which takes turns with ordinary painting and also lets us draw the
	 * annotations without racing with the user.
	 */
	static class SheetPrinter implements Pageable, Printable {
		private final DocTab tab;
		private final Map<Integer, List<GObject>> notes;
		private final int perSheet;
		private final PageFormat base;
		/** Each sheet is the (zero-based) indexes of the pages on it */
		private final List<List<Integer>> sheets = new ArrayList<>();

		SheetPrinter(DocTab tab, List<Integer> pages, Map<Integer, List<GObject>> notes,
				int perSheet, PageFormat base) {
			this.tab = tab;
			this.notes = notes;
			this.perSheet = perSheet;
			this.base = base;
			for (int i = 0; i < pages.size(); i += perSheet) {
				sheets.add(pages.subList(i, Math.min(i + perSheet, pages.size())));
			}
		}

		@Override
		public int getNumberOfPages() {
			return sheets.size();
		}

		@Override
		public Printable getPrintable(int sheet) {
			return this;
		}

		/** Full pages are printed to match the page's shape; groups of pages on the opposite. */
		@Override
		public PageFormat getPageFormat(int sheet) {
			final double[] size = displayedSize(tab.doc.getPage(sheets.get(sheet).get(0)));
			final boolean sourceLandscape = size[0] > size[1];
			final boolean landscapePaper = perSheet == 1 ? sourceLandscape : !sourceLandscape;
			final PageFormat pf = (PageFormat) base.clone();
			pf.setOrientation(landscapePaper ? PageFormat.LANDSCAPE : PageFormat.PORTRAIT);
			return pf;
		}

		@Override
		public int print(Graphics g, PageFormat pf, int sheet) throws PrinterException {
			if (sheet >= sheets.size()) {
				return NO_SUCH_PAGE;
			}
			final Runnable draw = () -> {
				try {
					drawSheet((Graphics2D) g, pf, sheets.get(sheet));
				} catch (IOException e) {
					throw new UncheckedIOException(e);
				}
			};
			try {
				if (SwingUtilities.isEventDispatchThread()) {
					draw.run();
				} else {
					SwingUtilities.invokeAndWait(draw);
				}
			} catch (InvocationTargetException e) {
				throw new PrinterException("Rendering failed: " + e.getCause());
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
				throw new PrinterException("Interrupted");
			}
			return PAGE_EXISTS;
		}

		/** Draw one sheet. Must be called on the EDT. */
		void drawSheet(Graphics2D g, PageFormat pf, List<Integer> pageIxs) throws IOException {
			final int[] grid = gridFor(perSheet, pf.getOrientation() != PageFormat.PORTRAIT);
			final double cellW = pf.getImageableWidth() / grid[0];
			final double cellH = pf.getImageableHeight() / grid[1];
			final double pad = perSheet > 1 ? 6 : 0;	// points

			for (int k = 0; k < pageIxs.size(); k++) {
				final int pageIx = pageIxs.get(k);
				final double[] size = displayedSize(tab.doc.getPage(pageIx));
				final double availW = cellW - 2 * pad, availH = cellH - 2 * pad;
				// Fit the page to its cell, as large as will go, and centered
				final float scale = (float) Math.min(availW / size[0], availH / size[1]);
				final double w = size[0] * scale, h = size[1] * scale;
				final double x = pf.getImageableX() + (k % grid[0]) * cellW + pad + (availW - w) / 2;
				final double y = pf.getImageableY() + (k / grid[0]) * cellH + pad + (availH - h) / 2;

				final Graphics2D cell = (Graphics2D) g.create();
				try {
					cell.translate(x, y);
					if (perSheet > 1) {		// Outline each page, so white-edged slides show up
						cell.setColor(Color.LIGHT_GRAY);
						cell.setStroke(new BasicStroke(0.5f));
						cell.draw(new Rectangle2D.Double(0, 0, w, h));
					}
					cell.clip(new Rectangle2D.Double(0, 0, w, h));

					// PdfBox leaves its Graphics in whatever state it last used (see DocTab),
					// so it gets a copy, and the annotations get another.
					final Graphics2D pdfG = (Graphics2D) cell.create();
					try {
						tab.renderer.renderPageToGraphics(pageIx, pdfG, scale, scale, RenderDestination.PRINT);
					} finally {
						pdfG.dispose();
					}
					final Graphics2D notesG = (Graphics2D) cell.create();
					try {
						// GObjects scale themselves from the scale they were drawn at
						// to the one we give them: points per PDF point is what we have.
						final DocTab.PageScale printScale = new DocTab.PageScale(scale, scale);
						for (GObject obj : notes.getOrDefault(pageIx, List.of())) {
							final boolean wasSelected = obj.isSelected;
							obj.isSelected = false;		// No red selection box on paper
							try {
								obj.draw(notesG, printScale);
							} finally {
								obj.isSelected = wasSelected;
							}
						}
					} finally {
						notesG.dispose();
					}
				} finally {
					cell.dispose();
				}
			}
		}
	}

	// Only for testing - remove when final.
	public static void main(String[] args) {
		new PrintJobFrame(null);
	}
}
