package net.rejmi.pdfshow;

import java.util.List;
import java.util.prefs.Preferences;

/**
 * All the settings for an App should be defined in ONE place.
 * All these settings are persistent.
 */

enum Group {
	// Appears in lower left settings panel
	QuickPanel,
	// Appears in pop-up Settings window
	SettingsWindow,
	// Does not appear in window, but is persistent
	Hidden
}

/* A class that records one setting.
 * Of course it's a class not a record because, well,...
 * Settings are settable!
 */
public class AppSettings {

	// One Preferences to configure them all
	public final Preferences prefs;

	public AppSettings(Preferences prefs) {
		this.prefs = prefs;
	}

	static class AppSetting {

		String name;
		Class<?> clazz; // Data type (boolean, int, string, font, color)
		Object defaultValue;
		String prefsKey;            // Key in persistent Prefs storage
		String labelKey;            // key in Menus bundle,
		Group group;
		// Cached Value
		Object value;


		/**
		 * All-parts constructor
		 */
		public AppSetting(String name, Class clazz, Object defaultValue, String prefsKey, String labelKey, Group group) {
			this.name = name;
			this.clazz = clazz;
			this.defaultValue = defaultValue;
			this.prefsKey = prefsKey;
			this.labelKey = labelKey;
			this.group = group;
		}

		/**
		 * No-args constructor
		 */
		public AppSetting() {
			// empty
		}

		// GETTERS

		// For the number of items we're concerned with here, a linear search is OK.
		public static String get(String name) {
			for (AppSetting as : settings) {
				if (name.equals(as.name)) {
					return as.get(name);
				}
			}
			throw new IllegalArgumentException("Could not find Settings block for " + name);
		}

		public static String getString(String name) {
			return get(name);
		}

		public static boolean getBoolean(String name) {
			return Boolean.parseBoolean(get(name));
		}

		public static int getInt(String name) {
			return Integer.parseInt(get(name).trim());
		}

		// SETTERS

		// For the number of items we're concerned with here, a linear search is OK.
		public static String set(String name, String value) {
			for (AppSetting as : settings) {
				if (name.equals(as.name)) {
					as.set(name, value);
				}
			}
			throw new IllegalArgumentException("Could not find Settings block for " + name);
		}

		public static void setString(String name, String value) {
			set(name, value);
		}

		public static void setBoolean(String name, boolean value) {
			set(name, Boolean.toString(value));
		}

		public static void getInt(String name, int value) {
			set(name, Integer.toString(value));
		}
	}

	// All the settings for this app.
	private static List<AppSetting> settings = List.of(

			// User-settable Prefs
			new AppSetting("Reopen to same page", Boolean.class,
					true,
					"save pagenums", null, Group.SettingsWindow),
			new AppSetting("Save Annotations on close/exit", Boolean.class,
					true,
					"save annotations", null, Group.SettingsWindow),
			new AppSetting("Select after draw", Boolean.class,
					true,
					"one_shot_draw_tools", null, Group.QuickPanel),
			new AppSetting("File Chooser Dir", String.class,
					null,
					"file_chooser_dir", null, Group.Hidden),
			new AppSetting("Fit page keeping aspect ratio", Boolean.class,
					true,
					"fitpage", null, Group.SettingsWindow)
			// More...?
	);
}
