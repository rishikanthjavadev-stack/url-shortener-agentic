package com.rishi.shortener.orchestration.scenario;

import com.rishi.shortener.orchestration.Agent;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Runs the project's own test suite and reports the counts. A build that cannot be
 * trusted (timeout, no tests run, or a failed build with no failing test) is an error.
 * Failing tests are reported, and the stage's exit gate refuses them.
 */
final class MavenTestAgent implements Agent {

    // The totals line only; the per-class lines carry extra text after "Skipped".
    private static final Pattern TOTALS = Pattern.compile(
            "\\[(?:INFO|WARNING|ERROR)] Tests run: (\\d+), Failures: (\\d+), "
                    + "Errors: (\\d+), Skipped: \\d+");

    private final List<String> command;
    private final Path directory;
    private final Duration timeout;

    MavenTestAgent(List<String> command, Path directory, Duration timeout) {
        this.command = command;
        this.directory = directory;
        this.timeout = timeout;
    }

    static MavenTestAgent forProject(Path directory) {
        return new MavenTestAgent(List.of("mvn", "-B", "-Dstyle.color=never", "test"),
                directory, Duration.ofMinutes(5));
    }

    @Override
    public String run(Map<String, String> inputs) throws IOException, InterruptedException {
        // Output goes to a file so a full pipe can never block the build.
        Path log = Files.createTempFile("test-run", ".log");
        try {
            Process process = new ProcessBuilder(command)
                    .directory(directory.toFile())
                    .redirectErrorStream(true)
                    .redirectOutput(log.toFile())
                    .start();
            try {
                if (!process.waitFor(timeout.toMillis(), TimeUnit.MILLISECONDS)) {
                    throw new IllegalStateException("tests did not finish within " + timeout);
                }
            } finally {
                // Maven forks a separate JVM for tests, so stop the children as well.
                if (process.isAlive()) {
                    process.descendants().forEach(ProcessHandle::destroyForcibly);
                    process.destroyForcibly();
                }
            }
            return report(process.exitValue(), Files.readAllLines(log));
        } finally {
            Files.deleteIfExists(log);
        }
    }

    static String report(int exitCode, List<String> output) {
        int run = 0;
        int failed = 0;
        for (String line : output) {
            Matcher totals = TOTALS.matcher(line.strip());
            if (totals.matches()) {
                run = Integer.parseInt(totals.group(1));
                failed = Integer.parseInt(totals.group(2)) + Integer.parseInt(totals.group(3));
            }
        }
        if (run == 0) {
            throw new IllegalStateException("no tests ran (exit code " + exitCode + ")");
        }
        if (exitCode != 0 && failed == 0) {
            throw new IllegalStateException("build failed (exit code " + exitCode + ")");
        }
        return "Test report\ntests run: " + run + "\nfailed: " + failed + "\n";
    }
}
