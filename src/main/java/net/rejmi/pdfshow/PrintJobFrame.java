package net.rejmi.pdfshow;

import java.awt.*;
import javax.swing.*;

public class PrintJobFrame extends JFrame {

	JFrame parent;

	PrintJobFrame(JFrame parent) {
		super("Print Current Tab");
		this.parent = parent;

		JPanel mainPanel = new JPanel();
		mainPanel.add(new JLabel("Not implemented yet"));
		// XXX Implement me!
		// This needs to be filled out with the usual settings like printer, #copies, page
		// range (all, current, even, odd or custom), include/exclude annotations
		// (an "Include Annotations" checkbox that is defaulted to Selected),
		// 1-2-or-4 up, (others?). And the Print button should do the actual work.

		add(mainPanel, BorderLayout.CENTER);

		var bottomPanel = new JPanel();
		add(bottomPanel, BorderLayout.SOUTH);
		var printButton = new JButton("Print");
		printButton.setEnabled(false);
		var cancelButton = new JButton("Cancel");
		cancelButton.addActionListener(e -> dispose());

		bottomPanel.add(printButton);
		bottomPanel.add(cancelButton);

		pack();
		setLocationRelativeTo(parent);
		setVisible(true);
	}
}
