package net.rejmi.pdfshow;

import java.util.Stack;
import java.awt.Point;

enum Verb { ADD, DELETE, MOVE, SETTING }

/**
 * A basic undo/redo implementation.
 * Only applies to current page - once you move, all changes are lost.
 */
public class Command {
	static Stack undoStack = new Stack();
    static Stack redoStack = new Stack();

	private Verb verb;
	private GObject gObject;
	private Point oldPos, newPos;
	private Setting setting;
	private Object oldValue, newValue;

	Command(Verb verb, GObject gObject) {
		this.verb = verb;
		this.gObject = gObject;
	}
	Command(Verb verb, GObject gObject, Point oldPos, Point newPos) {
		this.verb = verb;
		this.gObject = gObject;
	}

	// N.B. The following factory methods may not call one another to
	// stack their undoability Command object, else
	// you will get an instant StackOverflow exception.
	// Use the constructor instead

	/** The user added a drawing element */
	static Command addGObject(GObject gObject) {
		undoStack.push(new Command(Verb.DELETE, gObject));
		return new Command(Verb.ADD, gObject);
	}

	/** The user deleted a drawing element */
	static Command deleteGObject(GObject gObject) {
		undoStack.push(new Command(Verb.ADD, gObject));
		return new Command(Verb.DELETE, gObject);
	}

	/** The user changed the location of a drawn item */
	static Command moveGObject(GObject gObject, Point oldPos, Point newPos) {
		undoStack.push(new Command(Verb.MOVE, gObject, newPos, oldPos));
		return new Command(Verb.MOVE, gObject, oldPos, newPos);
	}

	// Need more; see the left-side toolbar

	/** The user set a setting */
	static Command changeSetting(Setting setting, Object oldValue, Object newValue) {
		throw new UnsupportedOperationException();
	}

	/** The user moved to a different page; all bets (undos) are off */
	void movedToPage() {
		undoStack.clear();
		redoStack.clear();
	}
}
