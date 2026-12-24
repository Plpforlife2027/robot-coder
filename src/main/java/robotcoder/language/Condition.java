package robotcoder.language;

import org.jspecify.annotations.Nullable;

/** A yes-or-no question, used after "if" and "repeat until". */
public sealed interface Condition {
	boolean isTrue(Senses senses);

	record Blocked() implements Condition {
		@Override
		public boolean isTrue(Senses senses) {
			return senses.blocked();
		}
	}

	record Carrying(@Nullable String block) implements Condition {
		@Override
		public boolean isTrue(Senses senses) {
			return senses.carrying(block);
		}
	}

	record FrontIs(String block) implements Condition {
		@Override
		public boolean isTrue(Senses senses) {
			return senses.frontIs(block);
		}
	}

	record Not(Condition opposite) implements Condition {
		@Override
		public boolean isTrue(Senses senses) {
			return !opposite.isTrue(senses);
		}
	}
}
