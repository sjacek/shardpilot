package io.github.sjacek.shardpilot;

import org.gradle.api.Action;
import org.gradle.api.GradleException;
import org.gradle.api.Task;
import org.gradle.api.tasks.testing.Test;
import org.gradle.api.tasks.testing.junitplatform.JUnitPlatformOptions;
import org.jspecify.annotations.NonNull;

import java.io.IOException;
import java.io.Serial;
import java.io.Serializable;
import java.io.StringReader;
import java.util.Properties;

/** Validates before the worker starts; logs metadata only and never changes failure/retry policy. */
final class PrepareShardAction implements Action<Task>, Serializable {
    @Serial
    private static final long serialVersionUID = 1L;

    private final ShardClassFilter filter;
    private final org.gradle.api.provider.Provider<org.gradle.api.file.RegularFile> selectionFile;
    private final org.gradle.api.provider.Provider<String> selectionPin;

    PrepareShardAction(ShardClassFilter filter, org.gradle.api.provider.Provider<org.gradle.api.file.RegularFile> selectionFile,
                       org.gradle.api.provider.Provider<String> selectionPin) {
        this.filter = filter; this.selectionFile = selectionFile; this.selectionPin = selectionPin;
    }

    @Override
    public void execute(@NonNull Task task) {
        if (filter.isDisabled()) return;
        if (filter.hasSelection() && task instanceof Test test) {
            // TestFilter/--tests act inside native execution and do not narrow candidateClassFiles.
            // The separate candidate guard therefore cannot establish equality for these filters.
            var nativeFilter = test.getFilter();
            if (!nativeFilter.getIncludePatterns().isEmpty() || !nativeFilter.getExcludePatterns().isEmpty()
                    || !((org.gradle.api.internal.tasks.testing.filter.DefaultTestFilter) nativeFilter)
                    .getCommandLineIncludePatterns().isEmpty()) {
                throw new org.gradle.api.GradleException("Explicit selection cannot be combined with native TestFilter or --tests");
            }
        }
        ShardPlan plan = filter.plan();
        if (!filter.affinity().isEmpty()) {
            if (!(task instanceof Test test)) throw new IllegalArgumentException("Affinity requires native Test");
            String adapter = SetupAffinity.parse(filter.affinity()).adapter();
            boolean required = SetupAffinity.REQUIRED_ADAPTER.equals(adapter);
            var properties = test.getSystemProperties();
            if (test.getMaxParallelForks() != 1 || test.getForkEvery() != 0
                    || !"1".equals(String.valueOf(properties.get("spring.test.context.cache.maxSize")))
                    || (!required && !adapter.equals(properties.get("shardpilot.setupAffinityAdapter")))
                    || Boolean.parseBoolean(String.valueOf(properties.get("junit.jupiter.execution.parallel.enabled")))
                    || Boolean.parseBoolean(String.valueOf(properties.get("spock.parallel.enabled")))) {
                throw new IllegalArgumentException("Setup affinity requires " + adapter
                        + ", one continuous worker, cache 1 and sequential methods");
            }
            if (!selectionFile.isPresent()) throw new IllegalArgumentException("Setup affinity requires an independently pinned execution selection");
            try {
                ExecutionSelection.verifySetupAffinityWorker(selectionFile.get().getAsFile().toPath(), selectionPin.get(), filter.affinity(),
                        filter.selectedSnapshot(), plan, filter.count(), filter.index());
            } catch (java.io.IOException error) { throw new IllegalArgumentException("Cannot verify setup affinity execution selection"); }
            // Export order only after the actual metadata and partition match the trusted decision.
            // Sorted membership manifests remain unchanged; ordering is a separate runtime concern.
            String order = filter.workerOrder();
            if (required) configureRequiredOrder(test, order);
            test.systemProperty("shardpilot.setupAffinityOrder", order);
            test.systemProperty("shardpilot.setupAffinityOrderSha256", EvidenceFiles.digest(order.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        }
        task.getLogger().lifecycle("ShardPilot {}: shard {}/{}, {} recorded class families, {} recorded seconds.",
                task.getPath(), filter.index(), filter.count(), plan.recordedFamilies(),
                plan.recordedSeconds(filter.index()));
    }

    private static void configureRequiredOrder(Test test, String order) {
        var properties = new Properties();
        try {
            properties.load(new StringReader(order));
            var execution = new RequiredGroupExecution(properties);
            if (execution.isEmpty()) return;
            if (!(test.getOptions() instanceof JUnitPlatformOptions options)
                    || options.getExcludeEngines().contains("spock")
                    || (!options.getIncludeEngines().isEmpty() && !options.getIncludeEngines().contains("spock"))) {
                throw new GradleException("Required ShardPilot groups must run on the native Spock engine");
            }
            test.addTestListener(execution);
        } catch (IOException failure) {
            throw new GradleException("Cannot prepare the ShardPilot worker adapter", failure);
        }
    }
}
