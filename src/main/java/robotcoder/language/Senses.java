package robotcoder.language;

import org.jspecify.annotations.Nullable;

/** The questions a program can ask about the world. The robot answers them; the tests use a pretend robot. */
public interface Senses {
	/** Is something in front, so that "forward" would not work? */
	boolean blocked();

	/** Is this block in the backpack? With null: is any block in there? */
	boolean carrying(@Nullable String block);

	/** Is this the block in front? */
	boolean frontIs(String block);
}
