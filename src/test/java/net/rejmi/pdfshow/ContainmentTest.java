package net.rejmi.pdfshow;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Graphics;
import java.util.logging.Logger;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class ContainmentTest {

	@BeforeAll
	static void init() {
		LoggerSetup.init();
	}
	
	Logger logger = Logger.getLogger("pdfshow");

	// Because GObject is abstract.
	class MockGObject extends GObject{
		MockGObject(int x, int y, int width, int height) {
			super(x, y, width, height);
		}

		@Override
		void render(Graphics g) {
			throw new IllegalStateException("render() called on MockGObject");
		}
	};

	@Test void containsULT() {
		logger.fine("ContainmentTest.testContainsULT()");
		assertTrue(new MockGObject(100, 100, -160, -200).contains(-50, -50), "ULT");
	}

	@Test void containsULF() {
		logger.fine("ContainmentTest.testContainsULF()");
		assertFalse(new MockGObject(100, 100, -160, -200).contains(-150, -150), "ULF");
	}

	@Test void containsURT() {
		logger.fine("ContainmentTest.testContainsURT()");
		assertTrue(new MockGObject(100, 100, +160, -200).contains(+150, -50), "URT");
	}

	@Test void containsURF() {
		logger.fine("ContainmentTest.testContainsURF()");
		assertFalse(new MockGObject(100, 100, +160, -200).contains(+300, -150), "URF");
	}

	@Test void containsLLT() {
		logger.fine("ContainmentTest.testContainsLLT()");
		assertTrue(new MockGObject(100, 100, -160, +200).contains(50, 150), "LLT");
	}

	@Test void containsLLF() {
		logger.fine("ContainmentTest.testContainsLLF()");
		assertFalse(new MockGObject(100, 100, -160, +200).contains(-300, 150), "LLF");
	}

	@Test void containsLRT() {
		logger.fine("ContainmentTest.testContainsLRT()");
		assertTrue(new MockGObject(100, 100, +160, +200).contains(150, 150), "LRT");
	}

	@Test void containsLRF() {
		logger.fine("ContainmentTest.testContainsLRF()");
		assertFalse(new MockGObject(100, 100, +160, +200).contains(300, 150), "LRF");
	}
}
