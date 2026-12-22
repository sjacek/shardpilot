package io.github.sjacek.shardpilot;

import org.gradle.api.DefaultTask;
import org.gradle.api.GradleException;
import org.gradle.api.file.RegularFileProperty;
import org.gradle.api.tasks.OutputFile;
import org.gradle.api.tasks.TaskAction;
import org.gradle.work.DisableCachingByDefault;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;

/** Makes the bundled adapter a regular native test classpath input before Gradle snapshots it. */
@DisableCachingByDefault(because = "Extracting the small bundled worker archive is cheaper than caching it")
public abstract class ExtractSetupAffinityWorker extends DefaultTask {
    /** Creates the extraction task managed by Gradle. */
    public ExtractSetupAffinityWorker() { }

    /** Declares the isolated adapter archive as an output.
     * @return worker archive added to the test classpath
     */
    @OutputFile
    public abstract RegularFileProperty getArchive();

    /** Copies the adapter before test classpath inputs are snapshotted.
     * @throws IOException if the archive cannot be written
     */
    @TaskAction
    public void extract() throws IOException {
        var archive = getArchive().get().getAsFile().toPath();
        try (var source = getClass().getResourceAsStream("/META-INF/shardpilot/setup-affinity-worker.jar")) {
            if (source == null) throw new GradleException("Missing bundled ShardPilot worker adapter");
            Files.createDirectories(archive.getParent());
            Files.copy(source, archive, StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
