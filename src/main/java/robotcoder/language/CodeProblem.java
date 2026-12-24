package robotcoder.language;

/** Something wrong with a player's program, explained in words a beginner understands. */
public class CodeProblem extends Exception {
	private final int line;
	private final String explanation;

	public CodeProblem(int line, String explanation) {
		super("Line " + line + ": " + explanation);
		this.line = line;
		this.explanation = explanation;
	}

	public int line() {
		return line;
	}

	/** The message without "Line 3:" in front. */
	public String explanation() {
		return explanation;
	}
}
