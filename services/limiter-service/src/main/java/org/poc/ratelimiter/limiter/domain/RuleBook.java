package org.poc.ratelimiter.limiter.domain;

import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;

/** The complete rule set. Checked once at construction, so a bad set stops the service at startup. */
public final class RuleBook {

    private final List<Rule> rules;

    public RuleBook(final List<Rule> rules) {
        this.rules = List.copyOf(rules);
        checkUniqueIds();
        checkPlanCoverage();
    }

    /**
     * The rule for a path and plan, or empty when no rule covers the path. The path is matched exactly.
     * A rule without a plan matches any plan.
     */
    public Optional<Rule> find(final String path, final Plan plan) {
        return rules.stream()
                .filter(rule -> rule.path().equals(path))
                .filter(rule -> rule.plan() == null || rule.plan() == plan)
                .findFirst();
    }

    private void checkUniqueIds() {
        final Set<String> ids = new HashSet<>();
        for (final Rule rule : rules) {
            if (!ids.add(rule.id())) {
                throw new IllegalArgumentException("id must be unique, duplicate: " + rule.id());
            }
        }
    }

    /** A path with plan-specific rules needs one for every plan, unless a rule without a plan covers it. */
    private void checkPlanCoverage() {
        final TreeMap<String, Set<Plan>> plansByPath = new TreeMap<>();
        final Set<String> pathsWithAnyPlan = new HashSet<>();
        for (final Rule rule : rules) {
            if (rule.plan() == null) {
                pathsWithAnyPlan.add(rule.path());
            } else {
                plansByPath.computeIfAbsent(rule.path(), path -> EnumSet.noneOf(Plan.class)).add(rule.plan());
            }
        }
        for (final var entry : plansByPath.entrySet()) {
            if (pathsWithAnyPlan.contains(entry.getKey())) {
                continue;
            }
            for (final Plan plan : Plan.values()) {
                if (!entry.getValue().contains(plan)) {
                    throw new IllegalArgumentException("path " + entry.getKey() + " has no rule for plan "
                            + plan + "; add one or give a rule without a plan");
                }
            }
        }
    }
}
