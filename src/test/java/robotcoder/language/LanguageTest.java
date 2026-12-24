package robotcoder.language;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.StringJoiner;

import org.jspecify.annotations.Nullable;
import robotcoder.RobotAction;
import robotcoder.lesson.Journey;
import robotcoder.lesson.Lesson;

/** Runs programs on a pretend robot and compares what it does, or what it complains about, with what we expect. */
public class LanguageTest {
	private static final Set<String> BLOCKS = Set.of("stone", "torch", "oak planks", "birch planks", "bricks", "dirt");
	private static final List<String> FAILURES = new ArrayList<>();
	private static int tests;

	/** A robot in a row of free spaces that ends at a wall. */
	private static class PretendRobot implements Senses {
		int freeSpaces = 3;
		String front = "stone";
		String carrying = "torch";

		@Override
		public boolean blocked() {
			return freeSpaces == 0;
		}

		@Override
		public boolean carrying(@Nullable String block) {
			return block == null || block.equals(carrying);
		}

		@Override
		public boolean frontIs(String block) {
			return blocked() && block.equals(front);
		}
	}

	public static void main(String[] args) {
		simplePrograms();
		loops();
		decisions();
		ownCommands();
		mistakes();
		stuckPrograms();
		indentation();
		lessons();

		FAILURES.forEach(System.out::println);
		System.out.println(tests - FAILURES.size() + " of " + tests + " language tests passed");
		if (!FAILURES.isEmpty()) {
			System.exit(1);
		}
	}

	private static void simplePrograms() {
		does("forward", "forward");
		does("forward\nleft\ndig", "forward left dig");
		does("forward 3", "forward forward forward");
		does("move forward 2\nturn right", "forward forward right");
		does("Move  Up 2 blocks", "up up");
		does("  FORWARD  # go!\n\n# only a note\nback", "forward back");
		does("forward\r\nback", "forward back"); // lines from Windows
		does("place\nplace torch\nplace oak planks\nplace oak_planks", "place place:torch place:oak planks place:oak planks");
	}

	private static void loops() {
		does("repeat 3\nup\nend", "up up up");
		does("repeat 2 times\nup\ndig\nend\ndown", "up dig up dig down");
		does("repeat 2\nup\nrepeat 3\nleft\nend\nend", "up left left left up left left left");
		does("repeat until blocked\nforward\nend\nleft", "forward forward forward left");
		does("repeat until not blocked\nforward\nend\nleft", "left"); // already true, so the loop is skipped
		doesFirst("repeat forever\nleft\nend", 50, "left ".repeat(50).strip());
	}

	private static void decisions() {
		does("if blocked\ndig\nend\nup", "up");
		does("if not blocked\ndig\nend\nup", "dig up");
		does("if blocked\ndig\nelse\nforward\nend", "forward");
		does("repeat 4\nif blocked\ndig\nelse\nforward\nend\nend", "forward forward forward dig"); // asks again every time
		does("forward 3\nif front is stone\ndig\nend", "forward forward forward dig");
		does("forward 3\nif front is dirt\ndig\nend", "forward forward forward");
		does("forward 3\nif front is not dirt\ndig\nend", "forward forward forward dig");
		does("if carrying torch\nplace torch\nend", "place:torch");
		does("if carrying stone\nplace\nelse\nleft\nend", "left");
		does("if carrying blocks\nplace\nend", "place");
	}

	private static void ownCommands() {
		does("to build tower\nrepeat 2\nplace\nup\nend\nend\nbuild tower\nleft\nbuild tower",
				"place up place up left place up place up");
		does("hop\nto hop\nup\nforward\ndown\nend", "up forward down"); // used above the place it is made
		does("to spin\nleft 4\nend\nto dance\nspin\nup\nspin\nend\ndance", "left left left left up left left left left");
		does("to dig hole\ndig\nforward\nend\ndig hole\ndig", "dig forward dig");
	}

	private static void mistakes() {
		complains("", "Line 1: There's nothing to do yet. Try writing: forward");
		complains("forwrd", "Line 1: I don't know 'forwrd'. Did you mean 'forward'?");
		complains("forward\nplce torch", "Line 2: I don't know 'plce torch'. Did you mean 'place'?");
		complains("jump", "Line 1: I don't know 'jump'.");
		complains("move", "Line 1: Which way? Write: move forward, move back, move up or move down");
		complains("turn lft", "Line 1: Did you mean 'left'?");
		complains("place tocrh", "Line 1: I don't know a block called 'tocrh'. Did you mean 'torch'?");
		complains("place planks", "Line 1: I don't know a block called 'planks'. Did you mean 'oak planks'?");
		complains("dig stone", "Line 1: Write only 'dig'. I always dig the block in front of me.");
		complains("forward five", "Line 1: I expected a number, but I found 'five'. Try: forward 3");
		complains("move up lots", "Line 1: I expected a number, but I found 'lots'. Try: move up 3");
		complains("forward 0", "Line 1: Pick a number from 1 to 1000.");
		complains("repeat 99999999999999\nup\nend", "Line 1: Pick a number from 1 to 1000.");
		complains("repeat\nup\nend", "Line 1: How many times? Write a number, like: repeat 5");
		complains("up\nrepeat 3\nup", "Line 2: This 'repeat' has no 'end'. Write 'end' after the last line that belongs to it.");
		complains("repeat 2\nif blocked\nup\nend",
				"Line 1: This 'repeat' has no 'end'. Write 'end' after the last line that belongs to it.");
		complains("if blocked\nup\nelse\ndown", "Line 3: This 'else' has no 'end'. Write 'end' after the last line that belongs to it.");
		complains("repeat 3\nend", "Line 1: There's nothing inside this 'repeat'.");
		complains("up\nend", "Line 2: There's an extra 'end' here. Every 'end' needs a 'repeat', 'if' or 'to' above it.");
		complains("else", "Line 1: This 'else' has no 'if' above it.");
		complains("if\nup\nend", "Line 1: What should I check? For example: if blocked");
		complains("if bloked\nup\nend", "Line 1: I can't check 'bloked'. Did you mean 'blocked'?");
		complains("if raining\nup\nend", "Line 1: I can't check 'raining'. I can check: blocked, carrying torch, front is stone");
		complains("to\nup\nend", "Line 1: What's your new command called? Write a name, like: to build tower");
		complains("to dig\nup\nend\ndig", "Line 1: I already know 'dig'. Give your command a different name.");
		complains("to hop\nup\nend\nto hop\nup\nend\nhop", "Line 4: You already made a command called 'hop'.");
		complains("to hop\nup\nend", "Line 1: You made 'hop', but you never use it. Write its name on a line of its own.");
		complains("to hop\nup\nto spin\nleft\nend\nend\nhop",
				"Line 3: You can't make a new command inside a 'to'. Is an 'end' missing above this line?");
		complains("to build tower\nup\nend\nbuild twoer", "Line 4: I don't know 'build twoer'. Did you mean 'build tower'?");
	}

	private static void stuckPrograms() {
		complains("repeat forever\nif blocked\ndig\nend\nend",
				"Line 1: I'm going round and round without doing anything. Put an action, like 'forward', in the loop.");
		complains("to again\nagain\nend\nagain", "Line 2: A command keeps using itself and never stops.");
	}

	private static void indentation() {
		tidies("repeat 2\nup\nend\nup", "repeat 2\n  up\nend\nup");
		tidies("if blocked\ndig\n      else\nrepeat 2\nup\nend\nend", "if blocked\n  dig\nelse\n  repeat 2\n    up\n  end\nend");
		tidies("to hop # jump\nup\n", "to hop # jump\n  up\n  "); // the empty line is where they type next
		tidies("end\nup", "end\nup"); // an extra "end" does no harm
		tidies("repeat 2\n  # end of the line\nup", "repeat 2\n  # end of the line\n  up");
		tidies("", "");
	}

	private static void tidies(String code, String expected) {
		compare(code, expected, Indentation.tidy(code));
		compare(code, expected, Indentation.tidy(expected)); // tidying twice changes nothing more
	}

	private static void lessons() {
		Lesson first = Lesson.FIRST_STEPS;
		lesson(first, "forward 3\nturn left\nturn left\nforward 3", "passed");
		lesson(first, "repeat 2\nforward 3\nturn right 2\nend\nturn right 2", "passed");
		lesson(first, "to there\nforward 3\nleft 2\nend\nthere\nforward 3", "passed");
		lesson(first, "forward 2\nleft 2\nforward 2", "Your robot didn't get to 3 blocks forward. Try: forward 3");
		lesson(first, "forward 3", "Your robot isn't back home yet. It has to walk back as far as it went.");
		lesson(first, "forward 3\nleft\nforward 3", "Your robot isn't back home yet. It has to walk back as far as it went.");
		lesson(first, "forward 3\nback 3", "Your robot came back without turning around. Turning left twice does that.");

		Lesson again = Lesson.AGAIN_AND_AGAIN;
		lesson(again, "repeat 4\nplace\nup\nend", "passed");
		lesson(again, "to floor\nplace torch\nup\nend\nfloor\nfloor\nfloor\nfloor", "passed");
		lesson(again, "right\nup 3\nrepeat 4\nplace\ndown\nend", "passed"); // sideways and from the top down
		lesson(again, "repeat 3\nplace\nup\nend", "Your tower is 3 high. Place a block, go up, and do that again, 4 times.");
		lesson(again, "repeat 4\nplace\ndig\nup\nend", "Your tower is 0 high. Place a block, go up, and do that again, 4 times.");
		lesson(again, "repeat 4\nplace\nback\nend", "Your tower is 1 high. Place a block, go up, and do that again, 4 times.");
		lesson(again, "place\nup\nplace\nup\nplace\nup\nplace", "Good tower! Now make it with only one 'place'. Put it inside: repeat 4");

		Lesson look = Lesson.LOOK_FIRST; // the pretend robot has one stone in its way, 4 blocks ahead
		lesson(look, "repeat 6\nif blocked\ndig\nend\nforward\nend", "passed");
		lesson(look, "repeat 6\nif front is stone\ndig\nend\nforward\nend", "passed");
		lesson(look, "forward 3\ndig\nforward 3", "You made it! Now let your robot look first. Put 'dig' inside: if blocked");
		lesson(look, "repeat 5\nif blocked\ndig\nend\nforward\nend", "Your robot didn't stop 6 blocks forward. Try walking 1 block at a time in: repeat 6");
		lesson(look, "repeat 6\nif carrying stone\ndig\nend\nforward\nend", "Good walk! Now put a block in the way, and run it again from there.");
	}

	/** Checks what a lesson says about a program: a hint, or "passed". */
	private static void lesson(Lesson lesson, String code, String expected) {
		PretendRobot robot = new PretendRobot();
		String says;
		try {
			Program program = Parser.parse(code, BLOCKS);
			Runner runner = new Runner(program);
			List<Step> steps = new ArrayList<>();
			for (Step step = runner.next(robot); step != null; step = runner.next(robot)) {
				steps.add(step);
				if (step.action() == RobotAction.FORWARD) {
					robot.freeSpaces--;
				} else if (step.action() == RobotAction.DIG && robot.blocked()) {
					robot.freeSpaces = 100;
				}
			}
			says = lesson.whatIsMissing(program, new Journey(steps));
		} catch (CodeProblem problem) {
			says = problem.getMessage();
		}
		compare(code, expected, says == null ? "passed" : says);
	}

	private static void does(String code, String expected) {
		compare(code, expected, run(code, 1000));
	}

	private static void doesFirst(String code, int steps, String expected) {
		compare(code, expected, run(code, steps));
	}

	private static void complains(String code, String expected) {
		compare(code, expected, run(code, 1000));
	}

	private static void compare(String code, String expected, String actual) {
		tests++;
		if (!expected.equals(actual)) {
			FAILURES.add("FAILED\n" + code.indent(4) + "  expected: " + expected + "\n  but was:  " + actual);
		}
	}

	private static String run(String code, int mostSteps) {
		try {
			PretendRobot robot = new PretendRobot();
			Runner runner = new Runner(Parser.parse(code, BLOCKS));
			StringJoiner steps = new StringJoiner(" ");
			for (int i = 0; i < mostSteps; i++) {
				Step step = runner.next(robot);
				if (step == null) {
					break;
				}
				if (step.action() == RobotAction.FORWARD) {
					robot.freeSpaces--;
				}
				steps.add(step.action().word() + (step.block() == null ? "" : ":" + step.block()));
			}
			return steps.toString();
		} catch (CodeProblem problem) {
			return problem.getMessage();
		}
	}
}
