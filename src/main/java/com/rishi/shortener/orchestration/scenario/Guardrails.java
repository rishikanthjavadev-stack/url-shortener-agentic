package com.rishi.shortener.orchestration.scenario;

import com.rishi.shortener.orchestration.Gate;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/** Policy checks applied to stage output before it is accepted. */
final class Guardrails {

    private static final Pattern SECRET = Pattern.compile(
            "(?i)(api[_-]?key|password|secret|token)\\s*[:=]\\s*[\"']?[A-Za-z0-9_\\-]{8,}");

    // A keyword check: it catches plain statements, not every way of describing collection.
    private static final Pattern PERSONAL_DATA = Pattern.compile(
            "(?i)\\b(stor|sav|log|record|collect|track)\\w*\\b[^.\n]{0,40}?"
                    + "\\b(ip address|email|location|date of birth)");
    private static final Pattern NEGATION = Pattern.compile("(?i)\\b(no|not|never|without)\\b");

    private Guardrails() {
    }

    static Gate<String> noSecrets() {
        return output -> SECRET.matcher(output).find()
                ? Optional.of("possible hardcoded secret")
                : Optional.empty();
    }

    /** Compliance: analytics must not collect personal data. */
    static Gate<String> noPersonalData() {
        return output -> output.lines()
                .flatMap(line -> Stream.of(line.split("\\.")))
                .anyMatch(sentence -> PERSONAL_DATA.matcher(sentence).find()
                        && !NEGATION.matcher(sentence).find())
                ? Optional.of("design collects personal data")
                : Optional.empty();
    }

    /** Release needs a clean test report and documentation. */
    static Gate<Map<String, String>> readyToRelease() {
        return inputs -> {
            if (!inputs.getOrDefault("testing", "").contains("failed: 0")) {
                return Optional.of("no passing test report");
            }
            if (inputs.getOrDefault("documentation", "").isBlank()) {
                return Optional.of("documentation is missing");
            }
            return Optional.empty();
        };
    }

    static Gate<String> mustContain(String required, String reason) {
        return output -> output.contains(required) ? Optional.empty() : Optional.of(reason);
    }
}
