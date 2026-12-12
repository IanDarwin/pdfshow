package net.rejmi.pdfshow;

import static org.junit.jupiter.api.Assertions.*;

import java.io.File;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;

class AnnotationFilesTest {

	private static final Path DIR = Path.of("/base/annotations");

	@Test
	void stableAcrossCalls() {
		File f = new File("/home/me/talks/intro.pdf");
		assertEquals(AnnotationFiles.pathFor(f, DIR), AnnotationFiles.pathFor(f, DIR));
	}

	@Test
	void sameNameInDifferentFoldersGetsDifferentFiles() {
		Path a = AnnotationFiles.pathFor(new File("/a/slides.pdf"), DIR);
		Path b = AnnotationFiles.pathFor(new File("/b/slides.pdf"), DIR);
		assertNotEquals(a, b);
		assertTrue(a.getFileName().toString().startsWith("slides.pdf-"));
	}

	@Test
	void equivalentPathsShareAFile() {
		assertEquals(AnnotationFiles.pathFor(new File("/a/x/../slides.pdf"), DIR),
				AnnotationFiles.pathFor(new File("/a/slides.pdf"), DIR));
	}

	@Test
	void nameIsSafeAndShort() {
		Path p = AnnotationFiles.pathFor(new File("/a/we ird:*?\"<>|name" + "n".repeat(200) + ".pdf"), DIR);
		String n = p.getFileName().toString();
		assertEquals(DIR, p.getParent());
		assertTrue(n.endsWith(".ser"));
		assertTrue(n.length() < 100, n);
		assertFalse(n.matches(".*[ :*?\"<>|/\\\\].*"), n);
	}

	@Test
	void defaultDirIsUnderTheUsersPdfshowFolder() {
		Path p = AnnotationFiles.pathFor(new File("/a/b.pdf"));
		assertEquals(Path.of(System.getProperty("user.home"), ".pdfshow", "annotations"), p.getParent());
	}
}
