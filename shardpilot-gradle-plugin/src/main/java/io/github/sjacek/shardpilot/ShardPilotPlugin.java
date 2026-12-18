package io.github.sjacek.shardpilot;

import org.gradle.api.Plugin;
import org.gradle.api.Project;
import org.gradle.api.tasks.testing.Test;

/** Adds opt-in sharding to existing and lazily registered Test tasks without applying JVM plugins. */
@SuppressWarnings("unused") // Gradle instantiates this entry point through the generated plugin descriptor.
public final class ShardPilotPlugin implements Plugin<Project> {
    /** Creates the entry point instantiated by Gradle's plugin manager. */
    public ShardPilotPlugin() { }

    @Override
    public void apply(Project project) {
        var providers = project.getProviders();
        project.getTasks().withType(Test.class).configureEach(test -> {
            var settings = test.getExtensions().create("shardPilot", ShardPilotExtension.class, test);
            settings.getEnabled().convention(false);
            settings.getShardCount().convention(providers.gradleProperty("shardpilot.count")
                    .map(Integer::parseInt).orElse(1));
            settings.getShardIndex().convention(providers.gradleProperty("shardpilot.index")
                    .map(Integer::parseInt).orElse(1));
            var history = providers.fileContents(settings.getDurationsFile()).getAsText().orElse("");
            var selection = providers.fileContents(settings.selectedManifest()).getAsText().orElse("");
            var filter = new ShardClassFilter(settings.getEnabled(), settings.getShardCount(),
                    settings.getShardIndex(), history, selection, settings.setupAffinityText());

            // Include the plan inputs explicitly: a cached shard must never stand in for another shard.
            test.getInputs().property("shardpilot.enabled", settings.getEnabled());
            test.getInputs().property("shardpilot.count", settings.getShardCount());
            test.getInputs().property("shardpilot.index", settings.getShardIndex());
            test.getInputs().property("shardpilot.history", history);
            test.getInputs().property("shardpilot.setupAffinity", settings.setupAffinityText());
            test.getInputs().property("shardpilot.setupAffinitySelectionPin", settings.getSetupAffinitySelectionSha256());
            test.getInputs().property("shardpilot.setupAffinitySelection", providers.fileContents(settings.getSetupAffinitySelectionFile()).getAsText().orElse(""));
            test.getInputs().property("shardpilot.selection", selection);
            test.getInputs().property("shardpilot.selectionIdentity",
                    providers.fileContents(settings.selectionIdentity()).getAsText().orElse(""));
            // Exclusions compose with existing includes using AND, never widening the original suite.
            test.exclude(filter);
            test.doFirst(new PrepareShardAction(filter, settings.getSetupAffinitySelectionFile(), settings.getSetupAffinitySelectionSha256()));
        });
    }
}
