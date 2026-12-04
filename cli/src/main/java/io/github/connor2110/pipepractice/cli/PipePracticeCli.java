package io.github.connor2110.pipepractice.cli;

import picocli.CommandLine;
import picocli.CommandLine.Command;
import picocli.CommandLine.Model.CommandSpec;
import picocli.CommandLine.Spec;

/** The command line: {@code recommend} prints tonight's session, {@code log} records it as played. */
@Command(name = "pipe-practice", mixinStandardHelpOptions = true, version = "pipe-practice 0.1",
        description = "Recommends what to practise tonight, and logs what was played.",
        subcommands = {RecommendCommand.class, LogCommand.class})
public final class PipePracticeCli implements Runnable {

    @Spec
    CommandSpec spec;

    public static void main(String[] args) {
        System.exit(commandLine().execute(args));
    }

    /** The command line, with errors shown as one plain line rather than a stack trace. */
    static CommandLine commandLine() {
        return new CommandLine(new PipePracticeCli())
                .setExecutionExceptionHandler((exception, commandLine, parseResult) -> {
                    commandLine.getErr().println("Error: " + exception.getMessage());
                    return 1;
                });
    }

    @Override
    public void run() {
        throw new CommandLine.ParameterException(spec.commandLine(), "Choose a command: recommend or log");
    }
}
