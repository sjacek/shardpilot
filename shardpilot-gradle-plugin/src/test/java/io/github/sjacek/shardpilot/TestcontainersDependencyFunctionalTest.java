package io.github.sjacek.shardpilot;

import org.gradle.testkit.runner.TaskOutcome;
import org.gradle.util.GradleVersion;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Resolve the producer inventory and real examples: declarations alone do not prove transitive alignment. */
class TestcontainersDependencyFunctionalTest {
    @TempDir Path directory;

    @Test
    void everyFrameworkResolvesPatchedClientsWithoutLeakingThemIntoUnitTests() throws Exception {
        for (String framework : List.of("junit-jupiter", "spock", "testng")) {
            Path consumer = Files.createDirectories(directory.resolve(framework));
            Files.copy(Path.of("examples/gradle", framework, "testcontainers/build.gradle"), consumer.resolve("build.gradle"));
        }
        // Match the producer's base-only root. Child Java plugins must not hide missing BOM support here.
        Path inventoryScript = directory.resolve("gradle/verification-fixtures.gradle");
        Files.createDirectories(inventoryScript.getParent());
        Files.copy(Path.of("gradle/verification-fixtures.gradle"), inventoryScript);
        Files.writeString(directory.resolve("settings.gradle"), """
                rootProject.name = 'patched-infrastructure-clients-testdata'
                include 'junit-jupiter', 'spock', 'testng'
                """);
        Files.writeString(directory.resolve("gradle.properties"), "org.gradle.jvmargs=-Xmx384m\norg.gradle.workers.max=1\n");
        Files.writeString(directory.resolve("build.gradle"), """
                import org.gradle.api.artifacts.component.ModuleComponentIdentifier

                apply plugin: 'base'
                apply from: 'gradle/verification-fixtures.gradle'

                tasks.register('verifyPatchedClients') {
                    doLast {
                        allprojects.each { consumer ->
                            def scopes = consumer == rootProject ? ['verificationInfrastructureFixtures'] :
                                    ['integrationTestCompileClasspath', 'integrationTestRuntimeClasspath']
                            scopes.each { scope ->
                                def integrationClasspath = consumer.configurations.getByName(scope)
                                // Access files as well as components: native strict verification must check JAR bytes.
                                assert !integrationClasspath.files.empty
                                def modules = [:]
                                integrationClasspath.incoming.resolutionResult.allComponents.each { component ->
                                    def id = component.id
                                    if (id instanceof ModuleComponentIdentifier) modules[id.group + ':' + id.module] = id.version
                                }
                                [
                                    'org.postgresql:postgresql': '42.7.15',
                                    'com.rabbitmq:amqp-client': '5.38.0',
                                    'commons-codec:commons-codec': '1.23.0',
                                    'io.netty:netty-handler': '4.2.22.Final',
                                    'io.netty:netty-buffer': '4.2.22.Final',
                                    'io.netty:netty-codec-base': '4.2.22.Final'
                                ].each { module, version ->
                                    assert modules[module] == version: "${consumer.name}: ${module} resolved ${modules[module]}"
                                }
                                // Check all resolved Netty 4.x modules, including those not named in the advisory.
                                assert modules.findAll { module, version -> module.startsWith('io.netty:') && version.startsWith('4.') }
                                        .every { module, version -> version == '4.2.22.Final' }
                                println "PATCHED_CLIENTS ${consumer.name} ${scope}"
                            }
                            if (consumer != rootProject) {
                                def unitModules = consumer.configurations.testRuntimeClasspath.incoming.resolutionResult.allComponents
                                        .findAll { it.id instanceof ModuleComponentIdentifier }.collect { it.id.group }
                                assert !unitModules.any { it in ['org.testcontainers', 'org.postgresql', 'com.rabbitmq', 'io.netty'] }
                            }
                        }
                    }
                }
                """);
        var result = VerifiedTestKit.create(directory).withPluginClasspath()
                .withGradleVersion(System.getProperty("shardpilot.test.gradleVersion", GradleVersion.current().getVersion()))
                .withArguments("verifyPatchedClients", "--no-configuration-cache", "--console=plain", "--max-workers=1", "--stacktrace",
                        "-Dorg.gradle.java.home=" + System.getProperty("java.home"))
                .build();
        var task = result.task(":verifyPatchedClients");
        assertNotNull(task);
        assertEquals(TaskOutcome.SUCCESS, task.getOutcome());
        assertTrue(result.getOutput().contains("PATCHED_CLIENTS patched-infrastructure-clients-testdata verificationInfrastructureFixtures"),
                result.getOutput());
        for (String framework : List.of("junit-jupiter", "spock", "testng")) {
            for (String scope : List.of("integrationTestCompileClasspath", "integrationTestRuntimeClasspath")) {
                assertTrue(result.getOutput().contains("PATCHED_CLIENTS " + framework + " " + scope), result.getOutput());
            }
        }
    }
}
