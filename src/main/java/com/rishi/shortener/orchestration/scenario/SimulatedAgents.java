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
                        .append("Proposed reading: block unsafe targets and require expiry.\n");
            } else {
                out.append("Clear enough to design.\n");
            }
            return out.toString();
        };
    }

    static Agent design(Path sourceRoot) {
        return inputs -> {
            String requirements = inputs.get("requirements");
            if (requirements.contains("custom aliases")) {
                List<String> impacted = ImpactAnalyzer.impactedFiles(sourceRoot);
                return "Change to existing code.\nImpacted files: " + String.join(", ", impacted)
                        + "\nAPI: optional alias field on POST /api/links; 409 if taken."
                        + "\nData: reuse the unique code column; no migration.\n";
            }
            if (requirements.contains("Ambiguous")) {
                return "Based on:\n" + requirements
                        + "Design: tighten URL checks; keep the default expiry.\n";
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
