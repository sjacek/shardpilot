package io.github.sjacek.shardpilot;

import org.junit.jupiter.api.Test;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.*;

class SetupAffinityTest {
    static String metadata() {
        return """
            {"schemaVersion":1,"kind":"AFFINITY_V1","mappingVersion":"test-v1","maxLoadRegression":0.05,
             "executionProfile":{"adapter":"spock-terminal-last-v1","maxParallelForks":1,"forkEvery":0,"springCacheSize":1,"parallelMethods":false},
             "groups":[{"id":"shared","members":["test.A","test.C"],"terminalMembers":["test.C"],"reuseScope":"JVM","engine":"spock","orderPolicy":"terminal-last-v1"}],"isolatedFamilies":[]}
            """;
    }

    @Test void disabledIsExactlyLegacyIncludingHashFallbackAndNestedFamilies() {
        var times = Map.of("test.A", 3.0, "test.A$Nested", 1.0, "test.B", 5.0);
        var legacy = ShardPlan.create(times, 3); var actual = SetupAffinity.plan(times, 3, Set.of("test.A", "test.B", "test.Unknown"), "");
        for (String name : Set.of("test.A", "test.A$Nested", "test.B", "test.Unknown")) assertEquals(legacy.shardFor(name), actual.shardFor(name));
        for (int i = 1; i <= 3; i++) assertEquals(legacy.recordedSeconds(i), actual.recordedSeconds(i));
    }

    @Test void coLocatesWithinFivePercentAndKeepsUnknownOwnership() {
        var times = Map.of("test.A", 1.0, "test.B", 10.0, "test.C", 1.0, "test.D", 10.0);
        var selected = Set.of("test.A", "test.B", "test.C", "test.D", "test.Unknown");
        var base = ShardPlan.create(times, 2); var plan = SetupAffinity.plan(times, 2, selected, metadata());
        // Consolidation requires 12/11 = 9.1%; the 5% bound must reject it.
        assertNotEquals(plan.shardFor("test.A"), plan.shardFor("test.C"));
        assertEquals(base.shardFor("test.Unknown"), plan.shardFor("test.Unknown"));
        assertTrue(SetupAffinity.parse(metadata()).report(selected, base, plan, 2).contains("LOAD_BOUND"));
        var small = Map.of("test.A", 0.1, "test.B", 10.0, "test.C", 0.1, "test.D", 10.0);
        plan = SetupAffinity.plan(small, 2, selected, metadata());
        assertEquals(plan.shardFor("test.A"), plan.shardFor("test.C"));
        assertTrue(Math.max(plan.recordedSeconds(1), plan.recordedSeconds(2)) <= 10.1 * 1.05);
        assertEquals(plan.shardFor("test.A"), plan.shardFor("test.A$Nested"));
    }

    @Test void validatesFullEligibilityButNeverAcquiresAnUnselectedMember() {
        var affinity = SetupAffinity.parse(metadata()); affinity.validateEligible(Set.of("test.A", "test.C"));
        assertThrows(IllegalArgumentException.class, () -> affinity.validateEligible(Set.of("test.C")));
        var plan = SetupAffinity.plan(Map.of("test.C", 1.0), 1, Set.of("test.C"), metadata());
        String order = affinity.workerOrder(Set.of("test.C"), plan, 1);
        assertFalse(order.contains("test.A")); assertTrue(order.contains("test.C"));
    }

    @Test void parsingRejectsUnknownFieldsDuplicatesConflictsOversizedAndUnsupportedProfiles() {
        for (String broken : new String[]{metadata().replace("0.05", "0.06"), metadata().replace("\"forkEvery\":0", "\"forkEvery\":1"),
                metadata().replace("\"schemaVersion\":1", "\"schemaVersion\":2"), metadata().replace("\"schemaVersion\":1", "\"schemaVersion\":1,\"schemaVersion\":1"),
                metadata().replace("\"test.A\",\"test.C\"", "\"test.A\",\"test.A\""), metadata().replace("\"mappingVersion\":", "\"unknown\":"),
                metadata().replace("\"isolatedFamilies\":[]", "\"isolatedFamilies\":[{\"family\":\"test.A\",\"freshness\":\"FRESH_CLUSTER_PER_CASE\"}]"),
                " ".repeat(1_048_577), "!!java/object {}"}) assertThrows(IllegalArgumentException.class, () -> SetupAffinity.parse(broken));
    }

    @Test void sourceBytesAreBoundEvenForEquivalentAssignmentsAndIterationOrderIsIrrelevant() {
        assertNotEquals(SetupAffinity.parse(metadata()).sha256(), SetupAffinity.parse(metadata()+" ").sha256());
        var first = new LinkedHashMap<String,Double>(); first.put("test.A",0.1); first.put("test.C",0.1); first.put("test.B",10.0); first.put("test.D",10.0);
        var second = new LinkedHashMap<String,Double>(); first.entrySet().stream().sorted(Map.Entry.<String,Double>comparingByKey().reversed()).forEach(e -> second.put(e.getKey(),e.getValue()));
        var a = SetupAffinity.plan(first,2,first.keySet(),metadata()); var b = SetupAffinity.plan(second,2,second.keySet(),metadata());
        first.keySet().forEach(name -> assertEquals(a.shardFor(name),b.shardFor(name)));
    }
    @Test void enabledPlanningRejectsAnUnboundedShardCountBeforeIteration() {
        assertThrows(IllegalArgumentException.class, () -> SetupAffinity.plan(Map.of(), Integer.MAX_VALUE, Set.of(), metadata()));
    }

    @Test void regroupingCannotIntroduceAnInfiniteRecordedLoad() {
        var times = Map.of("test.A", Double.MAX_VALUE, "test.C", Double.MAX_VALUE);
        var plan = SetupAffinity.plan(times, 2, times.keySet(), metadata());
        assertNotEquals(plan.shardFor("test.A"), plan.shardFor("test.C"));
        assertTrue(Double.isFinite(plan.recordedSeconds(1))); assertTrue(Double.isFinite(plan.recordedSeconds(2)));
    }

}
