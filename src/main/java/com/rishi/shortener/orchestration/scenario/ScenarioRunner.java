package com.rishi.shortener.orchestration.scenario;

import com.rishi.shortener.orchestration.Agent;
import com.rishi.shortener.orchestration.AuditEvent;
import com.rishi.shortener.orchestration.AuditLog;
import com.rishi.shortener.orchestration.RunMetrics;
import com.rishi.shortener.orchestration.RunState;
import com.rishi.shortener.orchestration.StageStatus;
import com.rishi.shortener.orchestration.Workflow;
import com.rishi.shortener.orchestration.WorkflowEngine;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Scanner;

/**
 * Console entry point, run from the project root.
 * Usage: ScenarioRunner greenfield|brownfield|ambiguous [--fail-tests] [--fail-docs]
 * The testing stage runs "mvn test"; --fail-tests substitutes a failing report to
 * demonstrate rollback; --fail-docs makes the documentation agent fail to demonstrate
 * retry and fallback.
 */
public class ScenarioRunner {

    public static void main(String[] args) throws IOException {
        if (args.length == 0) {
            System.out.println("Usage: greenfield|brownfield|ambiguous [--fail-tests] [--fail-docs]");
            return;
        }
        Scenario scenario = Scenario.valueOf(args[0].toUpperCase(Locale.ROOT));
        Agent testing = List.of(args).contains("--fail-tests")
                ? SimulatedAgents.failingTests()
                : MavenTestAgent.forProject(Path.of("."));
        Agent documentation = List.of(args).contains("--fail-docs")
                ? SimulatedAgents.failingDocumentation()
                : SimulatedAgents.documentation();
        Workflow workflow = DeliveryPipeline.build(Path.of("src/main/java"), testing, documentation,
                stage -> System.out.println("Undoing " + stage));
        RunState state = new RunState(scenario.requirement());
        WorkflowEngine engine = new WorkflowEngine();
        Scanner console = new Scanner(System.in);

        engine.resume(workflow, state);
        String waiting = waitingStage(state);
        while (waiting != null) {
            show(state);
            System.out.print("\nApprove '" + waiting
                    + "'? [y]es, [n]o, [c]hange requirement, [s]top: ");
            String answer = console.hasNextLine()
                    ? console.nextLine().trim().toLowerCase(Locale.ROOT)
                    : "s";
            String user = System.getProperty("user.name");
            switch (answer) {
                case "y" -> state.approve(waiting, user);
                case "n" -> state.reject(waiting, user);
                case "c" -> {
                    System.out.print("New requirement: ");
                    if (console.hasNextLine()) {
                        state.changeRequirement(console.nextLine(), user);
                    } else {
                        state.requestStop(user);
                    }
                }
                case "s" -> state.requestStop(user);
                default -> {
                    continue;
                }
            }
            engine.resume(workflow, state);
            waiting = waitingStage(state);
        }

        show(state);
        List<AuditEvent> events = state.audit().events();
        Path report = Path.of("runs", scenario.name().toLowerCase(Locale.ROOT) + "-audit.log");
        Files.createDirectories(report.getParent());
        Files.write(report, events.stream().map(AuditEvent::toString).toList());
        System.out.println("\n" + RunMetrics.from(events));
        System.out.println("Audit chain intact: " + AuditLog.isIntact(events));
        System.out.println("Audit log: " + report);
    }

    private static String waitingStage(RunState state) {
        return state.results().entrySet().stream()
                .filter(e -> e.getValue().status() == StageStatus.AWAITING_APPROVAL)
                .map(e -> e.getKey())
                .findFirst()
                .orElse(null);
    }

    private static void show(RunState state) {
        System.out.println("\n--- run status ---");
        state.results().forEach((stage, result) -> {
            System.out.println(stage + ": " + result.status()
                    + (result.detail() == null ? "" : " (" + result.detail() + ")"));
            if (result.output() != null) {
                System.out.println(result.output().indent(4).stripTrailing());
            }
        });
    }
}
