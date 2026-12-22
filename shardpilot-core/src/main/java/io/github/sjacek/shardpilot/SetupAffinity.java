package io.github.sjacek.shardpilot;

import org.jspecify.annotations.NonNull;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Versioned, declarative JVM locality preferences, independent of any test framework.
 * Parsing and planning operate on class names only; they never initialize consumer classes.
 * Fixture freshness remains a consumer obligation, even when two classes share a worker.
 */
public final class SetupAffinity {
    /** Stable algorithm identity bound into execution provenance. */
    public static final String ALGORITHM = "AFFINITY_V1";
    /** Spock worker profile with a bundled adapter and indivisible selected groups. */
    public static final String REQUIRED_ADAPTER = "spock-required-groups-v1";
    private static final String PREFERRED_ADAPTER = "spock-terminal-last-v1";
    private static final int LIMIT = 1_048_576;
    private final String source;
    private final List<Group> groups;
    private final Set<String> isolated;
    private final BigDecimal regression;
    private final String adapter;

    /** A locality preference, not permission to share mutable state.
     * @param id stable non-sensitive group identity
     * @param members immutable outer-class families
     * @param terminalMembers optional final context-closing member */
    public record Group(@NonNull String id, @NonNull Set<String> members, @NonNull Set<String> terminalMembers) { }

    private SetupAffinity(String source, List<Group> groups, Set<String> isolated, BigDecimal regression, String adapter) {
        this.source = source; this.groups = List.copyOf(groups); this.isolated = Set.copyOf(isolated);
        this.regression = regression; this.adapter = adapter;
    }

    /** Parses strict, bounded JSON without loading consumer classes.
     * @param source exact maintained metadata bytes decoded as UTF-8
     * @return validated immutable metadata */
    public static SetupAffinity parse(@NonNull String source) {
        try {
            if (source.getBytes(StandardCharsets.UTF_8).length > LIMIT) throw invalid();
            var root = fields(EvidenceJson.parse(source, 50_000), Set.of("schemaVersion", "kind", "mappingVersion", "maxLoadRegression", "executionProfile", "groups", "isolatedFamilies"));
            if (!BigDecimal.ONE.equals(root.get("schemaVersion")) || !ALGORITHM.equals(root.get("kind"))) throw invalid();
            identifier(root.get("mappingVersion"));
            if (!(root.get("maxLoadRegression") instanceof BigDecimal ratio) || ratio.signum() < 0 || ratio.compareTo(new BigDecimal("0.05")) > 0) throw invalid();
            var profile = fields(root.get("executionProfile"), Set.of("adapter", "maxParallelForks", "forkEvery", "springCacheSize", "parallelMethods"));
            if (!(profile.get("adapter") instanceof String adapter) || !Set.of(PREFERRED_ADAPTER, REQUIRED_ADAPTER).contains(adapter)
                    || !BigDecimal.ONE.equals(profile.get("maxParallelForks"))
                    || !BigDecimal.ZERO.equals(profile.get("forkEvery")) || !BigDecimal.ONE.equals(profile.get("springCacheSize")) || !Boolean.FALSE.equals(profile.get("parallelMethods"))) throw invalid();
            var groups = new ArrayList<Group>(); var assigned = new TreeSet<String>(); var ids = new TreeSet<String>();
            for (Object value : list(root.get("groups"))) {
                var group = fields(value, Set.of("id", "members", "terminalMembers", "reuseScope", "engine", "orderPolicy"));
                String id = identifier(group.get("id")); var members = names(group.get("members")); var terminal = names(group.get("terminalMembers"));
                if (!ids.add(id) || members.isEmpty() || terminal.size() > 1 || !members.containsAll(terminal)
                        || !"JVM".equals(group.get("reuseScope")) || !"spock".equals(group.get("engine")) || !"terminal-last-v1".equals(group.get("orderPolicy"))) throw invalid();
                for (String member : members) if (!assigned.add(member)) throw invalid();
                groups.add(new Group(id, Set.copyOf(members), Set.copyOf(terminal)));
            }
            var isolated = new TreeSet<String>();
            for (Object value : list(root.get("isolatedFamilies"))) {
                var item = fields(value, Set.of("family", "freshness")); String name = family(item.get("family"));
                if (!(item.get("freshness") instanceof String freshness)
                        || !Set.of("FRESH_CLUSTER_PER_CASE", "FRESH_FIXTURE_PER_CLASS").contains(freshness)
                        || assigned.contains(name) || !isolated.add(name)) throw invalid();
            }
            if (groups.size() > 256 || assigned.size() + isolated.size() > 10_000) throw invalid();
            groups.sort(Comparator.comparing(Group::id));
            return new SetupAffinity(source, groups, isolated, ratio, adapter);
        } catch (IllegalArgumentException failure) { throw invalid(); }
    }

    /** Hashes exact metadata bytes, including otherwise insignificant whitespace.
     * @return lowercase SHA-256 */
    public String sha256() { return EvidenceFiles.digest(source.getBytes(StandardCharsets.UTF_8)); }
    /** Retains the original metadata for canonical execution evidence.
     * @return exact input text */
    public String source() { return source; }
    /** Exposes validated group declarations.
     * @return immutable groups sorted by identity */
    public List<Group> groups() { return groups; }
    /** Identifies the worker ordering capability selected by the metadata.
     * @return configured worker adapter
     */
    public String adapter() { return adapter; }

    /** Checks mapping ownership against full eligibility before selection.
     * @param eligible complete native class inventory */
    public void validateEligible(@NonNull Set<String> eligible) {
        var families = families(eligible);
        if (!families.containsAll(isolated)) throw invalid();
        for (Group group : groups) if (!families.containsAll(group.members())) throw invalid();
    }

    /** Plans the selected cohort with optional locality and the bounded measured load.
     * @param history already validated selected-family timing history
     * @param count positive shard count
     * @param selected exact selected native class names
     * @param source metadata, or empty for the unchanged legacy planner
     * @return deterministic class ownership */
    public static ShardPlan plan(@NonNull Map<String, Double> history, int count, @NonNull Set<String> selected, @NonNull String source) {
        // Preserve the legacy path before applying affinity-specific limits or parsing metadata.
        if (source.isEmpty()) return ShardPlan.create(history, count);
        if (count < 1 || count > 1024) throw invalid();
        var affinity = parse(source);
        var selectedFamilies = families(selected);
        if (REQUIRED_ADAPTER.equals(affinity.adapter)) {
            var groupKeys = new TreeMap<String, String>();
            for (Group group : affinity.groups) {
                var members = group.members().stream().filter(selectedFamilies::contains).sorted().toList();
                if (members.size() < 2) continue;
                // Use the first selected family as the scheduling key. Disjoint families cannot collide.
                for (String member : members) groupKeys.put(member, members.get(0));
            }
            return ShardPlan.create(history, count, groupKeys);
        }
        var baseline = ShardPlan.create(history, count);
        var assignments = new TreeMap<String, Integer>();
        for (String name : selectedFamilies) assignments.put(name, baseline.shardFor(name));
        // Keep one budget relative to the original plan. Recomputing it after each accepted move
        // would compound the permitted regression across groups. Startup costs are not measured here.
        double bound = maximum(baseline, count) * (1 + affinity.regression.doubleValue());
        var current = baseline;
        for (Group group : affinity.groups) {
            var members = new TreeSet<>(group.members()); members.retainAll(selectedFamilies);
            if (members.size() < 2) continue;
            var targets = new TreeSet<Integer>(); members.forEach(name -> targets.add(baseline.shardFor(name)));
            int originalSplits = affinity.splits(selectedFamilies, current);
            var best = current; var bestAssignments = assignments;
            for (int target : targets) {
                var candidate = new TreeMap<>(assignments);
                // Missing history is not a zero-second measurement: unknown families keep their hash owner.
                for (String name : members) if (baseline.measured(name)) candidate.put(name, target);
                var proposed = baseline.reassigned(candidate);
                double proposedMaximum = maximum(proposed, count);
                if (!Double.isFinite(proposedMaximum) || proposedMaximum > bound) continue;
                if (affinity.splits(selectedFamilies, proposed) >= originalSplits) continue;
                if (best == current || better(affinity, selectedFamilies, proposed, best, count)) { bestAssignments = candidate; best = proposed; }
            }
            assignments = bestAssignments; current = best;
        }
        return current;
    }

    // Improve locality first; equal gains prefer lower known load, then lexicographic ownership.
    // selected is the sorted family set created above, independent of caller collection order.
    private static boolean better(SetupAffinity affinity, Set<String> selected, ShardPlan candidate, ShardPlan current, int count) {
        int a = affinity.splits(selected, candidate), b = affinity.splits(selected, current);
        if (a != b) return a < b;
        int load = Double.compare(maximum(candidate, count), maximum(current, count));
        if (load != 0) return load < 0;
        for (String name : selected) {
            int owner = Integer.compare(candidate.shardFor(name), current.shardFor(name));
            if (owner != 0) return owner < 0;
        }
        return false;
    }

    private int splits(Set<String> selected, ShardPlan plan) {
        int split = 0;
        for (Group group : groups) {
            var owners = new TreeSet<Integer>(); group.members().stream().filter(selected::contains).forEach(name -> owners.add(plan.shardFor(name)));
            if (owners.size() > 1) split++;
        }
        return split;
    }

    /** Builds canonical descriptive order metadata without changing class selection.
     * This is a description, not an instruction to sort the class manifest or execute unselected tests.
     * @param selected exact selected cohort
     * @param plan validated ownership
     * @param index one-based worker index
     * @return canonical JSON order document */
    public String workerOrder(@NonNull Set<String> selected, @NonNull ShardPlan plan, int index) {
        var selectedFamilies = families(selected); List<Object> blocks = new ArrayList<>();
        for (Group group : groups) {
            var members = new TreeSet<>(group.members()); members.retainAll(selectedFamilies); members.removeIf(name -> plan.shardFor(name) != index);
            if (members.isEmpty()) continue;
            var terminal = new TreeSet<>(group.terminalMembers()); terminal.retainAll(members);
            blocks.add(new TreeMap<>(Map.of("id", group.id(), "members", members, "terminalMembers", terminal)));
        }
        return EvidenceJson.write(new TreeMap<>(Map.of("schemaVersion", 1, "algorithm", ALGORITHM, "metadataSha256", sha256(), "groups", blocks)));
    }

    /** Produces bounded JDK-only worker transport without a worker parser dependency.
     * A block contains only this worker's selected outer families. The required adapter receives
     * the execution order. The preferred adapter retains its original sorted membership list.
     * @param selected exact selected cohort
     * @param plan validated ownership
     * @param index one-based worker index
     * @return deterministic properties text without timestamps */
    public String workerProperties(@NonNull Set<String> selected, @NonNull ShardPlan plan, int index) {
        var names = families(selected); var body = new StringBuilder(); int block = 0;
        for (Group group : groups) {
            var members = new TreeSet<>(group.members()); members.retainAll(names); members.removeIf(name -> plan.shardFor(name) != index);
            if (members.isEmpty()) continue;
            var terminal = new TreeSet<>(group.terminalMembers()); terminal.retainAll(members);
            List<String> order = new ArrayList<>(members);
            if (REQUIRED_ADAPTER.equals(adapter)) order.sort(Comparator.comparing(terminal::contains));
            String prefix = "group." + (++block) + ".";
            body.append(prefix).append("id=").append(group.id()).append("\n")
                    .append(prefix).append("members=").append(String.join(",", order)).append("\n")
                    .append(prefix).append("terminalMembers=").append(String.join(",", terminal)).append("\n");
        }
        return "schemaVersion=1\nalgorithm=" + ALGORITHM + "\nmetadataSha256=" + sha256() + "\ngroups=" + block + "\n" + body;
    }

    /** Explains locality and known work without inventing startup durations.
     * @param selected exact selected cohort
     * @param baseline legacy plan
     * @param proposed optional affinity plan
     * @param count positive worker count
     * @return canonical planning report */
    public String report(@NonNull Set<String> selected, @NonNull ShardPlan baseline, @NonNull ShardPlan proposed, int count) {
        var names = families(selected); List<Object> rows = new ArrayList<>();
        for (Group group : groups) {
            var members = new TreeSet<>(group.members()); members.retainAll(names);
            var owners = new TreeSet<Integer>(); members.forEach(name -> owners.add(proposed.shardFor(name)));
            String reason = members.isEmpty() ? "NOT_SELECTED" : members.size() == 1 ? "SINGLE_SELECTED_MEMBER" : owners.size() <= 1 ? "LOCAL"
                    : members.stream().anyMatch(name -> !baseline.measured(name)) ? "UNMEASURED_BASELINE_OWNER" : "LOAD_BOUND";
            rows.add(new TreeMap<>(Map.of("id", group.id(), "members", members, "owners", owners, "reason", reason)));
        }
        Map<String, Object> report = new TreeMap<>(Map.of("algorithm", ALGORITHM, "metadataSha256", sha256(),
                "baselineKnownMaximum", maximum(baseline, count), "proposedKnownMaximum", maximum(proposed, count), "groups", rows));
        if (REQUIRED_ADAPTER.equals(adapter)) report.put("placement", "required");
        else report.put("maxLoadRegression", regression);
        return EvidenceJson.write(report);
    }

    private static double maximum(ShardPlan plan, int count) { if (count < 1 || count > 1024) throw invalid(); double max = 0; for (int i = 1; i <= count; i++) max = Math.max(max, plan.recordedSeconds(i)); return max; }
    private static Set<String> families(Collection<String> names) { var result = new TreeSet<String>(); names.forEach(name -> result.add(DurationHistory.family(name))); return result; }
    private static String family(Object value) { if (!(value instanceof String text) || text.length() > 512 || DurationHistory.invalidClassName(text) || text.contains("$")) throw invalid(); return text; }
    private static String identifier(Object value) { if (!(value instanceof String text) || !text.matches("[a-zA-Z0-9][a-zA-Z0-9_.-]{0,127}")) throw invalid(); return text; }
    private static List<?> list(Object value) { if (!(value instanceof List<?> values)) throw invalid(); return values; }
    private static Set<String> names(Object value) { var result = new TreeSet<String>(); for (Object item : list(value)) if (!result.add(family(item))) throw invalid(); return result; }
    private static Map<?, ?> fields(Object value, Set<String> keys) { if (!(value instanceof Map<?, ?> map) || !map.keySet().equals(keys)) throw invalid(); return map; }
    private static IllegalArgumentException invalid() { return new IllegalArgumentException("Invalid AFFINITY_V1 metadata or eligibility"); }
}
