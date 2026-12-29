package net.rejmi.pdfshow;

import java.awt.Color;
import java.awt.Dialog;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.event.KeyEvent;

import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;

/** A temporary end screen. The tab stays on the last real PDF page. */
public class EndOfShowPane extends JPanel {

	private final JButton back = new JButton("Back to last page");

	EndOfShowPane(Runnable goBack, Runnable closeTab) {
		super(new GridBagLayout());
		setBackground(Color.BLACK);
		JPanel content = new JPanel(new GridLayout(0, 1, 0, 12));
		content.setOpaque(false);
		JLabel title = new JLabel("End of show", JLabel.CENTER);
		title.setFont(title.getFont().deriveFont(Font.BOLD, 24f));
		title.setForeground(Color.WHITE);
		content.add(title);
		back.addActionListener(e -> goBack.run());
		content.add(back);
		JButton close = new JButton("Close tab");
		close.addActionListener(e -> closeTab.run());
		content.add(close);
		add(content);
		for (int key : new int[]{KeyEvent.VK_ESCAPE, KeyEvent.VK_UP, KeyEvent.VK_BACK_SPACE, KeyEvent.VK_K}) {
			registerKeyboardAction(e -> goBack.run(), KeyStroke.getKeyStroke(key, 0),
				WHEN_IN_FOCUSED_WINDOW);
		}
	}

	static void showFor(DocTab tab, Runnable closeTab) {
		JDialog dialog = new JDialog(SwingUtilities.getWindowAncestor(tab),
			"End of show", Dialog.ModalityType.APPLICATION_MODAL);
		dialog.setUndecorated(true);
		dialog.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
		EndOfShowPane pane = new EndOfShowPane(dialog::dispose, () -> {
			dialog.dispose();
			closeTab.run();
		});
		dialog.setContentPane(pane);
		dialog.getRootPane().setDefaultButton(pane.back);
		dialog.pack();
		Dimension size = tab.getSize();
		dialog.setSize(Math.max(size.width, dialog.getWidth()),
			Math.max(size.height, dialog.getHeight()));
		dialog.setLocationRelativeTo(tab);
		dialog.setVisible(true);
	}
}
