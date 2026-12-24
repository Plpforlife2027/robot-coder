package robotcoder;

import java.util.Locale;

/** Everything a robot knows how to do. Each action takes a number of ticks (20 ticks = 1 second). */
public enum RobotAction {
	FORWARD(10),
	BACK(10),
	UP(10),
	DOWN(10),
	LEFT(8),
	RIGHT(8),
	DIG(10),
	PLACE(6);

	public final int ticks;

	RobotAction(int ticks) {
		this.ticks = ticks;
	}

	/** The word a player types for this action, such as "forward". */
	public String word() {
		return name().toLowerCase(Locale.ROOT);
	}
}
