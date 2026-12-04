package io.github.connor2110.pipepractice.cli;

import java.io.PrintWriter;
import java.util.concurrent.Callable;
import picocli.CommandLine.Command;
import picocli.CommandLine.Mixin;
import picocli.CommandLine.Model.CommandSpec;
import picocli.CommandLine.Spec;

@Command(name = "recommend", mixinStandardHelpOptions = true,
        description = "Prints tonight's recommended session, and the session with your edits if you give any.")
final class RecommendCommand implements Callable<Integer> {

    @Mixin
    SessionOptions options;

    @Mixin
    EditOptions edits;

    @Spec
    CommandSpec spec;

    @Override
    public Integer call() {
        PrintWriter out = spec.commandLine().getOut();
        out.print(options.recommend(edits).printed());
        out.flush(); // print() doesn't flush on its own, and main() exits straight after.
        return 0;
    }
}
