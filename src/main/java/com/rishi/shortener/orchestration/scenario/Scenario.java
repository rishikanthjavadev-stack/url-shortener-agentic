package com.rishi.shortener.orchestration.scenario;

public enum Scenario {
    GREENFIELD("Build a URL shortener with create, redirect and click analytics"),
    BROWNFIELD("Add custom aliases to existing short links"),
    AMBIGUOUS("Make links safer");

    private final String requirement;

    Scenario(String requirement) {
        this.requirement = requirement;
    }

    public String requirement() {
        return requirement;
    }
}
