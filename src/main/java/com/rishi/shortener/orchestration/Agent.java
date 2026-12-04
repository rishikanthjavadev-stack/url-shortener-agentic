package com.rishi.shortener.orchestration;

import java.util.Map;

/** Does the work of one stage. Inputs hold the requirement and the outputs of direct dependencies. */
@FunctionalInterface
public interface Agent {

    String run(Map<String, String> inputs) throws Exception;
}
