# Setup-aware scheduling — development contract

This opt-in source feature is not part of the published 0.6.0 release. Existing consumers keep their pinned release. Do not republish modified bytes as 0.6.0; release and checksum review precede adoption.

## Compatibility and scope

Without `setupAffinityFile` the existing LPT/hash algorithm, selection v2 bytes, `ExecutionSelection.Inputs` record and existing constructor/method signatures remain unchanged. The new core entry point is `SetupAffinity.plan(history, count, selected, metadata)`. Core code has no Spring dependency and never loads consumer classes.

The first algorithm, `AFFINITY_V1`, prefers whole JVM-local groups. It begins with the existing LPT/hash plan, considers consolidation onto existing member owners, and accepts only reductions in the number of split groups. The known maximum load cannot grow by more than the declared ratio, capped at **0.05**. Ties use measured maximum load and ordered class ownership. Unmeasured families retain their original hash owner. This is a bounded deterministic heuristic, not an optimal scheduler or a startup-time model.

A selected cohort is never widened. Metadata is checked against full eligibility before intersecting groups with selection. Nested classes follow their outer family. Migration/reset requirements remain owned by fixtures; grouping does not create resources, change transactions or share databases.

## Metadata

Use strict bounded JSON, UTF-8, at most 1 MiB. Duplicate/unknown fields, duplicate ownership, unsupported capabilities and malformed identities fail closed. JSON tags/aliases or executable configuration are not accepted. The full example below is also the only currently supported execution profile:

```json
{
  "schemaVersion": 1,
  "kind": "AFFINITY_V1",
  "mappingVersion": "example-v1",
  "maxLoadRegression": 0.05,
  "executionProfile": {
    "adapter": "spock-terminal-last-v1",
    "maxParallelForks": 1,
    "forkEvery": 0,
    "springCacheSize": 1,
    "parallelMethods": false
  },
  "groups": [{
    "id": "shared-context",
    "members": ["example.FirstIT", "example.ClosingIT"],
    "terminalMembers": ["example.ClosingIT"],
    "reuseScope": "JVM",
    "engine": "spock",
    "orderPolicy": "terminal-last-v1"
  }],
  "isolatedFamilies": [{
    "family": "example.MigrationIT",
    "freshness": "FRESH_FIXTURE_PER_CLASS"
  }]
}
```

Group and isolated members must exist in the full native inventory; an isolated family cannot belong to a group. Up to 256 groups, 10,000 declared families and 1,024 shards are accepted. IDs are bounded to 128 characters and binary names to 512. The alternate freshness label is `FRESH_CLUSTER_PER_CASE`. Neither label changes the existing fixture lifecycle. Exact source bytes, including whitespace, participate in evidence identity.

Revision, suite and eligibility identity are bound in canonical execution selection, rather than duplicated in a mutable committed metadata file. Raw metadata remains a maintained declarative input; keep it outside generated output directories. Producer ownership guards reject output aliases, and the artifact-only writer protects metadata before replacing owned outputs.

## Gradle adapter

For an already configured explicit/profile selection and native class inventory:

```groovy
pilot.setupAffinityFile = layout.projectDirectory.file('gradle/setup-affinity.json')
```

An optional CLI file convention is `-Pshardpilot.setupAffinityFile=...`. Only tasks with explicit selection may execute affinity. Producer manifests, the native class filter and candidate equality guard use the same planner. The extra selection output `setup-affinity.json` explains baseline/proposed measured maximums, per-group owners and unknown timing constraints. Existing C5 selection reports remain the baseline selection evidence; the additional report describes affinity ownership.

Before executing tests, configure the supporting worker adapter capability and existing runtime settings:

```groovy
test {
    maxParallelForks = 1
    forkEvery = 0
    systemProperty 'spring.test.context.cache.maxSize', '1'
    systemProperty 'shardpilot.setupAffinityAdapter', 'spock-terminal-last-v1'
}
```

The worker also requires **independently delivered** `shardpilot.setupAffinitySelectionFile` and `shardpilot.setupAffinitySelectionSha256`. These must reference a retained canonical v3 decision and its trusted producer digest; do not compute a new trusted pin from untrusted worker downloads. The plugin checks exact metadata, local manifest hash, selected cohort and shard count against this decision before starting the JVM. A metadata change fails even if the partition is unchanged. No producer dependency is added to repair missing worker evidence.

The runtime order transport uses two JVM properties: `shardpilot.setupAffinityOrder` and its SHA-256 pin `shardpilot.setupAffinityOrderSha256`. Its bounded JDK-properties format contains `schemaVersion`, `algorithm`, `metadataSha256`, `groups`, and indexed `group.N.id`, `group.N.members`, `group.N.terminalMembers`. Values contain validated IDs and class names only; generation has no timestamps. The supporting adapter must reject incompatible actual contexts, invalidation barriers and parallel execution. Native Spock uses `spock.parallel.enabled`; configuration-script parallelism must also be checked against the discovered engine configuration. YAML membership ordering is not execution ordering.

## Execution evidence

`ExecutionSelection.write(inputs, output, affinityFile)` produces canonical selection **v3**. The unchanged two-argument overload still produces the original v2 bytes. V3 embeds the exact metadata text in `scheduling` and binds its digest and algorithm in provenance (`engineVersion=2`). C2 accepts v1/v2/v3 selection as appropriate, while retaining existing request/node/C3 protocols. Old consumers reject v3.

The standalone Gradle `PrepareExecutionSelection.setupAffinityFile` is optional and inherited from the owning task when configured. Artifact reading remains bounded and protected by core ownership checks. Configuration-cache restore must reconstruct providers without a Project/ProjectLayout reference inside build-owned file value sources. Changes to metadata, selection pins and execution inputs invalidate the relevant snapshots.

## Validation and rollout

The tests cover parser failures, legacy equivalence, deterministic grouping, partial selection, nesting, unknown durations, the 5% bound and overflow, source alias protection, C2/C3 v3 binding, stale metadata/pins, native producer/worker partitions and configuration-cache reuse. Miniature consumers exercise only synthetic tests. The OPS Spring/Spock fixture separately verifies terminal-last, incompatible contexts, transport pins and sequential execution; no OPS application or container suite is needed for these checks.

Step C compares frozen plans before any application benchmark. Startup-cost calibration, cross-engine ordering, several overlapping reusable resources, Maven scheduling opt-in and automatic Spring fingerprints remain outside this first implementation. A supporting release, reviewed binary/metadata/source checksums and consumer pin update are required before enabling the OPS pilot. Full nightly configuration remains separately controlled.
