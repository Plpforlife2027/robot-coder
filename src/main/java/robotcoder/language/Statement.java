package robotcoder.language;

import java.util.List;

import org.jspecify.annotations.Nullable;
import robotcoder.RobotAction;

/** One instruction in a program. Some hold more instructions inside them, so a program has the shape of a tree. */
public sealed interface Statement {
	/** The line it was written on, for error messages. */
	int line();

	/** Such as "forward 3" or "place torch". */
	record Act(int line, RobotAction action, int times, @Nullable String block) implements Statement {
	}

	/** "repeat 5 ... end" */
	record Repeat(int line, int times, List<Statement> body) implements Statement {
	}

	/** "repeat until blocked ... end". "repeat forever" has no condition. */
	record RepeatUntil(int line, @Nullable Condition condition, List<Statement> body) implements Statement {
	}

	/** "if blocked ... else ... end". Without "else", the second list is empty. */
	record If(int line, Condition condition, List<Statement> then, List<Statement> otherwise) implements Statement {
	}

	/** Using a command that the player made with "to". */
	record Call(int line, String name) implements Statement {
	}
}
