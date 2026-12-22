package io.github.sjacek.shardpilot;

import org.gradle.api.Action;
import org.gradle.api.Project;
import org.gradle.api.file.Directory;
import org.gradle.api.file.RegularFile;
import org.gradle.api.provider.Provider;
import java.io.File;
import org.gradle.api.file.RegularFileProperty;
import org.gradle.api.model.ObjectFactory;
import org.gradle.api.provider.Property;
import org.gradle.api.tasks.testing.Test;

import javax.inject.Inject;

/** Per-Test-task settings. Applying the plugin never shards a task without explicit opt-in. */
public abstract class ShardPilotExtension {
    private final Test task;
    private final ObjectFactory objects;
    private boolean verificationConfigured;
    private boolean historyConfigured;
    private boolean selectionConfigured;
    private boolean executionEvidenceConfigured;
    private boolean executionSelectionConfigured;
    private boolean compiledArtifactsConfigured;
    private boolean diagnosticsConfigured;
    private final ShardSelectionOptions selection;
    private final RegularFileProperty selectedManifest;
    private final RegularFileProperty verificationBaseline;
    private final Property<Integer> verificationShardCount;
    private final Property<Boolean> selectionEnabled;

    /**
     * Creates per-task settings managed and instantiated by Gradle.
     * @param task the owning test task
     * @param objects Gradle's object factory
     */
    @Inject
    public ShardPilotExtension(Test task, ObjectFactory objects) {
        this.task = task;
        File setupBase = task.getProject().getProjectDir();
        getSetupAffinitySelectionFile().fileProvider(task.getProject().getProviders()
                .gradleProperty("shardpilot.setupAffinitySelectionFile").map(path -> resolve(setupBase, path)));
        getSetupAffinitySelectionSha256().convention(task.getProject().getProviders().gradleProperty("shardpilot.setupAffinitySelectionSha256").orElse(""));
        getSetupAffinityFile().fileProvider(task.getProject().getProviders()
                .gradleProperty("shardpilot.setupAffinityFile").map(path -> resolve(setupBase, path)));
        this.objects = objects;
        this.verificationBaseline = objects.fileProperty();
        this.verificationShardCount = objects.property(Integer.class);
        this.selection = objects.newInstance(ShardSelectionOptions.class);
        this.selection.getClassDirectories().from(task.getTestClassesDirs());
        this.selection.getSuite().convention(selection.getProfile().map(ProfileSelection::defaultSuite));
        this.selection.getGitDirectory().convention(task.getProject().getLayout().getProjectDirectory());
        this.selection.getGitBase().convention("");
        this.selection.getGitHead().convention("HEAD");
        this.selection.getGitMergeBase().convention(true);
        this.selection.getGitFetch().convention(false);
        this.selection.getGitRemote().convention("origin");
        this.selection.getGitFetchDepth().convention(256);
        this.selection.getGitTimeoutSeconds().convention(30);
        this.selectedManifest = objects.fileProperty();
        this.selectionEnabled = objects.property(Boolean.class).convention(false);
    }

    /** Optional strict JSON metadata. Setting this file opts the owning task into AFFINITY_V1.
     * @return optional maintained metadata file
     */
    public abstract RegularFileProperty getSetupAffinityFile();

    /** Frozen canonical decision, consumed without scheduling its producer.
     * @return independently retained selection v3 file
     */
    public abstract RegularFileProperty getSetupAffinitySelectionFile();

    /** Independent digest from the trusted planning channel.
     * @return pinned canonical decision SHA-256
     */
    public abstract Property<String> getSetupAffinitySelectionSha256();

    Provider<String> setupAffinityText() {
        return task.getProject().getProviders().fileContents(getSetupAffinityFile()).getAsText()
                .map(text -> text.isBlank() ? "invalid configured setup affinity" : text)
                .orElse(getSetupAffinityFile().map(file -> "missing configured setup affinity")).orElse("");
    }

    /**
     * Enables an explicit manifest or configured profile, including for a single shard. Configure once outside
     * deferred task configuration, like verification(). Eligibility must not use the already
     * filtered candidate tree. Explicit selection requires enabled=true on the owning task.
     * @param action manifest or policy/profile, suite options and independent full eligible bytecode
     */
    public void selection(Action<? super ShardSelectionOptions> action) {
        if (selectionConfigured) throw new IllegalStateException("ShardPilot selection is already configured for " + task.getName());
        selectionConfigured = true;
        selectionEnabled.set(true);
        action.execute(selection);
        commandLineSelection();
        var project = task.getProject();
        String taskName = task.getName();
        String suffix = Character.toUpperCase(taskName.charAt(0)) + taskName.substring(1);
        boolean profile = selection.getPolicyFile().isPresent() || selection.getProfile().isPresent();
        boolean frozen = selection.getSnapshotDirectory().isPresent();
        if (selection.getPolicyFile().isPresent() != selection.getProfile().isPresent()) {
            throw new IllegalArgumentException("selectionPolicyFile and selectionProfile must be supplied together");
        }
        if (frozen && !profile) throw new IllegalArgumentException("selectionSnapshotDirectory requires profile selection");
        org.gradle.api.tasks.TaskProvider<AcquireGitChanges> acquisition = null;
        if (profile && !frozen) {
            acquisition = project.getTasks().register("acquire" + suffix + "GitChanges", AcquireGitChanges.class, producer -> {
                producer.setGroup("verification");
                producer.setDescription("Captures committed Git changes for the selected profile at execution time.");
                producer.getPolicyFile().set(selection.getPolicyFile());
                producer.getProfile().set(selection.getProfile());
                producer.getCheckout().set(selection.getGitDirectory());
                producer.getBase().set(selection.getGitBase());
                producer.getHead().set(selection.getGitHead());
                producer.getMergeBase().set(selection.getGitMergeBase());
                producer.getFetch().set(selection.getGitFetch());
                producer.getOffline().set(project.getGradle().getStartParameter().isOffline());
                producer.getRemote().set(selection.getGitRemote());
                producer.getFetchDepth().set(selection.getGitFetchDepth());
                producer.getTimeoutSeconds().set(selection.getGitTimeoutSeconds());
                producer.getSnapshot().set(project.getLayout().getBuildDirectory().file(selection.getSuite()
                        .map(suite -> {
                            TestSelection.validateSuite(suite);
                            return "shardpilot/" + taskName + "/selections/" + suite + "/git/changes.json";
                        })));
            });
        }
        var gitAcquisition = acquisition;
        var prepare = project.getTasks().register("prepare" + suffix + "Selection", PrepareTestSelection.class, producer -> {
            producer.setGroup("verification");
            producer.setDescription("Validates configured selection and records both eligibility baselines.");
            producer.getManifestFile().set(selection.getManifestFile());
            producer.getPolicyFile().set(selection.getPolicyFile());
            producer.getProfile().set(selection.getProfile());
            producer.getSnapshotDirectory().set(selection.getSnapshotDirectory());
            producer.getCheckout().set(selection.getGitDirectory());
            if (gitAcquisition != null) producer.getChangesFile().set(gitAcquisition.flatMap(AcquireGitChanges::getSnapshot));
            producer.getSuite().set(selection.getSuite());
            producer.getClasses().from(selection.getEligibleClasses());
            producer.getClassDirectories().from(selection.getClassDirectories());
            producer.getShardCount().set(getShardCount());
            producer.getHistory().set(project.getProviders().fileContents(getDurationsFile()).getAsText().orElse(""));
            producer.getSetupAffinity().set(setupAffinityText());
            producer.getSetupAffinityPath().set(getSetupAffinityFile().map(file -> file.getAsFile().getAbsolutePath()).orElse(""));
            producer.getDirectory().set(project.getLayout().getBuildDirectory().dir(
                    selection.getSuite().map(suite -> {
                        TestSelection.validateSuite(suite);
                        return "shardpilot/" + taskName + "/selections/" + suite + "/selection";
                    })));
        });
        selectedManifest.set(prepare.flatMap(producer -> producer.getDirectory().file("selected.yaml")));
        // This dependency runs before Test's skip/NO-SOURCE checks, unlike a doFirst validation.
        var validate = project.getTasks().register("validate" + suffix + "Selection", ValidateTestSelection.class, guard -> {
            guard.setGroup("verification");
            guard.setDescription("Checks explicit candidate equality before native Test can skip execution.");
            guard.getClasses().from(task.getCandidateClassFiles());
            guard.getClassDirectories().from(task.getTestClassesDirs());
            guard.getSelectionManifest().set(selectedManifest);
            guard.getShardCount().set(getShardCount());
            guard.getShardIndex().set(getShardIndex());
            guard.getProfileSelection().set(profile);
            guard.getFrozenSelection().set(frozen);
            guard.getHistory().set(project.getProviders().fileContents(getDurationsFile()).getAsText().orElse(""));
            guard.getSetupAffinity().set(setupAffinityText());
        });
        task.dependsOn(validate);
        configureRequiredWorker(project, suffix, taskName);
        task.getReports().getJunitXml().getOutputLocation().set(project.getLayout().getBuildDirectory()
                .dir(outputNamespace().map(path -> path + "/test-results")));
        task.getReports().getHtml().getOutputLocation().set(project.getLayout().getBuildDirectory()
                .dir(outputNamespace().map(path -> path + "/test-report")));
    }

    private void configureRequiredWorker(Project project, String suffix, String taskName) {
        var archive = project.getLayout().getBuildDirectory().file("shardpilot/" + taskName + "/setup-affinity-worker.jar");
        // Consumers can still configure their normal test classpath before finalization.
        project.afterEvaluate(ignored -> {
            String metadata = setupAffinityText().get();
            if (metadata.isEmpty() || !SetupAffinity.REQUIRED_ADAPTER.equals(SetupAffinity.parse(metadata).adapter())) return;
            var worker = project.getTasks().register("extract" + suffix + "SetupAffinityWorker",
                    ExtractSetupAffinityWorker.class, extract -> extract.getArchive().set(archive));
            task.setClasspath(task.getClasspath().plus(project.files(worker.flatMap(ExtractSetupAffinityWorker::getArchive))));
        });
    }

    private static File resolve(File base, String path) {
        File file = new File(path);
        return (file.isAbsolute() ? file : new File(base, path)).toPath().toAbsolutePath().normalize().toFile();
    }

    private static boolean booleanValue(String value) {
        if (!value.equals("true") && !value.equals("false")) throw new IllegalArgumentException("ShardPilot boolean parameters require true or false");
        return Boolean.parseBoolean(value);
    }

    private void commandLineSelection() {
        // Global CLI parameters override each explicitly opted-in task's DSL defaults/settings.
        var providers = task.getProject().getProviders();
        var layout = task.getProject().getLayout();
        File base = layout.getProjectDirectory().getAsFile();
        var policy = providers.gradleProperty("shardpilot.selectionPolicyFile");
        if (policy.isPresent()) selection.getPolicyFile().set(layout.file(policy.map(path -> resolve(base, path))));
        var manifest = providers.gradleProperty("shardpilot.selectionManifestFile");
        if (manifest.isPresent()) selection.getManifestFile().set(layout.file(manifest.map(path -> resolve(base, path))));
        var profile = providers.gradleProperty("shardpilot.selectionProfile");
        if (profile.isPresent()) selection.getProfile().set(profile);
        var suite = providers.gradleProperty("shardpilot.selectionSuite");
        if (suite.isPresent()) selection.getSuite().set(suite);
        var snapshot = providers.gradleProperty("shardpilot.selectionSnapshotDirectory");
        if (snapshot.isPresent()) selection.getSnapshotDirectory().set(layout.dir(snapshot.map(path -> resolve(base, path))));
        var checkout = providers.gradleProperty("shardpilot.gitDirectory");
        if (checkout.isPresent()) selection.getGitDirectory().set(layout.dir(checkout.map(path -> resolve(base, path))));
        var gitBase = providers.gradleProperty("shardpilot.gitBase");
        if (gitBase.isPresent()) selection.getGitBase().set(gitBase);
        var head = providers.gradleProperty("shardpilot.gitHead");
        if (head.isPresent()) selection.getGitHead().set(head);
        var merge = providers.gradleProperty("shardpilot.gitMergeBase");
        if (merge.isPresent()) selection.getGitMergeBase().set(merge.map(ShardPilotExtension::booleanValue));
        var fetch = providers.gradleProperty("shardpilot.gitFetch");
        if (fetch.isPresent()) selection.getGitFetch().set(fetch.map(ShardPilotExtension::booleanValue));
        var remote = providers.gradleProperty("shardpilot.gitRemote");
        if (remote.isPresent()) selection.getGitRemote().set(remote);
        var depth = providers.gradleProperty("shardpilot.gitFetchDepth");
        if (depth.isPresent()) selection.getGitFetchDepth().set(depth.map(Integer::parseInt));
        var timeout = providers.gradleProperty("shardpilot.gitTimeoutSeconds");
        if (timeout.isPresent()) selection.getGitTimeoutSeconds().set(timeout.map(Integer::parseInt));
    }

    // Internal adapter wiring. Providers keep configuration order independent and cache-safe.
    RegularFileProperty selectedManifest() { return selectedManifest; }

    Provider<Boolean> selectionEnabled() { return selectionEnabled; }

    Provider<RegularFile> selectionIdentity() {
        return task.getProject().getLayout().file(selectedManifest.map(file ->
                file.getAsFile().toPath().resolveSibling("selection.id").toFile()));
    }

    Provider<Directory> selectedDirectory(
            Provider<Directory> base) {
        return task.getProject().getLayout().dir(selectedOutput(base.map(Directory::getAsFile)));
    }

    Provider<RegularFile> selectedFile(
            Provider<RegularFile> base) {
        return task.getProject().getLayout().file(selectedOutput(base.map(RegularFile::getAsFile)));
    }

    private Provider<File> selectedOutput(Provider<File> base) {
        // Rebase explicit overrides too, retaining their filename without reusing full-suite outputs.
        return selection.getSuite().flatMap(suite -> base.map(file -> {
            TestSelection.validateSuite(suite);
            return file.toPath().toAbsolutePath().getParent().resolve("selections").resolve(suite)
                    .resolve(file.getName()).toFile();
        })).orElse(base);
    }

    Provider<String> outputNamespace() {
        String base = "shardpilot/" + task.getName();
        return selection.getSuite().map(suite -> {
            TestSelection.validateSuite(suite);
            return base + "/selections/" + suite;
        }).orElse(base);
    }

    /**
     * Explicitly configures Gradle's test processes, even when sharding is disabled.
     * Only supplied values are changed. Providers are resolved after the action returns,
     * during task configuration, before Gradle snapshots inputs or launches a process.
     * Later native Test configuration can override these values in the usual Gradle order.
     * @param action optional heap, parallel process count and process replacement settings
     */
    public void testProcesses(Action<? super TestProcessOptions> action) {
        TestProcessOptions options = objects.newInstance(TestProcessOptions.class);
        action.execute(options);
        options.applyTo(task);
    }

    /**
     * Registers opt-in manifest preparation, actual selection and cross-job coverage verification.
     * The caller supplies an unsharded eligible class tree, including its own discovery restrictions.
     * No application naming convention or CI provider is assumed. Configure this block once per task.
     * Call outside a deferred TaskProvider.configure action, which cannot register sibling tasks.
     * Only the actual-manifest task becomes a test dependency. Preparation and aggregation remain
     * explicit CI steps; an aggregation-only invocation never manufactures missing evidence.
     * @param action eligible bytecode, partition size, artifact directories and verification policy
     */
    public void verification(Action<? super ShardVerificationOptions> action) {
        if (verificationConfigured) throw new IllegalStateException("ShardPilot verification is already configured for " + task.getName());
        verificationConfigured = true;
        ShardVerificationOptions options = objects.newInstance(ShardVerificationOptions.class);
        String directory = "shardpilot/" + task.getName();
        options.getClassDirectories().from(task.getTestClassesDirs());
        options.getShardCount().convention(getShardCount());
        options.getPlannedDirectory().convention(task.getProject().getLayout().getBuildDirectory().dir(directory + "/plan"));
        options.getActualDirectory().convention(task.getProject().getLayout().getBuildDirectory().dir(directory + "/actual"));
        options.getReportFile().convention(task.getProject().getLayout().getBuildDirectory().file(directory + "/coverage.json"));
        options.getHtmlReportFile().convention(task.getProject().getLayout().getBuildDirectory().file(directory + "/coverage.html"));
        options.getVerifyActual().convention(task.getProject().getProviders().gradleProperty("shardpilot.verifyActual")
                .map(Boolean::parseBoolean).orElse(true));
        options.getRequireNonEmptyShards().convention(true);
        action.execute(options);
        verificationBaseline.set(selectedDirectory(options.getPlannedDirectory()).map(dir -> dir.file("baseline.yaml")));
        verificationShardCount.set(options.getShardCount());
        ShardVerification.configure(task, this, options);
    }

    /**
     * Registers an explicit, cacheable refresh task using already available reports and bytecode.
     * Configure once, outside a deferred TaskProvider.configure action, like verification().
     * No test or compilation dependency is added; callers download or prepare evidence explicitly.
     * Verification conventions are resolved lazily, irrespective of the order of these two blocks.
     * @param action reports, eligibility source, output locations and conservative refresh policies
     */
    public void history(Action<? super ShardHistoryOptions> action) {
        if (historyConfigured) throw new IllegalStateException("ShardPilot history is already configured for " + task.getName());
        historyConfigured = true;
        ShardHistoryOptions options = objects.newInstance(ShardHistoryOptions.class);
        var layout = task.getProject().getLayout();
        var directory = outputNamespace();
        options.getReports().from(task.getReports().getJunitXml().getOutputLocation());
        options.getOutputFile().convention(layout.getBuildDirectory().file(directory.map(path -> path + "/durations.tsv")));
        options.getReportFile().convention(layout.getBuildDirectory().file(directory.map(path -> path + "/durations.json")));
        options.getMinimumSeconds().convention(.1);
        options.getPrecision().convention(1);
        options.getIncludeFailedSuites().convention(false);
        options.getDuplicates().convention(DurationHistoryRefresh.Duplicates.FAIL);
        options.getMinimumCoverage().convention(0.0);
        options.getPruning().convention(ShardHistoryOptions.Pruning.AUTO);
        action.execute(options);
        ShardHistory.configure(task, this, options, verificationBaseline, verificationShardCount);
    }

    /**
     * Registers an opt-in artifact-only C5/C2 bridge. Call after selection() to inherit its profile,
     * policy and timing conventions. A retained baseline/snapshot and trusted revision are still required;
     * this task never schedules Test, Git, compilation, planning or C3 sealing.
     * @param action frozen inputs, canonical output and optional independent C3 verification
     */
    @SuppressWarnings("unused") // Public managed Groovy/Kotlin DSL, exercised by TestKit.
    public void executionSelection(@org.jspecify.annotations.NonNull Action<? super PrepareExecutionSelection> action) {
        if (executionSelectionConfigured) throw new IllegalStateException("Execution selection is already configured");
        executionSelectionConfigured = true;
        String name = task.getName();
        String suffix = Character.toUpperCase(name.charAt(0)) + name.substring(1);
        var layout = task.getProject().getLayout();
        task.getProject().getTasks().register("prepare" + suffix + "ExecutionSelection", PrepareExecutionSelection.class, producer -> {
            producer.setGroup("verification"); producer.setDescription("Binds a frozen C5 decision and optional compiled inputs to C2 selection identity.");
            // Empty owner selection properties must not erase standalone CLI/default conventions.
            if (selectionConfigured) {
                producer.getPolicyFile().convention(selection.getPolicyFile()); producer.getProfile().convention(selection.getProfile());
                producer.getSuite().convention(selection.getSuite()); producer.getHistoryFile().convention(getDurationsFile());
                producer.getSnapshotDirectory().convention(selection.getSnapshotDirectory());
                producer.getExplicitManifestFile().convention(selection.getManifestFile());
            }
            producer.getSetupAffinityFile().convention(getSetupAffinityFile());
            producer.getShardCount().convention(getShardCount());
            producer.getSelectionFile().convention(layout.getBuildDirectory().file("shardpilot/" + name + "/execution-selection.json"));
            action.execute(producer);
        });
    }

    /**
     * Registers one explicit, artifact-only C2 gate named verify&lt;Task&gt;ExecutionEvidence.
     * Configure once outside a deferred TaskProvider.configure action. The action supplies trusted
     * request/eligibility/selection and downloaded nodes; this task never depends on Test, compile,
     * prepare or Git acquisition tasks. Missing inputs fail with fresh JSON/HTML diagnostics.
     * @param action retained evidence, output paths and optional lowered resource limits
     */
    @SuppressWarnings("unused") // Public Groovy/Kotlin DSL entry point; invoked dynamically in TestKit builds.
    public void executionEvidence(@org.jspecify.annotations.NonNull Action<? super VerifyExecutionEvidence> action) {
        if (executionEvidenceConfigured) throw new IllegalStateException("ShardPilot execution evidence is already configured for " + task.getName());
        executionEvidenceConfigured = true;
        String name = task.getName();
        String suffix = Character.toUpperCase(name.charAt(0)) + name.substring(1);
        var layout = task.getProject().getLayout();
        task.getProject().getTasks().register("verify" + suffix + "ExecutionEvidence", VerifyExecutionEvidence.class, verifier -> {
            verifier.setGroup("verification");
            verifier.setDescription("Validates retained native execution evidence without running producers.");
            verifier.getReportFile().convention(layout.getBuildDirectory().file(outputNamespace().map(path -> path + "/execution-evidence.json")));
            verifier.getHtmlReportFile().convention(layout.getBuildDirectory().file(outputNamespace().map(path -> path + "/execution-evidence.html")));
            action.execute(verifier);
        });
    }

    /**
     * Opts this Test task into C3 without enabling sharding. Registers seal&lt;Task&gt;CompiledArtifacts
     * and verify&lt;Task&gt;CompiledArtifacts; verification is a Test dependency and a final pre-worker
     * check. Neither C3 task schedules compilation, planning or dependency resolution. Native Test
     * dependencies remain consumer-owned; artifact-only CI workers must still disable producers.
     * @param action trusted cohort, root-relative paths and optional lowered resource limits
     */
    @SuppressWarnings("unused") // Public Groovy/Kotlin DSL, exercised through real TestKit consumers.
    public void compiledArtifacts(@org.jspecify.annotations.NonNull Action<? super CompiledArtifactOptions> action) {
        if (compiledArtifactsConfigured) throw new IllegalStateException("ShardPilot compiled artifacts are already configured for " + task.getName());
        compiledArtifactsConfigured = true;
        var options = objects.newInstance(CompiledArtifactOptions.class);
        var layout = task.getProject().getLayout();
        options.getBaseDirectory().convention(layout.getProjectDirectory());
        options.getManifestFile().convention(layout.getBuildDirectory().file("shardpilot/" + task.getName() + "/compiled-artifacts.json"));
        options.getSuite().convention(task.getName());
        options.getRevision().convention(task.getProject().getProviders().gradleProperty("shardpilot.compiledRevision"));
        options.getExpectedManifestSha256().convention(task.getProject().getProviders().gradleProperty("shardpilot.compiledManifestSha256").orElse(""));
        action.execute(options);
        String name = task.getName(); String suffix = Character.toUpperCase(name.charAt(0)) + name.substring(1);
        task.getProject().getTasks().register("seal" + suffix + "CompiledArtifacts", SealCompiledArtifacts.class, producer -> {
            producer.setGroup("build"); producer.setDescription("Seals already compiled artifacts without running producers."); producer.setOptions(options);
        });
        var verifier = task.getProject().getTasks().register("verify" + suffix + "CompiledArtifacts", VerifyCompiledArtifacts.class, gate -> {
            gate.setGroup("verification"); gate.setDescription("Verifies retained compiled artifacts without rebuilding them."); gate.setOptions(options);
        });
        // Keep this gate independent of sharding opt-in and of Test's NO-SOURCE/cache outcome.
        // Never depend on the sealer here: a worker must not regenerate its own expected evidence.
        task.dependsOn(verifier);
        task.doFirst(new CompiledArtifactGuard(options));
    }

    /**
     * Prepares external C4 supervision and an independent final check; never wraps this Test in
     * a nested Gradle invocation or assumes a finalizer can survive SIGKILL.
     * @param action expected CI identity, bounded sampling and optional dedicated Docker endpoint
     */
    @SuppressWarnings("unused") // Public Groovy/Kotlin DSL.
    public void diagnostics(@org.jspecify.annotations.NonNull Action<? super DiagnosticsOptions> action) {
        if (diagnosticsConfigured) throw new IllegalStateException("ShardPilot diagnostics are already configured for " + task.getName());
        diagnosticsConfigured = true;
        var options = objects.newInstance(DiagnosticsOptions.class);
        var project = task.getProject(); var layout = project.getLayout();
        options.getDirectory().convention(layout.getBuildDirectory().dir("shardpilot/" + task.getName() + "/diagnostics"));
        options.getConfigurationFile().convention(layout.getBuildDirectory().file("shardpilot/" + task.getName() + "/diagnostics-config.json"));
        options.getSuite().convention(task.getName());
        options.getRevision().convention(project.getProviders().gradleProperty("shardpilot.diagnosticsRevision"));
        options.getRunId().convention(project.getProviders().gradleProperty("shardpilot.diagnosticsRunId"));
        options.getAttempt().convention(project.getProviders().gradleProperty("shardpilot.diagnosticsAttempt").map(Integer::valueOf));
        options.getNode().convention(project.getProviders().gradleProperty("shardpilot.diagnosticsNode"));
        action.execute(options);
        String name = task.getName(); String suffix = Character.toUpperCase(name.charAt(0)) + name.substring(1);
        project.getTasks().register("prepare" + suffix + "Diagnostics", PrepareDiagnostics.class, configuration -> {
            configuration.setGroup("verification"); configuration.setDescription("Prepares opt-in external diagnostics without starting tests."); configuration.setOptions(options);
        });
        project.getTasks().register("verify" + suffix + "Diagnostics", VerifyDiagnostics.class, verifier -> {
            verifier.setGroup("verification"); verifier.setDescription("Checks retained process diagnostics and final container state."); verifier.setOptions(options);
        });
    }

    /**
     * Controls opt-in for this task.
     * @return whether this test task participates in sharding; defaults to false
     */
    public abstract Property<Boolean> getEnabled();

    /**
     * Configures the size of the CI partition.
     * @return total shards, defaulting to the shardpilot.count Gradle property, then 1
     */
    public abstract Property<Integer> getShardCount();

    /**
     * Selects this job's partition.
     * @return one-based shard index, defaulting to the shardpilot.index Gradle property, then 1
     */
    public abstract Property<Integer> getShardIndex();

    /**
     * Supplies immutable timing metadata shared by all jobs in a run.
     * @return optional UTF-8 TSV history; unset or missing history uses hash-only assignment
     */
    public abstract RegularFileProperty getDurationsFile();
}
