package robotcoder.language;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import robotcoder.RobotAction;

/**
 * Reads a program: turns the player's text into a tree of statements, or explains what is wrong with it.
 *
 * <p>It works line by line. When it meets "repeat", "if" or "to", it reads the lines inside by calling itself
 * until it finds the matching "end". That is how loops inside loops work (this is a "recursive descent parser").
 */
public final class Parser {
	private static final int MOST_TIMES = 1000;
	private static final Set<String> UNIT_WORDS = Set.of("time", "times", "step", "steps", "block", "blocks");
	private static final Set<String> CONDITION_WORDS = Set.of("blocked", "carrying", "front is", "not");

	private record Line(int number, List<String> words) {
		String first() {
			return words.getFirst();
		}

		List<String> rest() {
			return words.subList(1, words.size());
		}

		String text() {
			return String.join(" ", words);
		}
	}

	private final List<Line> lines = new ArrayList<>();
	private final Set<String> blockNames;
	private final Set<String> ownNames = new TreeSet<>();
	private final Map<String, List<Statement>> ownCommands = new HashMap<>();
	private int next; // the line we are about to read

	private Parser(String code, Set<String> blockNames) {
		this.blockNames = blockNames;
		String[] texts = code.split("\\R", -1);
		for (int i = 0; i < texts.length; i++) {
			String text = texts[i].replaceFirst("#.*", "").strip().toLowerCase(Locale.ROOT); // # starts a note
			if (!text.isEmpty()) {
				lines.add(new Line(i + 1, List.of(text.split("\\s+"))));
			}
		}
	}

	/** Block names are lower case with spaces, such as "oak planks". */
	public static Program parse(String code, Set<String> blockNames) throws CodeProblem {
		return new Parser(code, blockNames).program();
	}

	private Program program() throws CodeProblem {
		// First collect the names of the player's own commands, so they can be used above the place they are made.
		for (Line line : lines) {
			if (line.first().equals("to")) {
				addOwnName(line);
			}
		}

		List<Statement> main = new ArrayList<>();
		while (next < lines.size()) {
			Line line = lines.get(next);
			switch (line.first()) {
				case "to" -> {
					next++;
					ownCommands.put(String.join(" ", line.rest()), body(line, "to"));
					next++; // the "end"
				}
				case "end" -> throw new CodeProblem(line.number(),
						"There's an extra 'end' here. Every 'end' needs a 'repeat', 'if' or 'to' above it.");
				case "else" -> throw new CodeProblem(line.number(), "This 'else' has no 'if' above it.");
				default -> main.add(statement());
			}
		}
		if (main.isEmpty()) {
			throw new CodeProblem(1, ownNames.isEmpty()
					? "There's nothing to do yet. Try writing: forward"
					: "You made '" + ownNames.iterator().next() + "', but you never use it. Write its name on a line of its own.");
		}
		return new Program(List.copyOf(main), Map.copyOf(ownCommands));
	}

	private void addOwnName(Line line) throws CodeProblem {
		String name = String.join(" ", line.rest());
		if (name.isEmpty()) {
			throw new CodeProblem(line.number(), "What's your new command called? Write a name, like: to build tower");
		}
		if (alreadyMeansSomething(line)) {
			throw new CodeProblem(line.number(), "I already know '" + name + "'. Give your command a different name.");
		}
		if (!ownNames.add(name)) {
			throw new CodeProblem(line.number(), "You already made a command called '" + name + "'.");
		}
	}

	/** "dig" and "move up 3" can't be names of new commands, but "dig hole" can. */
	private boolean alreadyMeansSomething(Line line) {
		String first = line.rest().getFirst();
		if (Set.of("repeat", "if", "else", "end", "to").contains(first)) {
			return true;
		}
		Line name = new Line(line.number(), line.rest());
		try {
			switch (first) {
				case "move" -> move(name);
				case "turn" -> turn(name);
				default -> action(name, name.words());
			}
			return true;
		} catch (CodeProblem notACommand) {
			return line.rest().size() == 1 && knownWords().contains(first);
		}
	}

	/** Reads the lines inside a block and stops at its "end" (or at the "else" of an "if"). */
	private List<Statement> body(Line opening, String word) throws CodeProblem {
		List<Statement> body = new ArrayList<>();
		while (next < lines.size()) {
			Line line = lines.get(next);
			if (line.first().equals("end") || line.first().equals("else") && word.equals("if")) {
				if (line.words().size() > 1) {
					throw new CodeProblem(line.number(), "Write '" + line.first() + "' on a line of its own.");
				}
				if (body.isEmpty()) {
					throw new CodeProblem(opening.number(), "There's nothing inside this '" + opening.first() + "'.");
				}
				return List.copyOf(body);
			}
			if (line.first().equals("else")) {
				throw new CodeProblem(line.number(), "This 'else' has no 'if' above it.");
			}
			if (line.first().equals("to")) {
				throw new CodeProblem(line.number(), "You can't make a new command inside a '" + opening.first()
						+ "'. Is an 'end' missing above this line?");
			}
			body.add(statement());
		}
		throw new CodeProblem(opening.number(),
				"This '" + opening.first() + "' has no 'end'. Write 'end' after the last line that belongs to it.");
	}

	private Statement statement() throws CodeProblem {
		Line line = lines.get(next++);
		if (ownNames.contains(line.text())) {
			return new Statement.Call(line.number(), line.text());
		}
		return switch (line.first()) {
			case "repeat" -> repeat(line);
			case "if" -> decision(line);
			case "move" -> move(line);
			case "turn" -> turn(line);
			default -> action(line, line.words());
		};
	}

	private Statement repeat(Line line) throws CodeProblem {
		List<String> rest = line.rest();
		if (rest.isEmpty()) {
			throw new CodeProblem(line.number(), "How many times? Write a number, like: repeat 5");
		}
		if (rest.getFirst().equals("until")) {
			Condition condition = condition(line, rest.subList(1, rest.size()));
			return new Statement.RepeatUntil(line.number(), condition, bodyAndEnd(line));
		}
		if (rest.equals(List.of("forever"))) {
			return new Statement.RepeatUntil(line.number(), null, bodyAndEnd(line));
		}
		int times = number(line, rest);
		return new Statement.Repeat(line.number(), times, bodyAndEnd(line));
	}

	private Statement decision(Line line) throws CodeProblem {
		Condition condition = condition(line, line.rest());
		List<Statement> then = body(line, "if");
		List<Statement> otherwise = List.of();
		Line stop = lines.get(next++);
		if (stop.first().equals("else")) {
			otherwise = bodyAndEnd(stop);
		}
		return new Statement.If(line.number(), condition, then, otherwise);
	}

	private List<Statement> bodyAndEnd(Line opening) throws CodeProblem {
		List<Statement> body = body(opening, opening.first());
		next++;
		return body;
	}

	private Condition condition(Line line, List<String> words) throws CodeProblem {
		if (words.isEmpty()) {
			throw new CodeProblem(line.number(), "What should I check? For example: " + line.text() + " blocked");
		}
		List<String> rest = words.subList(1, words.size());
		switch (words.getFirst()) {
			case "not" -> {
				return new Condition.Not(condition(line, rest));
			}
			case "blocked" -> {
				if (rest.isEmpty()) {
					return new Condition.Blocked();
				}
			}
			case "carrying" -> {
				boolean anything = rest.isEmpty() || rest.equals(List.of("blocks")) || rest.equals(List.of("something"));
				return new Condition.Carrying(anything ? null : block(line, rest));
			}
			case "front" -> {
				if (rest.size() > 1 && rest.getFirst().equals("is")) {
					return rest.get(1).equals("not")
							? new Condition.Not(new Condition.FrontIs(block(line, rest.subList(2, rest.size()))))
							: new Condition.FrontIs(block(line, rest.subList(1, rest.size())));
				}
			}
			default -> { }
		}
		String typed = String.join(" ", words);
		throw new CodeProblem(line.number(), "I can't check '" + typed + "'."
				+ or(Spelling.didYouMean(typed, CONDITION_WORDS), " I can check: blocked, carrying torch, front is stone"));
	}

	/** "move forward 3" means the same as "forward 3". */
	private Statement move(Line line) throws CodeProblem {
		Set<String> ways = Set.of("forward", "back", "up", "down");
		return withWay(line, ways, "Which way? Write: move forward, move back, move up or move down");
	}

	private Statement turn(Line line) throws CodeProblem {
		return withWay(line, Set.of("left", "right"), "Which way? Write: turn left or turn right");
	}

	private Statement withWay(Line line, Set<String> ways, String question) throws CodeProblem {
		if (line.rest().isEmpty() || !ways.contains(line.rest().getFirst())) {
			String guess = line.rest().isEmpty() ? "" : Spelling.didYouMean(line.rest().getFirst(), ways);
			throw new CodeProblem(line.number(), or(guess.strip(), question));
		}
		return action(line, line.rest());
	}

	private Statement action(Line line, List<String> words) throws CodeProblem {
		String word = words.getFirst();
		List<String> rest = words.subList(1, words.size());
		for (RobotAction action : RobotAction.values()) {
			if (!action.word().equals(word)) {
				continue;
			}
			if (action == RobotAction.PLACE) {
				return new Statement.Act(line.number(), action, 1, rest.isEmpty() ? null : block(line, rest));
			}
			if (action == RobotAction.DIG && !rest.isEmpty()) {
				throw new CodeProblem(line.number(), "Write only 'dig'. I always dig the block in front of me.");
			}
			return new Statement.Act(line.number(), action, rest.isEmpty() ? 1 : number(line, rest), null);
		}

		Set<String> known = knownWords();
		known.addAll(ownNames);
		String guess = Spelling.didYouMean(line.text(), known);
		throw new CodeProblem(line.number(),
				"I don't know '" + line.text() + "'." + (guess.isEmpty() ? Spelling.didYouMean(word, known) : guess));
	}

	/** Reads "5", "5 times" or "5 blocks". */
	private int number(Line line, List<String> words) throws CodeProblem {
		String digits = words.getFirst();
		boolean extraWords = words.size() > 2 || words.size() == 2 && !UNIT_WORDS.contains(words.get(1));
		if (!digits.matches("\\d+") || extraWords) {
			throw new CodeProblem(line.number(), "I expected a number, but I found '" + String.join(" ", words)
					+ "'. Try: " + line.first() + (line.first().equals("move") || line.first().equals("turn")
					? " " + line.words().get(1) : "") + " 3");
		}
		int number = digits.length() > 6 ? Integer.MAX_VALUE : Integer.parseInt(digits);
		if (number < 1 || number > MOST_TIMES) {
			throw new CodeProblem(line.number(), "Pick a number from 1 to " + MOST_TIMES + ".");
		}
		return number;
	}

	private String block(Line line, List<String> words) throws CodeProblem {
		String name = String.join(" ", words).replace('_', ' ');
		if (!blockNames.contains(name)) {
			throw new CodeProblem(line.number(), name.isEmpty()
					? "Which block? For example: stone"
					: "I don't know a block called '" + name + "'." + Spelling.didYouMean(name, blockNames));
		}
		return name;
	}

	private static Set<String> knownWords() {
		Set<String> words = new TreeSet<>(Set.of("repeat", "if", "else", "end", "to", "move", "turn"));
		for (RobotAction action : RobotAction.values()) {
			words.add(action.word());
		}
		return words;
	}

	private static String or(String text, String otherwise) {
		return text.isEmpty() ? otherwise : text;
	}
}
