package robotcoder.language;

import java.util.List;
import java.util.Map;

/** A program that has been read and understood: what to do, and the commands the player made with "to". */
public record Program(List<Statement> main, Map<String, List<Statement>> ownCommands) {
}
