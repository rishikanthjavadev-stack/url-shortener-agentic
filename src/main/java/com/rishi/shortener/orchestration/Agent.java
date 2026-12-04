package com.rishi.shortener.orchestration;

import java.util.Map;

/**
 * Does the work of one stage. A stage with no dependencies receives the requirement;
 * every other stage receives the outputs of its direct dependencies.
 */
@FunctionalInterface
public interface Agent {

    String run(Map<String, String> inputs) throws Exception;
}
