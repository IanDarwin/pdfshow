package net.rejmi.pdfshow;

import java.awt.*;
import javax.swing.*;
import javax.print.*;

public class PrintJobFrame extends JFrame {

	JFrame parent;

	// UI Controls
	private final JComboBox<String> printerComboBox = new JComboBox<>();
	private final JSpinner copiesSpinner = new JSpinner(new SpinnerNumberModel(0, 0, 100, 1));
	private final JCheckBox annotationsCheckBox = new JCheckBox();
	private final JComboBox<String> layoutComboBox = new JComboBox<>();
	private final JComboBox<String> pageRangeComboBox = new JComboBox<>();

	PrintJobFrame(JFrame parent) {
		super("Print Current Tab");
		this.parent = parent;

        JPanel mainPanel = new JPanel(new GridBagLayout());
		// (an "Include Annotations" checkbox that is defaulted to Selected),

        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(8, 12, 8, 12);
        gbc.anchor = GridBagConstraints.WEST;

		PrintService[] printers = PrintServiceLookup.lookupPrintServices(null, null);
		if (printers.length == 0) {
			JOptionPane.showMessageDialog(this, "No printers found!", "Error", JOptionPane.ERROR_MESSAGE);
		}
		for (PrintService ps : printers) {
			printerComboBox.addItem(ps.getName());
		}

		copiesSpinner.setValue(1);

		annotationsCheckBox.setSelected(true);

		java.util.List<String> pageRanges = java.util.List.of(
			"All pages",
			"Current page",
			"Even",
			"Odd",
			"Custom..."
		);
		pageRanges.forEach(s -> pageRangeComboBox.addItem(s));

		java.util.List<String> layouts = java.util.List.of(
			"Full Page",
			"2 up",
			"4 up",
			"8 up"
		);
		layouts.forEach(s -> layoutComboBox.addItem(s));

        int row = 0;
		addTitleRow(mainPanel, gbc, row++, "Printer and Copies");
        addRow(mainPanel, gbc, row++, "Printer?", printerComboBox);
        addRow(mainPanel, gbc, row++, "Copies?", copiesSpinner);
		addRow(mainPanel, gbc, row++, "Include annotations?", annotationsCheckBox);

		addTitleRow(mainPanel, gbc, row++, "Layout and Pages");
		addRow(mainPanel, gbc, row++, "Copies/Page", layoutComboBox);
		addRow(mainPanel, gbc, row++, "Page Range", pageRangeComboBox);

		var bottomPanel = new JPanel();
		var printButton = new JButton("Print");
		printButton.addActionListener(e -> doPrinting());
		var cancelButton = new JButton("Cancel");
		cancelButton.addActionListener(e -> dispose());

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

	private void doPrinting() {
		JOptionPane.showMessageDialog(parent, "Not implemented, sorry");
		// XXX Implement me!
		dispose();
	}

	// Only for testing - remove when final.
	public static void main(String[] args) {
		new PrintJobFrame(null);
	}
}
