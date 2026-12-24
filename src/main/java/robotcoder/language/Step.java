package robotcoder.language;

import org.jspecify.annotations.Nullable;
import robotcoder.RobotAction;

/** One action for the robot to do now. Line 0 means that it didn't come from a program. */
public record Step(RobotAction action, @Nullable String block, int line) {
}
