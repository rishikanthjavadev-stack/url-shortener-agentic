package com.rishi.shortener.orchestration.scenario;

import com.rishi.shortener.orchestration.Gate;
import java.util.Optional;
import java.util.regex.Pattern;

/** Policy checks applied to stage output before it is accepted. */
final class Guardrails {

    private static final Pattern SECRET = Pattern.compile(
            "(?i)(api[_-]?key|password|secret|token)\\s*[:=]\\s*[\"']?[A-Za-z0-9_\\-]{8,}");

    private Guardrails() {
    }

    static Gate<String> noSecrets() {
        return output -> SECRET.matcher(output).find()
                ? Optional.of("possible hardcoded secret")
                : Optional.empty();
    }

    static Gate<String> mustContain(String required, String reason) {
        return output -> output.contains(required) ? Optional.empty() : Optional.of(reason);
    }
}
