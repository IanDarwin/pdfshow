package net.rejmi.pdfshow;

import java.awt.AWTEvent;
import java.awt.Color;
import java.awt.Font;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.event.KeyEvent;

import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.KeyStroke;

/** A temporary end screen. The tab stays on the last real PDF page. */
public class EndOfShowPane extends JPanel {

	private final JButton back = new JButton("Back to last page");

	EndOfShowPane(Runnable goBack, Runnable closeTab) {
		super(new GridBagLayout());
		setBackground(Color.BLACK);
		// Don't pass clicks and drags on the background to the annotation tools.
		enableEvents(AWTEvent.MOUSE_EVENT_MASK | AWTEvent.MOUSE_MOTION_EVENT_MASK);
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
		registerKeyboardAction(e -> goBack.run(), KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0),
			WHEN_IN_FOCUSED_WINDOW);
		for (int key : new int[]{KeyEvent.VK_UP, KeyEvent.VK_BACK_SPACE, KeyEvent.VK_K}) {
			registerKeyboardAction(e -> goBack.run(), KeyStroke.getKeyStroke(key, 0),
				WHEN_ANCESTOR_OF_FOCUSED_COMPONENT);
		}
	}

	void focusBackButton() {
		back.requestFocusInWindow();
	}
}
