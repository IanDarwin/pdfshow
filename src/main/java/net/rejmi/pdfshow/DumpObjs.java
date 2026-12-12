package net.rejmi.pdfshow;

import java.io.*;
import java.util.List;

// Dump the annotations .ser file
// It has a List<GObject> for each slide in the deck.
// JSON might be better as it easier to edit when adding/delling a slide

import net.rejmi.pdfshow.GObject;


public class DumpObjs {
	final static boolean debug = true;

	public static void main(String[] args) throws Exception {
		if (args.length == 0) {
			System.err.println("Usage: DumpObjs annotations-file.ser...");
			System.exit(1);
		} else {
			for (String fname : args) {
				process(fname);
			}
		}
	}

	static void process(String fileName) throws Exception {
		try (var ois = new ObjectInputStream(new FileInputStream(fileName))) {
			Object obj = null;
			int i = 0;
			while ((obj = ois.readObject()) != null) {
				if (debug) {
					System.out.println(i + "->" + obj);
				}
				++i;
				@SuppressWarnings("unchecked")
				List<GObject> list = (List<GObject>)obj;
				for (GObject g : list) {
					System.out.println(g);
				}
			}
		} catch (EOFException eof) {
			System.out.println("All done");
		}
	}
}
