package net.rejmi.pdfshow;

import java.util.Objects;
import java.util.function.Predicate;

/**
 * Immutable descriptor of one persisted user setting: its key, value type, default, validation, and how the UI should present it.
 * Descriptors hold no state; values live in {@link AppSettings}.
 * <p>
 * All settings are declared here, in one place. Existing key strings (including
 * the ones with spaces) are kept so users' stored preferences carry over.
 */
public final class Setting<T> {

	/** The value types Preferences can store natively. (Font and color are session-only, see GObject.) */
	public enum Type { BOOLEAN, INT, STRING }

	/** Where the UI should show this setting. */
	public enum Group { QUICK, GLOBAL, HIDDEN }

	private final String key;
	private final Type type;
	private final T defaultValue;
	private final Predicate<T> validator;
	private final String labelKey;
	private final Group group;
	private final boolean restartRequired;

	private Setting(String key, Type type, T defaultValue, Predicate<T> validator,
			String labelKey, Group group, boolean restartRequired) {
		Objects.requireNonNull(key);
		if (key.isEmpty() || key.length() > java.util.prefs.Preferences.MAX_KEY_LENGTH) {
			throw new IllegalArgumentException("Bad key length: " + key);
		}
		this.key = key;
		this.type = Objects.requireNonNull(type);
		this.defaultValue = Objects.requireNonNull(defaultValue);
		this.validator = validator == null ? v -> true : validator;
		if (!this.validator.test(defaultValue)) {
			throw new IllegalArgumentException("Default fails validation for " + key);
		}
		this.labelKey = labelKey == null ? key : labelKey;
		this.group = group;
		this.restartRequired = restartRequired;
	}

	public String key() { return key; }
	public Type type() { return type; }
	public T defaultValue() { return defaultValue; }
	/** Key in the "Menus" resource bundle for the UI label */
	public String labelKey() { return labelKey; }
	public Group group() { return group; }
	public boolean restartRequired() { return restartRequired; }
	public boolean isValid(T value) { return value != null && validator.test(value); }

	/** Builder-style tweaks return a new descriptor */
	public Setting<T> group(Group g) {
		return new Setting<>(key, type, defaultValue, validator, labelKey, g, restartRequired);
	}
	public Setting<T> label(String bundleKey) {
		return new Setting<>(key, type, defaultValue, validator, bundleKey, group, restartRequired);
	}
	public Setting<T> needsRestart() {
		return new Setting<>(key, type, defaultValue, validator, labelKey, group, true);
	}

	@Override public String toString() { return "Setting[" + key + "]"; }

	// ---- Factories ----

	public static Setting<Boolean> bool(String key, boolean def) {
		return new Setting<>(key, Type.BOOLEAN, def, null, null, Group.GLOBAL, false);
	}

	public static Setting<Integer> integer(String key, int def, int min, int max) {
		return new Setting<>(key, Type.INT, def, v -> v >= min && v <= max, null, Group.GLOBAL, false);
	}

	public static Setting<String> string(String key, String def) {
		return new Setting<>(key, Type.STRING, def, null, null, Group.GLOBAL, false);
	}

	// ================= The catalog of all settings =================
	// Keys with spaces are legacy; new settings use snake_case.

	public static final Setting<Boolean> SAVE_PAGE_NUMBERS = bool("save pagenums", true).label("memoryBox.label").group(Group.GLOBAL);
	public static final Setting<Boolean> SAVE_ANNOTATIONS  = bool("save annotations", true).label("saveAnnoBox.label").group(Group.GLOBAL);
	public static final Setting<Boolean> RESTORE_ANNOTATIONS = bool("restore_annotations", true).label("restoreAnnoBox.label").group(Group.GLOBAL);
	public static final Setting<Boolean> ONE_SHOT_TOOLS    = bool("one_shot_draw_tools", true).label("oneShotBox.label").group(Group.QUICK);
	public static final Setting<Boolean> FIT_PAGE          = bool("fitpage", true).label("fitPageBox.label").group(Group.GLOBAL).needsRestart();
	public static final Setting<Boolean> KEEP_MARKER_YELLOW = bool("keepYellow", true).label("keepMarkerYellowLabel").group(Group.GLOBAL);
	public static final Setting<Integer> SLIDE_TIME        = integer("slide_time", 10, 1, 3600).label("slideDelayButton.label").group(Group.GLOBAL);
	public static final Setting<Integer> LINE_THICKNESS    = integer("line_thickness", 3, 1, 50).label("lineWidthButton.label").group(Group.QUICK);
	public static final Setting<String>  FILECHOOSER_DIR   = string("file_chooser_dir", "").group(Group.HIDDEN);

	/** Everything above, in UI order, for views that generate themselves from descriptors */
	public static final java.util.List<Setting<?>> ALL = java.util.List.of(
		SAVE_PAGE_NUMBERS, SAVE_ANNOTATIONS, RESTORE_ANNOTATIONS, ONE_SHOT_TOOLS, FIT_PAGE,
		SLIDE_TIME, LINE_THICKNESS, FILECHOOSER_DIR);
}
