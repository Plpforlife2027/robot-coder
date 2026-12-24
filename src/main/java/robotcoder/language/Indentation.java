package robotcoder.language;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Moves the lines inside "repeat", "if" and "to" to the right, so that you can see what belongs together. */
public final class Indentation {
	private static final int SPACES = 2;

	private Indentation() {
	}

	public static String tidy(String code) {
		List<String> tidied = new ArrayList<>();
		int depth = 0;
		for (String line : code.split("\n", -1)) {
			String text = line.stripLeading();
			String firstWord = text.split("[\\s#]", 2)[0].toLowerCase(Locale.ROOT);
			boolean closes = firstWord.equals("end") || firstWord.equals("else");
			boolean opens = List.of("repeat", "if", "to", "else").contains(firstWord);
			if (closes && depth > 0) {
				depth--;
			}
			tidied.add(" ".repeat(depth * SPACES) + text);
			if (opens) {
				depth++;
			}
		}
		return String.join("\n", tidied);
	}
}
