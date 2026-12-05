package com.rishi.shortener.orchestration.scenario;

import com.rishi.shortener.orchestration.Agent;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

/**
 * Rule-based stand-ins for model-backed agents, so that runs are repeatable and need no
 * API key. They produce plans and checklists. They do not write code.
 */
final class SimulatedAgents {

    private SimulatedAgents() {
    }

    static Agent requirements() {
        return inputs -> {
            String requirement = inputs.get("requirement");
            String lower = requirement.toLowerCase(Locale.ROOT);
            StringBuilder out = new StringBuilder("Requirement: " + requirement + "\n");
            if (lower.contains("safer") || lower.contains("better") || lower.contains("faster")) {
                out.append("Ambiguous: no measurable goal given.\n")
                        .append("Open questions: which risk matters most? Who is affected?\n")
                        .append("Proposed reading: block more unsafe targets; keep the default expiry.\n");
            } else {
                out.append("Clear enough to design.\n");
            }
            return out.toString();
        };
    }

    /** Breaks the requirement into tasks, each naming the tasks it waits for. */
    static Agent planning() {
        return inputs -> {
            String requirements = inputs.get("requirements");
            if (requirements.contains("custom aliases")) {
                return """
                        T1 Accept and validate an optional alias (after: none)
                        T2 Return 409 when the alias is taken (after: T1)
                        T3 Let the redirect route match aliases (after: T1)
                        T4 Test aliases, clashes and existing links (after: T2, T3)
                        T5 Update the API description (after: T2, T3)
                        """;
            }
            if (requirements.contains("Ambiguous")) {
                return """
                        T1 Confirm which risk the requester means (after: none)
                        T2 Check resolved addresses in the URL policy (after: T1)
                        T3 Test names that resolve to private addresses (after: T2)
                        T4 Document what is now blocked (after: T2)
                        """;
            }
            return """
                    T1 Link table and repository (after: none)
                    T2 Create and redirect API (after: T1)
                    T3 URL policy, API key and rate limit (after: T2)
                    T4 Click counts and statistics (after: T2)
                    T5 Tests (after: T3, T4)
                    T6 Setup and API documentation (after: T3, T4)
                    """;
        };
    }

    static Agent design(Path sourceRoot) {
        return inputs -> {
            String requirements = inputs.get("requirements");
            if (requirements.contains("custom aliases")) {
                List<String> impacted = ImpactAnalyzer.impactedFiles(sourceRoot);
                return "Change to existing code.\nImpacted files: " + String.join(", ", impacted)
                        + "\nAPI: optional alias field on POST /api/links; 409 if taken."
                        + "\nRouting: redirect matches only 7-character codes today and must widen."
                        + "\nData: reuse the unique code column (16 characters); no migration.\n";
            }
            if (requirements.contains("Ambiguous")) {
                return "Based on:\n" + requirements
                        + "Design: check resolved addresses in the URL policy; keep the default expiry.\n";
            }
            return "Based on:\n" + requirements
                    + "Design: REST API, links table, redirect and statistics.\n";
        };
    }

    static Agent implementation() {
        return inputs -> "Implementation tasks from design:\n" + inputs.get("design");
    }

    static Agent documentation() {
        return inputs -> "Documentation notes from design:\n" + inputs.get("design");
    }

    /** Fallback when the documentation agent fails. Marked so the approver notices. */
    static Agent basicDocumentation() {
        return inputs -> "NEEDS REVIEW: basic template used.\n" + inputs.get("design");
    }

    static Agent failingDocumentation() {
        return inputs -> {
            throw new IllegalStateException("documentation agent unavailable (simulated)");
        };
    }

    static Agent passingTests() {
        return inputs -> "Simulated test report\nfailed: 0\n";
    }

    static Agent failingTests() {
        return inputs -> "Simulated test report\nfailed: 2\n";
    }

    static Agent release() {
        return inputs -> {
            String docs = inputs.get("documentation").startsWith("NEEDS REVIEW")
                    ? "basic docs only, follow up"
                    : "docs present";
            return "Release checklist: tests passed, " + docs + ", rollback plan noted.\n";
        };
    }
}
