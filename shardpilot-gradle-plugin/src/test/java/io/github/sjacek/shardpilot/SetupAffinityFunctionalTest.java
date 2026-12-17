package io.github.sjacek.shardpilot;

import org.gradle.testkit.runner.GradleRunner;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

/** Tiny native consumer: no Spring, containers, publication or application tests. */
class SetupAffinityFunctionalTest {
    @TempDir Path directory;
    private void fixture() throws Exception {
        Files.writeString(directory.resolve("settings.gradle"), "rootProject.name='affinity-fixture'\n");
        Files.writeString(directory.resolve("gradle.properties"), "org.gradle.jvmargs=-Xmx256m\norg.gradle.workers.max=1\n");
        Files.writeString(directory.resolve("selection.yaml"), "schemaVersion: 1\nclasses: [test.A, test.B, test.C, test.D]\n");
        Files.writeString(directory.resolve("history.tsv"), "test.A\t0.1\ntest.C\t0.1\ntest.B\t10\ntest.D\t10\n");
        Files.writeString(directory.resolve("affinity.json"), """
            {"schemaVersion":1,"kind":"AFFINITY_V1","mappingVersion":"test-v1","maxLoadRegression":0.05,
             "executionProfile":{"adapter":"spock-terminal-last-v1","maxParallelForks":1,"forkEvery":0,"springCacheSize":1,"parallelMethods":false},
             "groups":[{"id":"shared","members":["test.A","test.C"],"terminalMembers":["test.C"],"reuseScope":"JVM","engine":"spock","orderPolicy":"terminal-last-v1"}],"isolatedFamilies":[]}
            """);
        Files.writeString(directory.resolve("build.gradle"), """
            plugins { id 'java'; id 'io.github.sjacek.shardpilot' }
            repositories { mavenCentral() }
            dependencies {
                // Match the native fixture baseline and its separately verified dependency warmup.
                testImplementation platform('org.junit:junit-bom:6.1.3')
                testImplementation 'org.junit.jupiter:junit-jupiter'
                testRuntimeOnly 'org.junit.platform:junit-platform-launcher:6.1.3'
            }
            test {
                useJUnitPlatform(); maxHeapSize='128m'; maxParallelForks=1
                systemProperty 'spring.test.context.cache.maxSize', '1'
                systemProperty 'shardpilot.setupAffinityAdapter', 'spock-terminal-last-v1'
            }
            def pilot=tasks.named('test', Test).get().shardPilot
            pilot.enabled=true
            pilot.durationsFile=layout.projectDirectory.file('history.tsv')
            pilot.setupAffinityFile=layout.projectDirectory.file(providers.gradleProperty('fixtureAffinityFile').getOrElse('affinity.json'))
            pilot.selection {
                manifestFile=layout.projectDirectory.file('selection.yaml'); suite='tiny'
                eligibleClasses.from(sourceSets.test.output.classesDirs.asFileTree.matching { include '**/*.class' })
                classDirectories.from(sourceSets.test.output.classesDirs)
            }
            pilot.verification {
                eligibleClasses.from(sourceSets.test.output.classesDirs.asFileTree.matching { include '**/*.class' })
                classDirectories.from(sourceSets.test.output.classesDirs)
            }
            """);
        Path source=Files.createDirectories(directory.resolve("src/test/java/test"));
        for (String name : List.of("A","B","C","D")) Files.writeString(source.resolve(name+".java"),
                "package test; public class "+name+" { @org.junit.jupiter.api.Test void nativeCase() { org.junit.jupiter.api.Assertions.assertNotNull(System.getProperty(\"shardpilot.setupAffinityOrderSha256\")); } }\n");
    }
    private void pinDecision() throws Exception {
        var eligible = ClassManifest.read(directory.resolve("build/shardpilot/test/selections/tiny/plan/baseline.yaml"), false);
        var explicit = ClassManifest.read(directory.resolve("selection.yaml"), false);
        String history = Files.readString(directory.resolve("history.tsv"));
        String policyText = "schemaVersion: 1\nprofiles: {tiny: {mode: explicit}}\n";
        Files.writeString(directory.resolve("policy.yaml"), policyText);
        var policy = SelectionPolicyYaml.parse(policyText); var git = GitChanges.notRequired();
        ProfileSelection.prepare(directory.resolve("snapshot"), policy,
                new SelectionContext("tiny", eligible, git.changes(), DurationHistory.parse(history), explicit), git, "tiny", history, 2);
        ExecutionSelection.write(new ExecutionSelection.Inputs(directory.resolve("snapshot"), directory.resolve("policy.yaml"),
                directory.resolve("build/shardpilot/test/selections/tiny/plan/baseline.yaml"), directory.resolve("history.tsv"), directory.resolve("selection.yaml"),
                "tiny", "a".repeat(40), "tiny", 2, null), directory.resolve("decision.json"), directory.resolve("affinity.json"));
    }

    private GradleRunner runner(String... args) {
        var arguments=new ArrayList<>(List.of(args));
        Path decision = directory.resolve("decision.json");
        if (Files.exists(decision)) try {
            arguments.add("-Pshardpilot.setupAffinitySelectionFile=" + decision);
            arguments.add("-Pshardpilot.setupAffinitySelectionSha256=" + EvidenceFiles.digest(Files.readAllBytes(decision)));
        } catch (java.io.IOException error) { throw new java.io.UncheckedIOException(error); }
        arguments.addAll(List.of("--configuration-cache","--configuration-cache-problems=fail","--console=plain","--max-workers=1","--stacktrace"));
        // The producer uses the Wrapper; the consumer must use the runtime selected by the matrix.
        return VerifiedTestKit.create(directory).withPluginClasspath()
                .withGradleVersion(System.getProperty("shardpilot.test.gradleVersion",
                        org.gradle.util.GradleVersion.current().getVersion()))
                .withArguments(arguments);
    }
    @Test void producerAndWorkerUseTheSameAffinityAcrossConfigurationCacheRestore() throws Exception {
        fixture();
        runner("prepareTestShardManifests", "-Pshardpilot.count=2", "-Pshardpilot.index=1").build();
        pinDecision();
        var first=runner("test","prepareTestShardManifests","-Pshardpilot.count=2","-Pshardpilot.index=1").build();
        assertTrue(first.getOutput().contains("BUILD SUCCESSFUL"));
        Path plan=directory.resolve("build/shardpilot/test/selections/tiny/plan");
        var one=ClassManifest.read(plan.resolve("planned-1.yaml"),true);var two=ClassManifest.read(plan.resolve("planned-2.yaml"),true);
        assertEquals(one.contains("test.A"),one.contains("test.C"));
        var union=new java.util.TreeSet<>(one);assertTrue(java.util.Collections.disjoint(one,two));union.addAll(two);assertEquals(java.util.Set.of("test.A","test.B","test.C","test.D"),union);
        var again=runner("test","prepareTestShardManifests","-Pshardpilot.count=2","-Pshardpilot.index=1").build();
        assertTrue(again.getOutput().contains("Reusing configuration cache"),again.getOutput());
        runner("test","prepareTestShardManifests","-Pshardpilot.count=2","-Pshardpilot.index=2").build();
        Files.writeString(directory.resolve("affinity.json"),Files.readString(directory.resolve("affinity.json"))+" ");
        var stale = runner("test","prepareTestShardManifests","-Pshardpilot.count=2","-Pshardpilot.index=1").buildAndFail();
        assertTrue(stale.getOutput().contains("SELECTION_PROVENANCE_MISMATCH"), stale.getOutput());
        pinDecision();
        runner("test","prepareTestShardManifests","-Pshardpilot.count=2","-Pshardpilot.index=1").build();
        assertTrue(Files.readString(directory.resolve("build/shardpilot/test/selections/tiny/selection/setup-affinity.json")).contains("AFFINITY_V1"));
    }
    @Test void rejectsForkingParallelSpockAndMissingAdapterBeforeStartingTheWorker() throws Exception {
        fixture();
        Path build=directory.resolve("build.gradle"); String original=Files.readString(build);
        for (String invalid : List.of(original+"\ntest { forkEvery=1 }\n",
                original+"\ntest { systemProperty 'spock.parallel.enabled', 'true' }\n",
                original.replace("systemProperty 'shardpilot.setupAffinityAdapter', 'spock-terminal-last-v1'", ""))) {
            Files.writeString(build,invalid);
            var failed=runner("test").buildAndFail();
            assertTrue(failed.getOutput().contains("one continuous worker"),failed.getOutput());
            assertNoNativeXml();
        }
    }
    @Test void planningNeverInitializesConsumerClassesAndRejectsAnOwnedMetadataPath() throws Exception {
        fixture();
        Files.writeString(directory.resolve("src/test/java/test/A.java"), "package test; public class A { static { if (System.nanoTime()!=0) throw new AssertionError(\"must not initialize\"); } }\n");
        runner("prepareTestShardManifests").build();
        Path source=directory.resolve("build/shardpilot/test/selections/tiny/selection/setup-affinity.json");
        Files.writeString(source, Files.readString(directory.resolve("affinity.json")));
        String before=Files.readString(source);
        var result=runner("prepareTestShardManifests", "-PfixtureAffinityFile="+source).buildAndFail();
        assertTrue(result.getOutput().contains("outside generated outputs")); assertEquals(before, Files.readString(source));
    }

    @Test void validRuntimeSettingsStillRequireAnIndependentDecisionBeforeStartingTheWorker() throws Exception {
        fixture();
        // All reuse settings are valid; absence of producer evidence must not be repaired by the worker.
        var failed = runner("test").buildAndFail();
        assertTrue(failed.getOutput().contains("independently pinned execution selection"), failed.getOutput());
        assertNoNativeXml();
        assertFalse(Files.exists(directory.resolve("decision.json")));
    }

    /** Search all report namespaces so an incorrect assumed output path cannot make this check vacuous. */
    private void assertNoNativeXml() throws java.io.IOException {
        try (var files = Files.walk(directory.resolve("build"))) {
            assertTrue(files.noneMatch(path -> path.getFileName().toString().startsWith("TEST-")
                    && path.getFileName().toString().endsWith(".xml")));
        }
    }

}
