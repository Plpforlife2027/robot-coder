package robotcoder.lesson;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import robotcoder.language.Step;

/**
 * What a robot did in a program, worked out from its steps. Places are counted from where it started and the way it
 * was looking then, so a lesson works anywhere in the world.
 */
public final class Journey {
	/** Blocks to the right, up, and forward from the start. */
	public record Spot(int right, int up, int forward) {
		public static final Spot START = new Spot(0, 0, 0);

		Spot move(int right, int up, int forward) {
			return new Spot(this.right + right, this.up + up, this.forward + forward);
		}
	}

	private static final int[] RIGHT = {0, 1, 0, -1}; // what one step ahead means after each number of right turns
	private static final int[] FORWARD = {1, 0, -1, 0};

	private final Set<Spot> visited = new LinkedHashSet<>();
	private final Set<Spot> built = new LinkedHashSet<>();
	private Spot end = Spot.START;
	private int rightTurns; // 0 is the way it looked at the start, 2 is the way back
	private int digs;

	public Journey(List<Step> steps) {
		visited.add(end);
		for (Step step : steps) {
			Spot ahead = end.move(RIGHT[rightTurns], 0, FORWARD[rightTurns]);
			switch (step.action()) {
				case FORWARD -> end = ahead;
				case BACK -> end = end.move(-RIGHT[rightTurns], 0, -FORWARD[rightTurns]);
				case UP -> end = end.move(0, 1, 0);
				case DOWN -> end = end.move(0, -1, 0);
				case RIGHT -> rightTurns = (rightTurns + 1) % 4;
				case LEFT -> rightTurns = (rightTurns + 3) % 4;
				case PLACE -> built.add(ahead);
				case DIG -> {
					digs++;
					built.remove(ahead);
				}
			}
			visited.add(end);
		}
	}

	public boolean visited(Spot spot) {
		return visited.contains(spot);
	}

	public Spot end() {
		return end;
	}

	public boolean looksBack() {
		return rightTurns == 2;
	}

	public int digs() {
		return digs;
	}

	/** The height of the tallest tower it built, without gaps. */
	public int tallestTower() {
		int tallest = 0;
		for (Spot bottom : built) {
			int height = 1;
			while (built.contains(bottom.move(0, height, 0))) {
				height++;
			}
			tallest = Math.max(tallest, height);
		}
		return tallest;
	}
}
