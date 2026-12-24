package robotcoder.language;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

import org.jspecify.annotations.Nullable;

/**
 * Runs a program one action at a time. The robot asks for the next step only when it has finished the last one,
 * because the answer to "if blocked" depends on what the world looks like at that moment.
 *
 * <p>It remembers its place in a pile (a "stack") of frames: one for each block it is inside of, the innermost on top.
 */
public final class Runner {
	private static final int DEEPEST = 200;
	/** More decisions than this without a single action means the program is stuck in a loop. */
	private static final int MOST_THINKING = 10_000;

	/** A place in a list of statements, and whether to start over at the end of it. */
	private static final class Frame {
		final Statement cameFrom;
		final List<Statement> body;
		int position;
		int roundsLeft; // only for "repeat 5"

		Frame(Statement cameFrom, List<Statement> body, int rounds) {
			this.cameFrom = cameFrom;
			this.body = body;
			this.roundsLeft = rounds - 1;
		}

		boolean goesAgain(Senses senses) {
			if (cameFrom instanceof Statement.RepeatUntil loop) {
				return !isOver(loop, senses);
			}
			return roundsLeft-- > 0;
		}
	}

	private final Program program;
	private final Deque<Frame> frames = new ArrayDeque<>();
	private Statement.@Nullable Act acting; // the action being done, such as "forward 3"
	private int actionsLeft;

	public Runner(Program program) {
		this.program = program;
		frames.push(new Frame(program.main().getFirst(), program.main(), 1));
	}

	/** The next thing to do, or null when the program is finished. */
	public @Nullable Step next(Senses senses) throws CodeProblem {
		for (int thinking = 0; thinking < MOST_THINKING; thinking++) {
			if (acting != null && actionsLeft > 0) {
				actionsLeft--;
				return new Step(acting.action(), acting.block(), acting.line());
			}
			if (frames.isEmpty()) {
				return null;
			}

			Frame frame = frames.peek();
			if (frame.position == frame.body.size()) {
				if (frames.size() > 1 && frame.goesAgain(senses)) {
					frame.position = 0;
				} else {
					frames.pop();
				}
				continue;
			}
			enter(frame.body.get(frame.position++), senses);
		}
		int line = frames.isEmpty() ? 1 : frames.peek().cameFrom.line();
		throw new CodeProblem(line, "I'm going round and round without doing anything. Put an action, like 'forward', in the loop.");
	}

	private void enter(Statement statement, Senses senses) throws CodeProblem {
		switch (statement) {
			case Statement.Act act -> {
				acting = act;
				actionsLeft = act.times();
			}
			case Statement.Repeat repeat -> push(repeat, repeat.body(), repeat.times());
			case Statement.RepeatUntil loop -> {
				if (!isOver(loop, senses)) {
					push(loop, loop.body(), 1);
				}
			}
			case Statement.If decision -> {
				List<Statement> chosen = decision.condition().isTrue(senses) ? decision.then() : decision.otherwise();
				push(decision, chosen, 1);
			}
			case Statement.Call call -> push(call, program.ownCommands().get(call.name()), 1);
		}
	}

	private void push(Statement cameFrom, List<Statement> body, int rounds) throws CodeProblem {
		if (frames.size() >= DEEPEST) {
			throw new CodeProblem(cameFrom.line(), "A command keeps using itself and never stops.");
		}
		frames.push(new Frame(cameFrom, body, rounds));
	}

	private static boolean isOver(Statement.RepeatUntil loop, Senses senses) {
		return loop.condition() != null && loop.condition().isTrue(senses);
	}
}
