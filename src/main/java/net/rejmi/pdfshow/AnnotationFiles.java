package net.rejmi.pdfshow;

import java.io.File;
import java.nio.file.Path;

/**
 * Where saved annotations live: one file per PDF in ~/.pdfshow/annotations,
 * named from the PDF's name (for humans) plus a hash of its full path (for uniqueness),
 * e.g. "talk.pdf" in /home/me/x becomes "talk.pdf-3fa9c01d77b2e864.ser".
 * Same-named PDFs in different folders therefore never share annotations,
 * and the location no longer depends on the directory the app was started from.
 */
final class AnnotationFiles {

	static final String EXT = ".ser";
	private static final int MAX_NAME_PART = 60;

	private AnnotationFiles() {}

	/** The directory used by the app */
	static Path defaultDir() {
		return Path.of(System.getProperty("user.home"), ".pdfshow", "annotations");
	}

	static Path pathFor(File pdf) {
		return pathFor(pdf, defaultDir());
	}

	static Path pathFor(File pdf, Path dir) {
		String name = pdf.getName().replaceAll("[^\\p{L}\\p{N}._-]", "_");
		if (name.length() > MAX_NAME_PART) {
			name = name.substring(0, MAX_NAME_PART);
		}
		return dir.resolve(name + "-" + PageMemory.pathHash(pdf) + EXT);
	}
}
