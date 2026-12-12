package net.rejmi.pdfshow;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.border.TitledBorder;
import java.awt.*;

import static net.rejmi.pdfshow.Constants.*;

/** Initial sketch of a Settings window.
 * The "Settings" in the left toolbar is for things you might change often;
 * this SettingsWindow is for things that are more global in scope.
 * Sample usage:
 * JButton openSettings = new JButton("Open Settings");
 * openSettings.addActionListener(e -> new SettingsWindow().setVisible(true));
 */
public class SettingsWindow extends JFrame {

    private final JCheckBox saveAnnotationsCheck;
    private final JCheckBox restoreAnnotationsCheck;
    private final JCheckBox reopenLastPageCheck;
	private final JTextField slideShowInterval;
	private final SwingGUI parent;

    public SettingsWindow(SwingGUI parent) {
        super("Settings");
		this.parent = parent;

        JCheckBox aspectFittingCheck;

        JPanel contentPane = new JPanel(new BorderLayout(10, 10));
        contentPane.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(UIManager.getColor("controlShadow")),
                new EmptyBorder(16, 16, 16, 16)
        ));

        // Main form container using GridBagLayout for clean two-column alignment
        JPanel formPanel = new JPanel(new GridBagLayout());
        formPanel.setBorder(BorderFactory.createTitledBorder(
                BorderFactory.createEtchedBorder(),
                "Document & Annotation Preferences",
                TitledBorder.LEFT,
                TitledBorder.TOP
        ));

        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(8, 12, 8, 12);
        gbc.anchor = GridBagConstraints.WEST;

        // Initialize boolean controls
        saveAnnotationsCheck = new JCheckBox();
        restoreAnnotationsCheck = new JCheckBox();
        reopenLastPageCheck = new JCheckBox();
        aspectFittingCheck = new JCheckBox();
		slideShowInterval = new JTextField(5);

		// Show current values from the settings store
		final AppSettings settings = AppSettings.shared();
		saveAnnotationsCheck.setSelected(settings.get(Setting.SAVE_ANNOTATIONS));
		reopenLastPageCheck.setSelected(settings.get(Setting.SAVE_PAGE_NUMBERS));
		aspectFittingCheck.setSelected(settings.get(Setting.FIT_PAGE));
		slideShowInterval.setText(Integer.toString(settings.get(Setting.SLIDE_TIME)));

        int row = 0;
        addSettingRow(formPanel, gbc, row++, "Save annotations on exit?", saveAnnotationsCheck);
        addSettingRow(formPanel, gbc, row++, "Restore annotations on open?", restoreAnnotationsCheck);
        addSettingRow(formPanel, gbc, row++, "Slide show interval (seconds)", slideShowInterval);
        addSettingRow(formPanel, gbc, row++, "Re-open at last page viewed?", reopenLastPageCheck);
        addSettingRow(formPanel, gbc, row++, "Keep Page Aspect Ratio", aspectFittingCheck);

        // Example of how a future text setting fits into this layout:
        // JTextField authorField = new JTextField(15);
        // addSettingRow(formPanel, gbc, row++, "Default annotation author:", authorField);

        // Set defaults here?
		// XXX

        // ActionListeners for settings

		// Apply on Enter (complaining if bad) and when focus leaves (quietly reverting if bad)
		java.util.function.Consumer<Boolean> applySlideTime = complain -> {
			var text = slideShowInterval.getText().trim();
			try {
				int n = Integer.parseInt(text);
				if (!Setting.SLIDE_TIME.isValid(n)) {
					throw new NumberFormatException("out of range");
				}
				settings.set(Setting.SLIDE_TIME, n);
			} catch (NumberFormatException ex) {
				if (complain) {
					JOptionPane.showMessageDialog(this,
						"Slide show interval must be a whole number of seconds, 1 to 3600: " + text);
				}
				slideShowInterval.setText(Integer.toString(settings.get(Setting.SLIDE_TIME)));
			}
		};
		slideShowInterval.addActionListener(e -> applySlideTime.accept(true));
		slideShowInterval.addFocusListener(new java.awt.event.FocusAdapter() {
			@Override public void focusLost(java.awt.event.FocusEvent e) {
				applySlideTime.accept(false);
			}
		});

        saveAnnotationsCheck.addActionListener(e ->
                settings.set(Setting.SAVE_ANNOTATIONS, saveAnnotationsCheck.isSelected())
        );

        restoreAnnotationsCheck.addActionListener(e ->
                System.out.println("Restore annotations on open: " + restoreAnnotationsCheck.isSelected())
        );

        reopenLastPageCheck.addActionListener(e ->
                settings.set(Setting.SAVE_PAGE_NUMBERS, reopenLastPageCheck.isSelected())
        );

        aspectFittingCheck.addActionListener(e ->
				settings.set(Setting.FIT_PAGE, aspectFittingCheck.isSelected())
        );

        contentPane.add(formPanel, BorderLayout.CENTER);

        // Done button at BorderLayout.SOUTH
        JPanel buttonPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        JButton doneButton = new JButton("Done");
        doneButton.addActionListener(e -> dispose());
        buttonPanel.add(doneButton);
        contentPane.add(buttonPanel, BorderLayout.SOUTH);

        setLayout(new BorderLayout());
        add(contentPane, BorderLayout.CENTER);

        pack();
    }

    /**
     * Helper method to add a label and any JComponent (JCheckBox, JTextField, JComboBox)
     * in a consistent two-column layout.
     */
    private void addSettingRow(JPanel panel, GridBagConstraints gbc, int row, String labelText, JComponent control) {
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
}
