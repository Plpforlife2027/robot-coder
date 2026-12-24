package robotcoder.lesson;

import java.util.List;
import java.util.function.Predicate;

import org.jspecify.annotations.Nullable;
import robotcoder.RobotAction;
import robotcoder.language.Program;
import robotcoder.language.Statement;
import robotcoder.lesson.Journey.Spot;

/**
 * The lessons, in order. Each one looks at what the robot did, not at how the program is written, so there are many
 * right answers. Only when a lesson is about a new word does it check that the word was used.
 */
public enum Lesson {
	FIRST_STEPS("First steps",
			"Walk 3 blocks forward, turn around, and walk back home.") {
		@Override
		public @Nullable String whatIsMissing(Program program, Journey journey) {
			if (!journey.visited(new Spot(0, 0, 3))) {
				return "Your robot didn't get to 3 blocks forward. Try: forward 3";
			}
			if (!journey.end().equals(Spot.START)) {
				return "Your robot isn't back home yet. It has to walk back as far as it went.";
			}
			return journey.looksBack() ? null : "Your robot came back without turning around. Turning left twice does that.";
		}
	},

	AGAIN_AND_AGAIN("Again and again",
			"Build a tower 4 blocks high, but write 'place' only once. Give your robot 4 blocks first!") {
		@Override
		public @Nullable String whatIsMissing(Program program, Journey journey) {
			int height = journey.tallestTower();
			if (height < 4) {
				return "Your tower is " + height + " high. Place a block, go up, and do that again, 4 times.";
			}
			return count(program, part -> part instanceof Statement.Act act && act.action() == RobotAction.PLACE) == 1
					? null : "Good tower! Now make it with only one 'place'. Put it inside: repeat 4";
		}
	},

	LOOK_FIRST("Look first",
			"Put a block somewhere in your robot's way. Walk 6 blocks forward, and dig only if something is in the way.") {
		@Override
		public @Nullable String whatIsMissing(Program program, Journey journey) {
			if (!journey.end().equals(new Spot(0, 0, 6))) {
				return "Your robot didn't stop 6 blocks forward. Try walking 1 block at a time in: repeat 6";
			}
			if (count(program, part -> part instanceof Statement.If) == 0) {
				return "You made it! Now let your robot look first. Put 'dig' inside: if blocked";
			}
			return journey.digs() > 0 ? null : "Good walk! Now put a block in the way, and run it again from there.";
		}
	};

	public final String title;
	public final String goal;

	Lesson(String title, String goal) {
		this.title = title;
		this.goal = goal;
	}

	/** Returns null if the lesson is done, or else a hint. The program ended by itself, without a problem. */
	public abstract @Nullable String whatIsMissing(Program program, Journey journey);

	/** 1 for the first lesson. */
	public int number() {
		return ordinal() + 1;
	}

	/** Returns null for 0, which means no lesson, and for numbers that don't exist. */
	public static @Nullable Lesson byNumber(int number) {
		return number >= 1 && number <= values().length ? values()[number - 1] : null;
	}

	private static int count(Program program, Predicate<Statement> wanted) {
		int count = count(program.main(), wanted);
		for (List<Statement> command : program.ownCommands().values()) {
			count += count(command, wanted);
		}
		return count;
	}

	/** A program is a tree, so this calls itself for the instructions inside other instructions. */
	private static int count(List<Statement> statements, Predicate<Statement> wanted) {
		int count = 0;
		for (Statement statement : statements) {
			if (wanted.test(statement)) {
				count++;
			}
			count += switch (statement) {
				case Statement.Repeat repeat -> count(repeat.body(), wanted);
				case Statement.RepeatUntil repeat -> count(repeat.body(), wanted);
				case Statement.If decision -> count(decision.then(), wanted) + count(decision.otherwise(), wanted);
				case Statement.Act _, Statement.Call _ -> 0;
			};
		}
		return count;
	}
}
