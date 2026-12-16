# Registry consumer acceptance: ShardPilot 0.6.0

[Fresh-consumer guide](../release-consumers.md) · [Release notes](../releases/0.6.0.md) ·
[Compact evidence](../evidence/registry-consumers-0.6.0-2026-11-19.json)

On **19 November 2026**, fresh Gradle and Maven projects accepted the published **0.6.0**
packages through profiles, frozen selection, compilation integrity and native execution-evidence
verification. All **ten scenarios** passed their acceptance assertions. The receipt identifies
`audited-registries`; no producer publication or included ShardPilot source build supplied the plugin.

## Exact inputs and environment

- Input [published audit 44404724545](https://github.com/sjacek/shardpilot/actions/runs/44404724545)
  ran on tooling commit `a4f36392494955c10a415b03c290cba25005795a` with no version input.
  Its request selected `version=0.6.0` and `defaultPublishedVersion=0.6.0`.
- Signed release tag `v0.6.0` binds the registry bytes to source
  `55c44e8d85f0b75c83807c62211bbac71797f83e`. This is separate from the consumer fixture revision
  `a4f36392494955c10a415b03c290cba25005795a` used for Git changes and compiled inputs.
- The importer re-read the complete signature, source, registry and isolated-execution evidence.
  Its fifteen authenticated files came from Gradle Plugin Portal and Maven Central; their public
  URLs, byte counts and SHA-256 values are retained in the compact receipt.
- Local Windows execution used **Gradle 9.9.1**, **Maven 3.10.0** and **Temurin 25.0.1**.
  The native fixture compiles Java 17 bytecode. This is not a new hosted JDK compatibility matrix.
- Fresh projects and tool homes received only reviewed dependency/distribution downloads.
  Cached ShardPilot binaries, user settings, init scripts and credentials were excluded.
  The authenticated registry files were staged into an exact file repository; the Gradle
  versioned marker and Maven coordinates resolved those same bytes. This does not exercise
  the public registries during each offline worker invocation.
- Preparation, workers and aggregation requested offline mode. Native strict Gradle verification
  and Maven checksum enforcement remained enabled, with exact publication pins in disposable
  policies. No committed dependency baseline or trust exception changed.

## Observed results

Each tool ran two native workers and artifact-only aggregation for every scenario.
The three successful profiles produced identical selection identities in Gradle and Maven.

| Scenario | Gradle | Maven | Required observation |
| --- | --- | --- | --- |
| `smoke-testdata` | Passed | Passed | Two of three eligible tests executed; C2 and bound C3 checks passed. |
| `full-testdata` | Passed | Passed | All three tests executed; full-selection mode and the complete eligibility remained bound. |
| `acceptance-affected-testdata` | Passed | Passed | Two tests selected from an actual committed Git diff; C2/C3 passed. |
| Changed compiled bytes | Expected rejection | Expected rejection | Both workers failed with `FILE_CONTENT_MISMATCH`; no native worker XML was created. |
| Wrong expected revision | Expected rejection | Expected rejection | Both workers failed with `REVISION_MISMATCH`; no native worker XML was created. |

The six positive scenarios executed **14 tests**, with no native failures, errors or skips.
Each C2 report passed provenance, native-process, planned/reported-coverage and skip-policy gates;
its selection provenance binds the exact compiled-manifest SHA-256. Original frozen snapshots
remained unchanged during workers and aggregation.

All four negative scenarios retained nonzero worker and aggregation exits. C2 reported
`FAILED` / `COMPILED_ARTIFACT_MISMATCH`; the harness alone records `EXPECTED_REJECTION`.
Neither a native failure nor the aggregate failure was converted into a successful execution.

The affected fixture uses the real `55c44e8..a4f3639` Git diff and the documented broad fixture
rule. Matching fixture selections do not establish the correctness of production module ownership
or service policies. No commits or pushes were created by the acceptance run.

## Retained reports

The local report archive is:

```text
build/registry-consumer-acceptance-0.6.0-2026-11-19/registry-consumers-0.6.0-2026-11-19-reports.zip
SHA-256: 6b40d1bf47142b0715189e27191d19eba27319d8ca02d0e5fb79a3a37fb38466
```

Its **400 entries** include the original publication/acceptance receipts, per-scenario workflow
records, native XML, JSON/HTML C2 reports, C3 manifests and compiled fixture files, frozen
selection/plan evidence, logs, tool-version output and the original input audit report ZIP.
`retention.json` binds every retained data file to its size and SHA-256; the archive was reopened
and all indexed bytes were checked. The archive has a separate `.zip.sha256` sidecar.
Dependency homes, the staged publication repository and the cloned Git database are excluded.

The archive remains local, outside version control; it is not a GitHub Actions artifact or a
public download. The committed [compact receipt](../evidence/registry-consumers-0.6.0-2026-11-19.json)
preserves publication provenance, registry URLs/hashes, scenario outcomes, output hashes and
archive identity. The full working directories remain under the same ignored local output root.

## Boundaries and next step

This is local maintainer acceptance of authenticated published packages, separate from the
candidate-publication checks in CI. Job/run identifiers in the fixture evidence are explicitly
synthetic. The separately linked Linux audit supplies container isolation and syscall traces;
this Windows consumer run adds no network-namespace or strace measurement.

Registry-mode profile/C2/C3 acceptance for 0.6.0 is complete. Controlled adoption in
`tichodroma-svc` and `ops-svc`, independent full-suite gates and service-specific policies remain
separate work. Benchmarking remains deferred until dev is ready. These checks establish no
speedup, production-security certification or independent security review.
