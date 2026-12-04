package com.rishi.shortener.orchestration.scenario;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/** Lists the source files that refer to the link domain, by scanning the codebase. */
final class ImpactAnalyzer {

    private static final Pattern LINK_TYPES = Pattern.compile(
            "\\b(Link|LinkRepository|LinkService|CreateLinkRequest|ShortCodeGenerator)\\b");

    private ImpactAnalyzer() {
    }

    static List<String> impactedFiles(Path sourceRoot) {
        Path own = Path.of("orchestration");
        try (Stream<Path> files = Files.walk(sourceRoot)) {
            return files.filter(file -> file.toString().endsWith(".java"))
                    .filter(file -> !sourceRoot.relativize(file).toString().contains(own.toString()))
                    .filter(file -> LINK_TYPES.matcher(read(file)).find())
                    .map(file -> file.getFileName().toString())
                    .sorted()
                    .toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static String read(Path file) {
        try {
            return Files.readString(file);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
