package net.rejmi.pdfshow;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.File;
import java.nio.file.Path;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DocTabTest {
	@Test
	void canQueryNameDuringPanelConstruction(@TempDir Path dir) throws Exception {
		File file = dir.resolve("slides.pdf").toFile();
		try (PDDocument doc = new PDDocument()) {
			doc.addPage(new PDPage());
			doc.save(file);
		}

		DocTab tab = new DocTab(file) {
			@Override
			public void updateUI() {
				// Nimbus asks for the name during JPanel construction. Exercise
				// that call without changing the look and feel for other tests.
				getName();
				super.updateUI();
			}
		};
		try (PDDocument ignored = tab.doc) {
			assertEquals("slides.pdf", tab.getName());
		}
	}
}
