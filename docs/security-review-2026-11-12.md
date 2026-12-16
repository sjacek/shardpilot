# Preliminary review follow-up: 12 November 2026

[Security policy](https://github.com/sjacek/shardpilot/blob/main/SECURITY.md) | [Trust boundaries](security.md) | [Testing](testing.md)

This is a maintainer-side follow-up to the preliminary OSINT/IT/cybersecurity report supplied
on 12 November 2026. It records reproducible repository evidence, documentation changes and
remaining work. It is not an independent penetration test, a dependency vulnerability scan or a
production-security approval. The report's recommendations are inputs to this review, not
instructions that authorize changes to GitHub settings, publication or consumer infrastructure.

## Current status: 19 November 2026

Published **0.6.0** remains the reviewed baseline. The default-input audit and the separate
registry-mode profile/C2/C3 consumer acceptance are now complete; the historical checkpoints
below preserve their original outstanding work and evidence boundaries.

| Area | Confirmed evidence | Boundary / next step |
| --- | --- | --- |
| Default published baseline | [Audit 44404724545](https://github.com/sjacek/shardpilot/actions/runs/44404724545), using tooling `a4f3639`, ran with no version input and selected 0.6.0/source `55c44e8`. All fifteen registry files, ten signatures, 28 isolated executions, eight comparisons and 24 negative controls passed. | The original explicit-version audit and its former 0.5.0 policy snapshot remain unchanged. |
| Fresh registry consumers | [Local receipt and report](reports/registry-consumers-0.6.0-2026-11-19.md): all ten Gradle/Maven smoke/full/affected and byte/revision rejection scenarios passed using authenticated published files. Positive C2/C3 verification and profile-decision parity passed. | Windows/JDK 25, Gradle 9.9.1, Maven 3.10.0; synthetic local job metadata. No hosted registry-consumer job or production service migration is claimed. |
| Source CI and Pages | [Main run 44401822765](https://github.com/sjacek/shardpilot/actions/runs/44401822765) passed all fifteen jobs; [Pages deployment](https://github.com/sjacek/shardpilot/actions/runs/44401821582) passed for the same tooling revision. | Candidate-publication consumers in CI remain distinct from the local registry-mode receipt. |
| Remaining assurance and adoption | Registry acceptance enables controlled service CI adoption. | Preserve independent full-suite gates and reviewed service policies. Real-suite benchmarking remains deferred; independent external security assurance remains separate. |

The [compact registry-consumer record](evidence/registry-consumers-0.6.0-2026-11-19.json) binds
the exact publication cohort, source-audit identity, scenario outputs and retained archive.
The [audit details](published-artifact-audit.md#subsequent-default-input-and-consumer-checks)
separate source/tooling revisions and observed network isolation. Dated dependency findings
and their scoped treatment below remain visible; this is not a zero-vulnerability claim.

## Current status: 18 November 2026

Published **0.6.0** is the reviewed audit baseline, bound to signed tag `v0.6.0` and source
`55c44e8d85f0b75c83807c62211bbac71797f83e`. The
[compact evidence](evidence/published-0.6.0-2026-11-18.json) preserves the original successful
run, including its then-current 0.5.0 default policy. Historical checkpoints below retain
their original versions, sources and findings.

| Area | Confirmed evidence | Boundary / next step |
| --- | --- | --- |
| Publication | [Gradle run 44361061145](https://github.com/sjacek/shardpilot/actions/runs/44361061145) and [Maven run 44381113420](https://github.com/sjacek/shardpilot/actions/runs/44381113420) passed from the same signed tag; Central confirmed `PUBLISHED`. | Immutable 0.6.0 artifacts and tag remain unchanged. |
| Published bytes and identity | [Audit 44388856211](https://github.com/sjacek/shardpilot/actions/runs/44388856211) checked fifteen registry files, tagged Java sources and ten OpenPGP signatures: nine Maven files plus the tag. | The reviewed publisher fingerprint is unchanged. Registry TLS/GitHub keys are not an out-of-band identity check or reproducible-build proof. |
| Isolated execution | Gradle/Jupiter, Spock, TestNG and Maven/Jupiter: 28 offline runs, eight full-versus-2/4-shard comparisons, zero observed outbound attempts, 24 rejected evidence mutations. | Bounded authored fixtures. [Audit record and limits](published-artifact-audit.md#published-060-baseline-18-november-2026). |
| Source compatibility and package consumers | [Main run 44108092831](https://github.com/sjacek/shardpilot/actions/runs/44108092831) and both publication gates passed the matrices, signing and fresh file-publication profile/C2/C3 consumers. | Registry-mode profile/C2/C3 acceptance has its own receipt and remains a follow-up; source/candidate checks are not that receipt. |
| Dependency checks | Both distribution security jobs passed in the release workflows under the reviewed scope/severity policy; full Maven tooling diagnostics remain separate. | No zero-vulnerability claim. Dated findings and triage below retain their original database/scope. |
| Performance and external assurance | Real-suite benchmark remains deferred. | No measured speedup, independent penetration test or production-security certification is claimed. |

The default launcher/registry CLI now selects 0.6.0 and rejects a different source commit for
that default. Explicit older published releases remain supported. Optional Git/profile,
execution-evidence, compiled-input and diagnostic paths keep their dedicated regression gates;
the published audit does not establish every combination of those paths or every consumer.

## Current status: 13 November 2026

**Historical checkpoint. The 18 November section above records the current baseline.**

This section supersedes the outstanding-work wording in the dated implementation stages below.
Those stages retain what was known at the time; they are not the current release verdict.

| Area | Confirmed evidence | Boundary / next step |
| --- | --- | --- |
| Private reporting | GitHub repository API confirmed Private Vulnerability Reporting enabled on 13 November. | A signed-in external reporter's access/submission was not independently exercised. |
| Published artifacts and isolation | Public **0.5.0**, source `dacbfbdb07e61f37ffa524fb286a97483c6c93e9`: [hosted audit 43446236408](https://github.com/sjacek/shardpilot/actions/runs/43446236408) verified fifteen registry files, ten signatures and fourteen offline consumers. | The reviewed default now uses 0.5.0. Historical 0.4.0 evidence remains intact. [Audit record and limits](published-artifact-audit.md#published-050-baseline-13-november-2026). |
| Source compatibility and signing | [Main run 43435082883](https://github.com/sjacek/shardpilot/actions/runs/43435082883), source `dacbfbdb07e61f37ffa524fb286a97483c6c93e9`, passed all fifteen jobs: warmup, eight Gradle cells, three Maven cells, upload-disabled signing and two security jobs. | This source is the signed `v0.5.0` release; registry execution evidence is recorded separately. |
| Dependency security and integrity | Actions pinned to SHAs; reviewed byte baselines; four blocking scopes per distribution pass. Maven guard controls pass fourteen offline cases. | Maven full-tooling diagnostic retains **two High and two Medium** Site/Jetty findings. No suppression, fixed-CVE or zero-vulnerability claim. [Full follow-up](dependency-remediation-2026-11-13.md#hosted-confirmation-13-november-2026). |
| Execution equivalence | Deterministic Gradle Jupiter/Spock/TestNG and Maven Surefire/Failsafe compare full execution with two/four shards, including identities, multiplicities, outcomes and skips. | Bounded fixtures, not all consumer suites or feature combinations. |
| Required gates | Fourteen main checks retain the eleven matrix cells, signed bundle and two distribution scans; release jobs also require the full published-baseline audit. | 0.5.0 is published in both registries; future release tags keep these independent gates. |
| Performance and external assurance | Real-suite benchmark explicitly deferred. | No measured speedup, independent audit or production-security certification is claimed. |

[0.5.0](releases/0.5.0.md) was published to both registries on 13 November. Its successful
post-publication audit supports the reviewed policy update from 0.4.0 to 0.5.0, with the same
publisher fingerprint. The 0.4.0 evidence, original policy snapshots and immutable tags are preserved.

The expanded [published-framework harness](published-artifact-audit.md#local-gradle-framework-extension-13-november-2026)
also passed locally against public 0.5.0 with Gradle Spock and TestNG: 28 offline runs, eight
equivalence comparisons, 24 rejected evidence mutations and zero measured outbound attempts.
Its working-tree tooling hashes and raw-evidence hashes are retained separately from the hosted
Jupiter-only baseline above. A hosted run of the expanded scope remains the next confirmation;
real-suite benchmarking stays deferred until dev is ready.

## Reference snapshot

The user identified the reviewed version as the public GitHub state visible on 12 November 2026.
GitHub's read-only repository/commit/tag APIs established this reference:

| Item | Verified value |
| --- | --- |
| Repository / default branch | `sjacek/shardpilot` / `main`. |
| Public commit | [`58daef5436a01295ce46feea56aa307c41bbd0a0`](https://github.com/sjacek/shardpilot/commit/58daef5436a01295ce46feea56aa307c41bbd0a0), merged on 5 November 2026. |
| Stable tag | Annotated `v0.4.0`; tag object `cfc3fe141cdc21b484ed56d01a841f96427b1d25` resolves to the same public commit. |
| Committed source tree | `2ee53fd6b31f1c16b9ba2b0c4ff421ed05cee607`. |
| Local base | `24615bd62a7b9e960c86e5ed67281d3445fcb7c4`, on `release/0.4.0`; its committed tree is identical to the public reference tree despite the different commit identity. |
| Supplied PDF fingerprint | SHA-256 `de9fcf5594af99d13286ee5ed2dfb3dfddb2c0554f52188b690fc08ebbbc798d`. The privately supplied PDF is not copied into this repository. |

The PDF itself does not pin a commit; the reference above makes this follow-up reproducible.
It does not claim which individual files the original reviewer examined. Existing unrelated
staged/unstaged changes are outside this reference and were not reset or included in its tree identity.
The policy and follow-up documents are new working-tree changes, not controls present in the
original public snapshot.

Useful local identity checks, when the reference tag is available:

```shell
git rev-parse HEAD
git rev-parse 'HEAD^{tree}'
git show -s --format='%H %T %s' 'v0.4.0^{}'
```

## Initial classification of the report's findings

"Present" below means there is specific repository or historical CI evidence. It does not mean
that every attack scenario or remote setting has been verified.

| Finding / recommendation | Reference evidence | Follow-up / remaining work |
| --- | --- | --- |
| Formal private reporting policy is missing. | No `SECURITY.md` exists in the reference tree; the public security page reported no policy. | Policy and maintainer instructions are prepared in this change. The maintainer must separately verify/enable GitHub Private Vulnerability Reporting. |
| Distribution and release checks are visible. | The reference has wrapper checksums, a signed Maven release profile, release-tag validation and successful publication workflow records. | Already partly implemented. Re-download and verify the actual published artifact cohort separately; workflow success is not a fresh cryptographic verification of registry bytes. |
| Release state needs a precise documentation baseline. | Public `main` and `v0.4.0` resolve to the same commit, although the reference README/index still use release-preparation wording. | Clarified the current tag and checkout-evaluation wording in this change; historical release notes retain their preparation procedures. |
| Compatibility CI is positive. | The reference-commit run has 12 successful jobs: eight Gradle/JDK cells, three Maven/JDK cells and one upload-disabled signed Maven bundle check. | Reuse this evidence with its revision/date; it is historical project CI, not a new independent audit or a matrix rerun on 12 November. |
| Selection correctness needs an explicit boundary. | Existing manifests and core tests check class ownership, duplicates and cohort evidence. Documentation and HTML already distinguish class selection from test execution. | Preserve those gates; add reproducible baseline-versus-shards execution comparisons, including skips and invocations. Do not claim every method ran merely because manifests match. |
| Metadata/report processing needs scrutiny. | The XML importer disables DTD/external-entity processing; YAML parsing rejects duplicate keys/collection aliases; HTML escapes artifact-derived text. Existing tests cover specific failures. | Controls are present and the core suite was rerun below. This does not establish exhaustive malicious-input or denial-of-service resistance. |
| Build plugins can reach CI data/secrets. | Adapters run inside build-tool processes. Workflows separate compatibility from publishing secrets and define read-only repository permissions. | Documented in the trust-boundary guide. Actual runner isolation, environment protection, tag rules and account settings remain separate checks. |
| SBOM and dependency vulnerability analysis are needed. | No checked-in SBOM or dedicated SCA/CVE workflow was found in the reference tree. Gradle and Maven distributions have different dependency boundaries. | Open. Generate per-distribution resolved inventories and scan runtime plus producer dependencies with explicit scope and triage. No claim of zero CVEs is made. |
| CI supply-chain hardening needs evidence. | Actions use moving major-version references; wrapper distributions have fixed checksums. | Open. Review/pin Actions to immutable SHAs and define dependency-verification/update policy, retaining compatibility and publication regression gates. |
| Absence of telemetry needs independent confirmation. | Documentation declares no telemetry/coordinator/remote history fetching. Limited first-party source inspection is not a dynamic observation. | Open. Run distributed artifacts under a documented network policy after separately warming dependencies; retain network evidence. |
| Real performance improvement needs measurement. | Documentation explains duration balancing and startup/capacity limits. The supplied chart is illustrative, not a measured ShardPilot benchmark. | Open. Repeat equivalent full-suite and 2/4-shard runs on the same revision/resources; separate queue, warm-up, test and pipeline times and retain raw evidence. |
| Independent security assurance is absent from this review. | A public project, signatures, green CI and a selected AI assessment are different kinds of evidence. | Do not market this follow-up as an independent audit. Seek external review after reproducible evidence is ready. |

Star/fork counts are not used as a security acceptance criterion. Applicability follows the JVM
build/test ecosystem, not a desktop-versus-server distinction: a JVM desktop project can also
have a Gradle/Maven test suite suitable for sharding.

## Evidence inspected

- [Reference compatibility workflow](https://github.com/sjacek/shardpilot/blob/58daef5436a01295ce46feea56aa307c41bbd0a0/.github/workflows/compatibility.yml)
  and [successful reference run](https://github.com/sjacek/shardpilot/actions/runs/42054681889).
- [Reference publication workflow](https://github.com/sjacek/shardpilot/blob/58daef5436a01295ce46feea56aa307c41bbd0a0/.github/workflows/publish.yml),
  [Gradle publication run](https://github.com/sjacek/shardpilot/actions/runs/42058781494) and
  [Maven publication run](https://github.com/sjacek/shardpilot/actions/runs/42071602818), all for the reference commit.
- [Reference XML importer](https://github.com/sjacek/shardpilot/blob/58daef5436a01295ce46feea56aa307c41bbd0a0/shardpilot-core/src/main/java/io/github/sjacek/shardpilot/JUnitXmlTimings.java),
  [YAML parser](https://github.com/sjacek/shardpilot/blob/58daef5436a01295ce46feea56aa307c41bbd0a0/shardpilot-core/src/main/java/io/github/sjacek/shardpilot/ClassManifest.java) and
  [HTML renderer](https://github.com/sjacek/shardpilot/blob/58daef5436a01295ce46feea56aa307c41bbd0a0/shardpilot-core/src/main/java/io/github/sjacek/shardpilot/ShardCoverageHtml.java),
  with their corresponding core tests.
- Local wrapper configurations, Gradle/Maven dependency declarations, signed-bundle verification
  utility and release/selection documentation from the equivalent committed tree.

The repository setting for private vulnerability reporting could not be read with the available
GitHub connector. Its enabled state, protected-environment reviewers and tag rules were not
established. No repository settings were changed, no workflow was dispatched and no version
was published. Published JARs were not downloaded or dynamically monitored in this stage.

## Local verification for this follow-up

On Windows, using Eclipse Temurin 25.0.5 and the Gradle 9.8.2 Wrapper:

```shell
./gradlew :shardpilot-core:test --rerun-tasks --console=plain
```

Result on 12 November 2026: **165 core tests passed, zero failures/errors/skips** across ten
test classes. This includes 24 XML timing tests, 13 YAML manifest tests, nine HTML report tests
and class-selection/coverage/history cases. Tests exercise the equivalent core sources; no
runtime implementation was changed for this follow-up. This command does not run Gradle
TestKit, Maven Invoker, the complete compatibility matrix, an SCA scanner or a network audit.

The subsequent `./gradlew check assemble --console=plain` also completed successfully. Unchanged
compilation/test tasks, including the Gradle adapter suite, were `UP-TO-DATE`; publication metadata
tasks executed. This is not a fresh adapter functional-test run. A local documentation check
validated UTF-8, 126 relative file-link targets in the seven changed Markdown documents, reference
tree/tag identities and the policy's private-reporting URL. It did not verify external website
availability or enable repository settings.

## Initial stages and acceptance criteria (historical)

1. **Operational private reporting:** review the policy, enable/verify GitHub's private reporting
   setting and confirm that a signed-in reporter can reach the form without submitting a real report.
2. **Supply-chain inventory and checks:** produce separate SBOMs for Gradle and Maven runtime
   distributions; distinguish provided/test/producer dependencies; record scanner/database versions
   and findings/triage. Review immutable Actions references and artifact provenance/checksums/signatures.
3. **Execution equivalence:** compare identities, multiplicity, statuses and skips from a deterministic
   native-runner baseline with the union of shards. Include JUnit, Spock and TestNG where the adapter
   actually supports them; document unsupported/dynamic identity cases instead of assuming equivalence.
4. **Isolated artifact execution:** document the sandbox and permitted paths/destinations; record
   outgoing attempts after dependency warm-up with no production secrets. Assess the actual published
   plugin artifacts and distinguish build-tool/test traffic from plugin behavior.
5. **Reproducible performance:** use a real JVM suite such as `tichodroma-svc`; repeat full-suite,
   two-shard and four-shard runs on equivalent resources, with separate cold/warm-cache cohorts.
   Compare total CI elapsed time, queue time and runner consumption, not just recorded planner weights.
6. **Publish bounded evidence:** retain commands, commit/artifact identities, environment and raw
   results with their limitations. Recheck the relevant matrix before any implementation/release change;
   an external review remains a separate activity.

At the initial follow-up, stages 2-6 remained planned work, not completed checks. The policy follow-up established
trust-boundary documentation and reference evidence without changing runtime code or CI behavior.

## Subsequent build-tool update

After the initial follow-up above, the maintainer requested a Gradle upgrade on the same date.
The working tree now separately updates the build Wrapper and newest consumer CI targets to
[Gradle 9.9.1](testing.md#gradle-991-wrapper-upgrade). Those changes and their verification are
not part of the original `58daef5` snapshot or the initial Gradle 9.8.2 checks recorded above.
Do not attribute the new Wrapper bytes or matrix to the already published reference artifacts.

## Subsequent runtime SBOM and SCA implementation

The [runtime dependency workflow](dependency-security.md) implements the runtime-distribution
part of stage 2: separate native Gradle/Maven inventories, candidate JAR/class/descriptor checks,
and pinned Grype scans with versioned DB evidence and a blocking severity policy. It does not
retroactively audit `58daef5` or registry artifacts, and does not complete producer/provided/test
inventories, the broader immutable-Actions/dependency-verification policy, or stages 3-6.

## Subsequent dependency integrity implementation

[Build dependency verification](dependency-verification.md) now pins repository-owned workflow
Actions to reviewed commit SHAs and adds producer/TestKit/Maven integrity baselines and CI guards.
This is a distinct control from runtime SCA: it binds resolved bytes, not advisory coverage or
publisher identity. Published-artifact verification, third-party action/toolchain download behavior,
execution equivalence, isolated execution and reproducible performance remain separate work.

## Subsequent native execution-equivalence regressions

[Native execution equivalence](execution-equivalence.md) now supplies deterministic no-plugin
references and two/four-node execution comparisons for Gradle Jupiter, Spock and TestNG, plus
Maven Jupiter through Surefire and Failsafe. It compares native identities, exact occurrence counts,
outcomes and skips independently of class manifests, retaining original events and comparison JSON.
Negative oracle tests reject lost/duplicated runs and swapped outcomes even when aggregate counts match.

This addresses a bounded fixture-based part of stage 3. It does not establish equivalence for all
consumer suites, retries or dynamic identities; isolated published-artifact execution, broader
network observation and real-suite performance measurements remain separate work.

## Subsequent public 0.4.0 artifact and network observation

The [published-artifact audit](published-artifact-audit.md#local-result-12-november-2026) now verifies
the actual 0.4.0 registry cohort, Central checksums/nine artifact signatures, the signed tag and
tag-matched Java source JARs. Portal module hashes and marker wiring are checked separately;
the absence of Portal detached signatures/sidecar SHA-256/SHA-512 is recorded explicitly.

Fourteen credential-free offline runs in network-none Linux containers exercise an unapplied-plugin
reference plus two/four-node Gradle Jupiter and Maven Surefire/Failsafe cohorts. Original native XML,
engine identities/outcomes and syscall traces were re-read independently. The four unions match
their references; no non-loopback IP/DNS attempt was observed in the measured consumers, while a
deliberate blocked connection was captured by the same tracer. Nine mutated evidence copies were
rejected and the audit guard suite passed seventeen unit cases.

This supplies bounded maintainer evidence for stage 4 and the registry-byte part of stage 2 for
0.4.0; it is not an independent audit, complete telemetry proof, reproducible binary-build proof
or coverage of every registry version/consumer/feature. Real-suite performance measurements,
broader producer/provided/test vulnerability inventories and operational private-reporting setup
verification remain separate work.

## Subsequent producer, test and provided SCA coverage

The [dependency-security workflow](dependency-security.md) now retains separate runtime, build,
test and provided CycloneDX/Grype reports for each adapter. Native buildscript/plugin resolution,
effective Maven provided roots and their transitives, test/fixture classpaths and the selected
Surefire provider supplement the runtime boundary checks. Every scope must validate against the
same candidate/commit and scanner/database policy. Findings and process failures are collected
independently before the distribution-wide gate fails; partial evidence cannot become a pass.

Local scans on 13 November 2026 exposed high/critical producer dependencies previously outside
the runtime inventories. Runtime remained free of reported matches, while the expanded gate
blocked the current tooling/API dependency set. See the scope table and limitations in the
dependency-security guide: these findings need triage/remediation, including build-only plugin
realms, and are not proof of exploitation in the distributed ShardPilot runtime. Generic Gradle
SDK file identities preserve exact bytes but do not guarantee advisory coverage of bundled code.
At this stage, the expanded hosted workflow still needed verification after a push. Real-suite performance
measurement remains deferred, and operational private-reporting setup remains a separate check.

## Producer remediation and private-reporting setup

The [13 November remediation follow-up](dependency-remediation-2026-11-13.md) records scoped
producer dependency updates, native build/signature checks and thirteen SDK libraries identified
by exact reviewed Maven artifact hashes. The GitHub private-reporting setting was enabled and
confirmed through the repository API. This is an operational setting check, not a claim that a
report was submitted from another user's account.

The earlier hosted `bb712b0` run stopped in cache warmup on a missing local-candidate checksum,
before SCA or matrix execution. The helper then added a five-file invocation-bound candidate
baseline to that offline-resolution step. At that stage, the all-realms Maven gate still blocked
on Site/Jetty. The later explicit producer tooling boundary and green hosted confirmation are
recorded in the [current status](#current-status-19-november-2026) above. Findings remain visible,
the blocking threshold is unchanged, and real-suite performance measurement remains deferred.
