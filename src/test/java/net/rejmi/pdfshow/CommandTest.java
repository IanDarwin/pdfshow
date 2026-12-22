package net.rejmi.pdfshow;

import net.rejmi.pdfshow.Command;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class CommandTest {

	@Test
	public void testAddGObject() {

		Command command = Command.addGObject(new GArrow(10,10, 30, 30));
		assertEquals(1, Command.undoStack.size());
		assertEquals(0, Command.redoStack.size());
	}

}
