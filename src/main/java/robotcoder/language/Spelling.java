package robotcoder.language;

import java.util.Collection;
import java.util.Comparator;

import org.jspecify.annotations.Nullable;

/** Finds the word a player probably meant. */
final class Spelling {
	private Spelling() {
	}

	/** Returns " Did you mean 'torch'?", or nothing if no word comes close. */
	static String didYouMean(String typed, Collection<String> known) {
		String guess = closest(typed, known);
		return guess == null ? "" : " Did you mean '" + guess + "'?";
	}

	static @Nullable String closest(String typed, Collection<String> known) {
		int allowed = Math.max(1, typed.length() / 3); // longer words may have more mistakes
		Comparator<String> shortestFirst = Comparator.comparingInt(String::length).thenComparing(Comparator.naturalOrder());

		String similar = known.stream()
				.filter(word -> mistakes(typed, word) <= allowed)
				.min(Comparator.<String>comparingInt(word -> mistakes(typed, word)).thenComparing(shortestFirst))
				.orElse(null);
		if (similar != null) {
			return similar;
		}
		// "planks" isn't misspelled, it's only not exact enough: suggest "oak planks"
		return known.stream().filter(word -> (" " + word + " ").contains(" " + typed + " ")).min(shortestFirst).orElse(null);
	}

	/**
	 * How many mistakes turn one word into the other: a wrong, missing, extra or swapped letter counts as one.
	 * Each cell of the table answers that for the first i letters of one word and the first j of the other.
	 */
	static int mistakes(String a, String b) {
		int[][] table = new int[a.length() + 1][b.length() + 1];
		for (int i = 0; i <= a.length(); i++) {
			for (int j = 0; j <= b.length(); j++) {
				if (i == 0 || j == 0) {
					table[i][j] = i + j;
					continue;
				}
				int wrong = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
				int best = Math.min(table[i - 1][j - 1] + wrong, Math.min(table[i - 1][j], table[i][j - 1]) + 1);
				boolean swapped = i > 1 && j > 1
						&& a.charAt(i - 1) == b.charAt(j - 2) && a.charAt(i - 2) == b.charAt(j - 1);
				table[i][j] = swapped ? Math.min(best, table[i - 2][j - 2] + 1) : best;
			}
		}
		return table[a.length()][b.length()];
	}
}
