# Robot Coder

[![Tests](https://github.com/Plpforlife2027/robot-coder/actions/workflows/tests.yml/badge.svg)](https://github.com/Plpforlife2027/robot-coder/actions/workflows/tests.yml)

A Minecraft mod, written in Java, for kids who have never coded. You write a short
program, and a robot carries it out in your world.

**[Download the mod](https://github.com/Plpforlife2027/robot-coder/releases/latest)** for Minecraft: Java Edition 26.4.1.

![Typing a program that builds a tower. The robot builds it, and the lesson is finished](docs/clip.gif)

## A language made for beginners

This program built the house below:

```
repeat 3
  repeat 3
    build wall
  end
  up
  back 4
  turn right
end

to build wall
  repeat 4
    back
    if not carrying bricks
      place oak planks
    else
      place bricks
    end
  end
  turn right
end
```

![A small house with brick walls and a wooden top, built by the robot](docs/house.png)

| | |
|---|---|
| **Actions** | `forward 3`, `back`, `up`, `down`, `turn left`, `turn right`, `dig`, `place`, `place torch` |
| **Loops** | `repeat 5`, `repeat until blocked`, `repeat forever` |
| **Questions** | `if blocked`, `if carrying torch`, `if front is stone`, with `not` and `else` |
| **Your own commands** | `to build wall` ... `end`, and then `build wall` |
| **Notes** | anything after `#` |

**Mistakes are explained, not just reported.** The line turns red, and the robot
says what to do: *Line 2: I don't know 'trun left'. Did you mean 'turn'?*

**Three lessons** teach steps, loops and decisions. Each one looks at what the
robot did, not at how the program was written, so there are many right answers.
If something is missing, you get a hint.

## How it works

**The language knows nothing about Minecraft** ([`language`](src/main/java/robotcoder/language)).
A recursive descent parser turns the text into a tree: a `repeat` holds the
instructions inside it. So the language can be tested in seconds, without
opening the game.

**The robot asks for one step at a time** ([`Runner.java`](src/main/java/robotcoder/language/Runner.java)).
The answer to `if blocked` depends on the world at that moment, so a program can't
be turned into a list of moves beforehand. The runner keeps a stack that remembers
where it is in every loop, and notices a loop that would spin forever without
doing anything.

**The server is in charge** ([`Messages.java`](src/main/java/robotcoder/Messages.java)).
The code screen runs in the player's game, and the robot lives in the world, which
may be on another computer. The world checks every message: is the robot nearby,
and does it belong to this player? The robot also respects protected areas and
never digs up a chest.

**Lessons replay the steps** ([`lesson`](src/main/java/robotcoder/lesson)). From the
list of steps they work out where the robot went and what it built, counted from
where it started. That's why a lesson works anywhere in the world.

**The editor is our own** ([`CodeEditor.java`](src/client/java/robotcoder/client/CodeEditor.java)).
Minecraft's text box has no line numbers and can't mark a line, so this one draws
the text itself and indents the program for you. The camera turns to keep the robot
in view beside it.

## Tests

- **90 quick checks** run programs on a pretend robot, and compare what it does,
  complains about, or gets as a hint.
- **Five tests in the real game** open Minecraft by themselves, type with the
  keyboard, click with the mouse and check the blocks in the world.

GitHub builds the mod and runs the quick checks on every push.

```
gradlew testLanguage                          the quick checks
gradlew runClientGameTest                     the tests in the real game
gradlew runClientGameTest -Ponly=LessonTest   just one of them
```

## Try it

If you have Minecraft: Java Edition, [download the mod](https://github.com/Plpforlife2027/robot-coder/releases/latest). The steps to
install it are on that page.

Without Minecraft, you need [Java 25](https://adoptium.net) and this code. This opens Minecraft 26.4.1 with the mod
in it, in a test mode that needs no account:

```
gradlew runClient
```

1. Make a world in Creative mode, and take the robot from the *Tools & Utilities*
   tab. In Survival it's crafted from 7 iron ingots, a chest and redstone.
2. Put it down and right-click it with an empty hand to open the code screen.
3. Press **Lessons**, and pick the first one.

Right-click with blocks to give them to the robot. Right-click with a Book and
Quill to run the program in the book. Hit the robot to pick it up: it keeps its
program.

**Known limits:** a program that is still running stops when you close the world,
and the mod is only in English.
