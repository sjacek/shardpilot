package io.github.sjacek.shardpilot;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Files;
import java.nio.file.Path;
import static io.github.sjacek.shardpilot.ExecutionSelectionFixture.*;
import static org.junit.jupiter.api.Assertions.*;

class SetupAffinityExecutionTest {
    @TempDir Path directory;
    private void writeAffinity(Path output) throws Exception {
        ExecutionSelection.write(inputs(directory, true), output, directory.resolve("affinity.json"));
    }
    private void prepareAffinity() throws Exception {
        prepare(directory);
        Files.writeString(directory.resolve("affinity.json"), SetupAffinityTest.metadata().replace("test.A", "example.AlphaIT").replace("test.C", "example.BetaIT"));
    }
    @Test void v3PassesC2AndC3AndRetainsV2WhenDisabled() throws Exception {
        prepareAffinity(); String v2 = Files.readString(directory.resolve("selection.json"));
        writeAffinity(directory.resolve("selection.json"));
        assertTrue(Files.readString(directory.resolve("selection.json")).contains("\"schemaVersion\":3"));
        bindNodes(directory, Path.of("../docs/examples/execution-evidence-testdata"));
        var report = ExecutionEvidence.evaluate(evidence(directory,true)); assertTrue(report.passed(),report.json());
        ExecutionSelection.write(inputs(directory,true),directory.resolve("selection.json"));
        assertEquals(v2,Files.readString(directory.resolve("selection.json")));
    }
    @Test void metadataChangeWithTheSamePlanCannotReuseThePreviousTrustedPin() throws Exception {
        prepareAffinity(); Path selection=directory.resolve("selection.json");
        writeAffinity(selection); bindNodes(directory,Path.of("../docs/examples/execution-evidence-testdata"));
        String first=Files.readString(selection);
        Files.writeString(directory.resolve("affinity.json"),Files.readString(directory.resolve("affinity.json"))+" ");
        writeAffinity(selection);
        assertNotEquals(first,Files.readString(selection));
        assertFalse(ExecutionEvidence.evaluate(evidence(directory,true)).passed());
    }
    @Test void cannotOverwriteItsOwnMetadataOrUseAnEmptyConfiguredDocument() throws Exception {
        prepareAffinity(); Path metadata=directory.resolve("affinity.json"); String original=Files.readString(metadata);
        assertThrows(IllegalArgumentException.class,()->writeAffinity(metadata));
        assertEquals(original,Files.readString(metadata));
        Files.writeString(metadata,""); assertThrows(IllegalArgumentException.class,()->writeAffinity(directory.resolve("selection.json")));
        assertFalse(Files.exists(directory.resolve("selection.json")));
    }
    @Test void workerRejectsDifferentMetadataEvenWhenClassOwnershipDoesNotChange() throws Exception {
        prepareAffinity(); Path decision=directory.resolve("selection.json"); writeAffinity(decision);
        String metadata=Files.readString(directory.resolve("affinity.json"));
        var selected=ClassManifest.read(directory.resolve("snapshot/selected.yaml"),false);
        var plan=SetupAffinity.plan(TestSelection.history(Files.readString(directory.resolve("history.tsv")),selected),2,selected,metadata);
        String pin=EvidenceFiles.digest(Files.readAllBytes(decision));
        ExecutionSelection.verifySetupAffinityWorker(decision,pin,metadata,selected,plan,2,1);
        assertThrows(IllegalArgumentException.class,()->ExecutionSelection.verifySetupAffinityWorker(decision,pin,metadata+" ",selected,plan,2,1));
        assertThrows(IllegalArgumentException.class,()->ExecutionSelection.verifySetupAffinityWorker(decision,"0".repeat(64),metadata,selected,plan,2,1));
    }

    /** A correct pin does not authorize another cohort, partition or shard count. */
    @Test void workerRejectsAnActualPartitionOrCohortDifferentFromThePinnedDecision() throws Exception {
        prepareAffinity(); Path decision = directory.resolve("selection.json"); writeAffinity(decision);
        String metadata = Files.readString(directory.resolve("affinity.json"));
        var selected = ClassManifest.read(directory.resolve("snapshot/selected.yaml"), false);
        var plan = SetupAffinity.plan(TestSelection.history(Files.readString(directory.resolve("history.tsv")), selected), 2, selected, metadata);
        String pin = EvidenceFiles.digest(Files.readAllBytes(decision));
        for (int index = 1; index <= 2; index++) ExecutionSelection.verifySetupAffinityWorker(decision, pin, metadata, selected, plan, 2, index);
        var different = SetupAffinity.plan(java.util.Map.of("example.AlphaIT", 1.0, "example.BetaIT", 100.0), 2, selected, metadata);
        assertNotEquals(plan.shardFor("example.BetaIT"), different.shardFor("example.BetaIT"));
        assertAll(
                () -> assertThrows(IllegalArgumentException.class, () -> ExecutionSelection.verifySetupAffinityWorker(decision, pin, metadata, selected, different, 2, 1)),
                () -> assertThrows(IllegalArgumentException.class, () -> ExecutionSelection.verifySetupAffinityWorker(decision, pin, metadata, selected, plan, 3, 1)),
                () -> assertThrows(IllegalArgumentException.class, () -> ExecutionSelection.verifySetupAffinityWorker(decision, pin, metadata, java.util.Set.of("example.BetaIT"), plan, 2, 1)));
        // Outer-family equality cannot hide a missing nested native class from the executable manifest.
        var withoutNested = new java.util.TreeSet<>(selected); withoutNested.remove("example.AlphaIT$Nested");
        assertThrows(IllegalArgumentException.class, () -> ExecutionSelection.verifySetupAffinityWorker(decision, pin, metadata, withoutNested, plan, 2, plan.shardFor("example.AlphaIT")));
    }

    @Test void c2RejectsInternallyInconsistentAffinityEvenWhenTheDecisionPinIsRefreshed() throws Exception {
        prepareAffinity(); Path decision = directory.resolve("selection.json"); writeAffinity(decision);
        var document = object(EvidenceJson.parse(Files.readString(decision)));
        document.put("scheduling", document.get("scheduling") + " ");
        Files.writeString(decision, EvidenceJson.write(document));
        // Test-only rebinding grants the new outer digest but leaves the internal metadata digest stale.
        bindNodes(directory, Path.of("../docs/examples/execution-evidence-testdata"));
        var result = ExecutionEvidence.evaluate(evidence(directory, true));
        assertFalse(result.passed());
        assertTrue(result.json().contains("SELECTION_PROVENANCE_MISMATCH"), result.json());
    }

}
