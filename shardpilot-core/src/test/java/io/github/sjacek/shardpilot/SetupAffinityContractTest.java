package io.github.sjacek.shardpilot;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.io.StringReader;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/** Consumer-visible boundaries and planning invariants, without class loading or application fixtures. */
class SetupAffinityContractTest {
    private static String metadata() { return SetupAffinityTest.metadata(); }

    static Stream<Arguments> invalidMetadata() {
        String source = metadata();
        return Stream.of(
                Arguments.of("negative budget", source.replace("0.05", "-0.01")),
                Arguments.of("budget above five percent", source.replace("0.05", "0.050001")),
                Arguments.of("wrong algorithm", source.replace("AFFINITY_V1", "AFFINITY_V2")),
                Arguments.of("unsupported adapter", source.replace("spock-terminal-last-v1", "unknown")),
                Arguments.of("multiple forks", source.replace("\"maxParallelForks\":1", "\"maxParallelForks\":2")),
                Arguments.of("larger context cache", source.replace("\"springCacheSize\":1", "\"springCacheSize\":2")),
                Arguments.of("parallel methods", source.replace("\"parallelMethods\":false", "\"parallelMethods\":true")),
                Arguments.of("empty group", source.replace("[\"test.A\",\"test.C\"]", "[]")),
                Arguments.of("foreign terminal", source.replace("\"terminalMembers\":[\"test.C\"]", "\"terminalMembers\":[\"test.B\"]")),
                Arguments.of("multiple terminals", source.replace("\"terminalMembers\":[\"test.C\"]", "\"terminalMembers\":[\"test.A\",\"test.C\"]")),
                Arguments.of("nested mapping member", source.replace("test.A", "test.A$Nested")),
                Arguments.of("invalid group id", source.replace("\"id\":\"shared\"", "\"id\":\"bad id\"")),
                Arguments.of("different engine", source.replace("\"engine\":\"spock\"", "\"engine\":\"junit-jupiter\"")),
                Arguments.of("cross-worker reuse", source.replace("\"reuseScope\":\"JVM\"", "\"reuseScope\":\"JOB\"")),
                Arguments.of("unsupported order", source.replace("\"orderPolicy\":\"terminal-last-v1\"", "\"orderPolicy\":\"arbitrary\"")),
                Arguments.of("unknown group field", source.replace("\"id\":", "\"unknown\":")),
                Arguments.of("duplicate group id", groups(group("shared", "test.A"), group("shared", "test.B"))),
                Arguments.of("duplicate group ownership", groups(group("first", "test.A"), group("second", "test.A"))),
                Arguments.of("unknown freshness", isolated("RESET_WHEN_CONVENIENT")),
                Arguments.of("null freshness", isolated("FRESH_FIXTURE_PER_CLASS").replace("\"freshness\":\"FRESH_FIXTURE_PER_CLASS\"", "\"freshness\":null")),
                Arguments.of("non-string freshness", isolated("FRESH_FIXTURE_PER_CLASS").replace("\"freshness\":\"FRESH_FIXTURE_PER_CLASS\"", "\"freshness\":1")),
                Arguments.of("duplicate isolation", source.replace("\"isolatedFamilies\":[]", "\"isolatedFamilies\":["
                        + "{\"family\":\"test.Migration\",\"freshness\":\"FRESH_FIXTURE_PER_CLASS\"},"
                        + "{\"family\":\"test.Migration\",\"freshness\":\"FRESH_CLUSTER_PER_CASE\"}]")));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidMetadata")
    void rejectsUnsupportedOrAmbiguousMetadata(String scenario, String source) {
        assertThrows(IllegalArgumentException.class, () -> SetupAffinity.parse(source), scenario);
    }

    @Test void acceptsExactlyFivePercentButDoesNotTurnAZeroBudgetIntoTheDefault() {
        // LPT gives 20/20. Consolidating the one-second members gives 21/19: exactly 5%.
        var times = Map.of("test.A", 1.0, "test.C", 1.0, "test.B", 19.0, "test.D", 19.0);
        var enabled = SetupAffinity.plan(times, 2, times.keySet(), metadata());
        assertEquals(enabled.shardFor("test.A"), enabled.shardFor("test.C"));
        assertEquals(21.0, Math.max(enabled.recordedSeconds(1), enabled.recordedSeconds(2)));
        var zero = SetupAffinity.plan(times, 2, times.keySet(), metadata().replace("0.05", "0"));
        assertNotEquals(zero.shardFor("test.A"), zero.shardFor("test.C"));
        assertEquals(20.0, zero.recordedSeconds(1));
        assertEquals(20.0, zero.recordedSeconds(2));
    }

    @Test void unmeasuredGroupsKeepHashOwnershipAndReportTheMissingEvidence() {
        var names = Set.of("test.A", "test.C");
        var baseline = ShardPlan.create(Map.of(), 3);
        var plan = SetupAffinity.plan(Map.of(), 3, names, metadata());
        assertNotEquals(baseline.shardFor("test.A"), baseline.shardFor("test.C"));
        names.forEach(name -> assertEquals(baseline.shardFor(name), plan.shardFor(name)));
        assertEquals(0, plan.recordedFamilies());
        for (int i = 1; i <= 3; i++) assertEquals(0.0, plan.recordedSeconds(i));
        assertTrue(SetupAffinity.parse(metadata()).report(names, baseline, plan, 3).contains("UNMEASURED_BASELINE_OWNER"));
    }

    static Stream<String> freshness() { return Stream.of("FRESH_FIXTURE_PER_CLASS", "FRESH_CLUSTER_PER_CASE"); }

    @ParameterizedTest
    @MethodSource("freshness")
    void validatesIsolatedFamiliesAgainstFullInventoryWithoutSelectingThem(String freshness) {
        var affinity = SetupAffinity.parse(isolated(freshness));
        assertThrows(IllegalArgumentException.class, () -> affinity.validateEligible(Set.of("test.A", "test.C")));
        affinity.validateEligible(Set.of("test.A", "test.C", "test.Migration"));
        var plan = SetupAffinity.plan(Map.of("test.A", 1.0), 1, Set.of("test.A"), affinity.source());
        String order = affinity.workerProperties(Set.of("test.A"), plan, 1);
        assertFalse(order.contains("test.Migration"));
        assertFalse(order.contains("test.C"));
    }

    @Test void enforcesGroupAndFamilyResourceLimitsAtTheirBoundaries() {
        String accepted = groups(IntStream.range(0, 256).mapToObj(i -> group("g" + i, "test.T" + i)).toArray(String[]::new));
        assertEquals(256, SetupAffinity.parse(accepted).groups().size());
        assertThrows(IllegalArgumentException.class, () -> SetupAffinity.parse(groups(
                IntStream.range(0, 257).mapToObj(i -> group("g" + i, "test.T" + i)).toArray(String[]::new))));
        String members = String.join(",", IntStream.range(0, 10_000).mapToObj(i -> "\"test.T" + i + "\"").toList());
        String many = groups(group("many", "test.Placeholder").replace("\"test.Placeholder\"", members));
        assertEquals(10_000, SetupAffinity.parse(many).groups().get(0).members().size());
        String tooMany = many.replace("\"test.T9999\"", "\"test.T9999\",\"test.OneTooMany\"");
        assertThrows(IllegalArgumentException.class, () -> SetupAffinity.parse(tooMany));
    }

    @Test void workerTransportIsDeterministicAndContainsOnlyLocalSelectedOuterFamilies() throws Exception {
        var selected = Set.of("test.A", "test.A$Nested", "test.B", "test.C");
        var plan = SetupAffinity.plan(Map.of("test.A", 10.0, "test.B", 5.0, "test.C", 1.0), 3, selected, metadata());
        var affinity = SetupAffinity.parse(metadata());
        var reversed = new LinkedHashSet<>(selected.stream().sorted(java.util.Comparator.reverseOrder()).toList());
        for (int index = 1; index <= 3; index++) {
            String text = affinity.workerProperties(selected, plan, index);
            assertEquals(text, affinity.workerProperties(reversed, plan, index));
            var properties = new Properties(); properties.load(new StringReader(text));
            assertEquals("1", properties.getProperty("schemaVersion"));
            assertEquals("AFFINITY_V1", properties.getProperty("algorithm"));
            assertEquals(affinity.sha256(), properties.getProperty("metadataSha256"));
            Set<String> local = new java.util.TreeSet<>();
            for (String name : List.of("test.A", "test.C")) if (plan.shardFor(name) == index) local.add(name);
            assertEquals(local.isEmpty() ? "0" : "1", properties.getProperty("groups"));
            if (!local.isEmpty()) {
                assertEquals(String.join(",", local), properties.getProperty("group.1.members"));
                assertEquals(local.contains("test.C") ? "test.C" : "", properties.getProperty("group.1.terminalMembers"));
            }
            assertFalse(text.contains("test.B"));
            assertFalse(text.contains("$Nested"));
        }
    }

    @Test void multipleGroupsShareOneBaselineBudgetAndPreserveUnknownOwners() {
        String source = groups(group("first", "test.A", "test.C"), group("second", "test.E", "test.G"));
        var random = new Random(20261216L);
        for (int count = 2; count <= 4; count++) for (int sample = 0; sample < 40; sample++) {
            var times = new TreeMap<String, Double>();
            for (String name : List.of("A", "B", "C", "D", "E", "F", "G", "H")) times.put("test." + name, (double) random.nextInt(101));
            var selected = new java.util.TreeSet<>(times.keySet()); selected.add("test.Unmeasured");
            var baseline = ShardPlan.create(times, count);
            var plan = SetupAffinity.plan(times, count, selected, source);
            double originalMaximum = 0, proposedMaximum = 0;
            for (int index = 1; index <= count; index++) {
                originalMaximum = Math.max(originalMaximum, baseline.recordedSeconds(index));
                proposedMaximum = Math.max(proposedMaximum, plan.recordedSeconds(index));
            }
            assertTrue(proposedMaximum <= originalMaximum * 1.05, "sample=" + sample + ", shards=" + count);
            assertEquals(baseline.shardFor("test.Unmeasured"), plan.shardFor("test.Unmeasured"));
            assertEquals(times.size(), plan.recordedFamilies());
        }
    }

    private static String group(String id, String... members) {
        String names = String.join(",", Stream.of(members).map(name -> "\"" + name + "\"").toList());
        return "{\"id\":\"" + id + "\",\"members\":[" + names + "],\"terminalMembers\":[],"
                + "\"reuseScope\":\"JVM\",\"engine\":\"spock\",\"orderPolicy\":\"terminal-last-v1\"}";
    }

    private static String groups(String... values) {
        int start = metadata().indexOf("\"groups\":");
        return metadata().substring(0, start) + "\"groups\":[" + String.join(",", values) + "],\"isolatedFamilies\":[]}";
    }

    private static String isolated(String freshness) {
        return metadata().replace("\"isolatedFamilies\":[]", "\"isolatedFamilies\":[{\"family\":\"test.Migration\",\"freshness\":\"" + freshness + "\"}]");
    }
}
