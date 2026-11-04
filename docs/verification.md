# Verification record — milestone 3, 2026-11-04

## Milestone-3 local macOS verification — 2026-11-04

After the original Milestone-3 source ZIP was delivered, the user executed the following on a Mac. These are user-provided actual Terminal results, distinct from the earlier delivery-environment checks.

| Check | Recorded local result |
| --- | --- |
| Separate review project: `mvn -B clean verify` | **BUILD SUCCESS**; 12 application Java files and 9 test Java files compiled; 132 tests, 0 failures, 0 errors, 0 skipped; packaged JAR built. |
| Original Git repository after integration: `mvn -B clean verify` | **BUILD SUCCESS**; 132 tests, 0 failures, 0 errors, 0 skipped; packaged JAR built. |
| Original six milestone-2 test suites | All 91 tests retained and passed. |
| `WatchlistReaderTest` | 20 tests passed. |
| `WatchlistCliTest` | 21 tests passed. |
| Synthetic watchlist baseline save, separate review project | CLI reported 3 permits, 5 impact rows, 4 matching impacts and a validated baseline saved. |
| Synthetic watchlist-only comparison, separate review project | Permits: NEW=0, REMOVED=0, CHANGED=1, UNCHANGED=1. Impacts: NEW=1, REMOVED=1, CHANGED=0, UNCHANGED=3. No candidate snapshot requested. |
| Synthetic watchlist plus explicit `--street "Nouvelle"`, with comparison and candidate save | Permits: NEW=1, REMOVED=0, CHANGED=1, UNCHANGED=1. Impacts: NEW=2, REMOVED=1, CHANGED=0, UNCHANGED=3. CLI reported candidate saved separately and baseline unmodified. |

Maven Shade issued warnings about overlapping license, manifest and module-info resources, but the builds succeeded. The three synthetic CLI commands were demonstrated in the separate Milestone-3 review folder, **not rerun manually in the original repository**. The original repository was verified there by its clean Maven build and 132 tests.

**Verification limits:** The manual demonstration did not perform an independent before/after byte comparison of the baseline ZIP. The preservation, alias and rejection behaviors are tested in the JUnit suites, but no test result proves correctness on every filesystem or under concurrent access. None of this establishes cross-day City permit-ID stability, live retrieval or actual street activity. `mvn -B -o test` is documented as an option but was not part of the reported local verification.

## Original Milestone-3 AI delivery environment (before local execution)

| Check | Original delivery result |
| --- | --- |
| Maven / `javac` availability | Neither executable was available there. Java runtime was available. No installation was retried. |
| Production/test compilation and Maven build | **NOT RUN in that environment**; no executable JAR was shipped in the source ZIP. |
| JUnit suites | **NOT RUN in that environment**; later all 132 tests passed locally on macOS. |
| Packaged watchlist CLI demonstrations | **NOT RUN in that environment**; later all three synthetic demonstrations ran locally on macOS. |
| Runtime preservation and alias-protection tests | **NOT RUN in that environment**; later the full local JUnit suite passed. Manual byte comparison was not performed. |

### Checks actually performed for milestone 3

- Inspected the attached source, actual parser, filters, comparison formatter, test helpers, fixtures, POM and documentation before editing.
- Inspected the original ZIP's CRCs and extracted a clean source tree, excluding Git/build/editor metadata and generated snapshots.
- Read only the root project's six Surefire XML reports for the historical milestone-2 totals below. Duplicate reports in generated folders were not counted.
- Python inspection confirmed that `examples/watchlist.txt` is UTF-8 and contains the two documented synthetic searches. Both baseline and candidate fixture pairs have four matching impacts for those searches. Adding `Nouvelle` gives five candidate matches and four baseline matches.
- Independent Python assertions on fixture contents confirmed the documented expected counts: watchlist comparison permits 0/0/1/1 and impacts 1/1/0/3; combined comparison permits 1/0/1/1 and impacts 2/1/0/3, in NEW/REMOVED/CHANGED/UNCHANGED order. This did not execute the Java comparator or watchlist reader.
- Byte comparisons confirmed that all 32 existing test/fixture files, all original City-data files and the eight import/comparison/snapshot model classes remain unchanged from the attachment.
- Parsed the POM as XML, checked Java/document/example UTF-8 encoding and local Markdown link targets. Reviewed the source changes manually.

These Python checks, manual review and archive integrity checks did **not** replace compilation or JUnit in the original delivery environment. The separate macOS runs subsequently compiled the project and passed all 132 JUnit tests, as recorded above.

### Test coverage and platform-specific conditions

Two new suites, `WatchlistReaderTest` and `WatchlistCliTest`, ran **41 test cases**, including parameterized cases. They specify strict UTF-8/64-KiB behavior, comments/whitespace/inline hashes, invalid terms and line references, CLI combination/equivalence, early rejection, snapshot guards and unchanged watchlist/baseline bytes. All six original suites are retained unchanged.

The unreadable-file test requires POSIX permissions and a user for whom a mode-000 file is actually unreadable. It explicitly reports a skip reason if the host lacks POSIX permissions or the user bypasses them. Symbolic-link and hard-link tests report a reason if the host cannot create the required link. The original milestone-2 symbolic-link test is retained. No test is disabled to make a build appear successful; inspect and report any platform-specific skip in your actual local run.

From the directory containing `pom.xml`, with JDK 17+ and Maven 3.6.3+:

```sh
java -version
javac -version
mvn -version
mvn -B clean verify
```

Once dependencies/plugins are cached, test without network access:

```sh
mvn -B -o test
```

Read the newly generated `target/surefire-reports/` to reproduce the test counts. The three milestone-3 watchlist CLI commands in the README were executed locally on 2026-11-04, with actual results recorded above. No automatic download, source-ID stability or real-world change claim is made.

## Historical milestone-2 local verification — 2026-11-04

Preserved from the user's attached README and stated verification:

- `mvn -B verify` succeeded in the separately extracted milestone-2 project.
- After the updated source/tests/docs/POM were copied into the original repository, `mvn -B clean verify` succeeded there.
- All **91 tests passed**, with **0 failures, 0 errors and 0 skipped**.
- Packaged JAR help, synthetic baseline creation and a read-only synthetic comparison ran successfully in the separately extracted milestone-2 project.
- That comparison produced permits NEW=1 / REMOVED=1 / CHANGED=1 / UNCHANGED=1 and impacts NEW=2 / REMOVED=2 / CHANGED=0 / UNCHANGED=3. The optional comparison-and-save variant was not part of that recorded manual demonstration.

The attached root `streetwatch-montreal/target/surefire-reports/TEST-*.xml` files corroborate the historical test totals:

| Suite | Tests | Failures | Errors | Skipped |
| --- | ---: | ---: | ---: | ---: |
| ComparisonCliTest | 11 | 0 | 0 | 0 |
| SnapshotLoaderTest | 17 | 0 | 0 | 0 |
| MainTest | 9 | 0 | 0 | 0 |
| ComparisonTest | 26 | 0 | 0 | 0 |
| SnapshotStoreTest | 6 | 0 | 0 | 0 |
| CsvImporterTest | 22 | 0 | 0 | 0 |
| Total | **91** | **0** | **0** | **0** |

These reports record macOS execution. Reading them is not rerunning the tests. The output ZIP omits `target` as requested; this summary preserves the historical evidence without shipping stale build output. The recorded build/CLI actions are user-provided historical results, not milestone-3 executions by this environment.

## Earlier delivery-environment record

The following earlier record is retained, with headings nested for readability. It predates the successful milestone-2 macOS verification above. Its NOT RUN statements describe those earlier delivery environments and do not negate the subsequent local results.

## Verification record — milestone 2, 2026-11-03

### Java execution status

| Check | Result |
| --- | --- |
| Java runtime | Available: OpenJDK 17.0.20 at `/usr/bin/java`. A runtime alone is insufficient to build. |
| Java compiler (`javac`) | Unavailable. |
| Maven (`mvn`) | Unavailable. |
| Production/test compilation | **NOT RUN**. |
| Maven build / executable JAR packaging | **NOT RUN**. No prebuilt JAR is supplied. |
| JUnit | **NOT RUN**. 63 test methods are present across six suites, including parameterized cases. There is no passing test count or Surefire report. |
| Java CLI walkthrough | **NOT RUN**. README output is explicitly expected output, not an execution transcript. |
| Java snapshot atomic replacement | **NOT RUN**. Failure-preservation behavior is specified by tests and implementation, not proven by an executed Java test here. |
| Java baseline loading / comparison / overwrite protection | **NOT RUN**. Added tests specify the expected behavior; they have not executed here. |
| Live City CSV download | **UNVERIFIED**; direct access was blocked with HTTP 403 in this environment. Local originals supplied by the user were used instead. |

During milestone 1 on 2026-11-02, one bounded package-installation attempt failed with environment permission errors (`setgroups: Operation not permitted`, `seteuid: Invalid argument` and an apt transport failure). The milestone-2 executable-path check still found neither Maven nor `javac`; no installations were retried. Java dependency resolution and plugin compatibility therefore also remain unexecuted checks.

### Milestone-2 checks actually executed

- Retrieved the current saved milestone-1 archive and compared all 40 files against the working project before editing: identical.
- Python CSV inspection confirmed the four new comparison files retain the verified complete headers, each side has three permits/five impacts, and every impact joins to a permit.
- Independent Python content assertions confirmed the intended synthetic differences: one new, one removed, one changed and one unchanged permit; all six specified fields differ on `permit-A`. Exact eight-field observation counts are two new, two removed and three equal observations.
- Python ZIP inspection checked both frozen synthetic archives' CRCs, entries and CSV SHA-256 metadata. One has the supported v1 format; the other deliberately uses incompatible v999. These ZIPs were authored with Python and are explicitly not claims of Java save execution.
- Compared the edited tree against the saved milestone-1 archive: original City CSVs, all 18 existing CSV fixtures, and the three original test suites remained byte-identical. The original validation/report models and parser changes were reviewed manually.
- Parsed the updated POM as XML, decoded Java sources as UTF-8, and checked that local Markdown file links resolve.

These checks inspect fixture content and project files. They do not run the Java comparator or establish that its tests pass. No Java compiler or test results are available. The new suites are `SnapshotLoaderTest`, `ComparisonTest` and `ComparisonCliTest`; the symbolic-link case may be skipped when the local host cannot create symlinks.

### Earlier milestone-1 checks actually executed (2026-11-02)

Python standard-library inspection completed successfully for:

- Strict UTF-8 decoding of both original CSVs; comma/quote parsing including embedded newlines; header widths and data-record counts.
- Exact row duplicates, required-field blanks, date formats, interval ordering, join-key uniqueness, unmatched references and one-to-many counts. The detailed measurements are in `observed-snapshot-profile.json` and `data-contract.md`.
- Byte-for-byte comparison of both packaged original CSV copies with the uploads and verification of their SHA-256 hashes.
- Synthetic fixture contents: two base permits / four impacts, three impacts for `permit-A`, repeated street with different segments, quoted commas, escaped quotes, embedded newline, accents and blank optional fields. Independent inspection found the expected one Église/Ville-Marie match.
- Duplicate/unmatched fixture row counts and intentional short-row/malformed-quote/invalid-UTF-8 conditions. The invalid byte and unclosed quote were confirmed to fail decoding/parsing; they are deliberate test inputs.
- Well-formed `pom.xml` as XML and UTF-8 decoding of every Java, Markdown, XML and JSON project file.

These are **data/content checks**, not substitutes for compiling Java, running Apache Commons CSV or executing JUnit. Source review was manual. No throughput, memory benchmark, hiring outcome, live freshness or historical-change claim is made.

### Verification on your machine

With JDK 17+ and Maven 3.6.3+ installed, from the project directory:

```sh
java -version
javac -version
mvn -version
mvn -B verify
```

This should compile both source sets, run all JUnit cases and create `target/streetwatch.jar`. Read `target/surefire-reports/` for the actual test results. After dependencies and plugins have been cached, verify the tests without network access:

```sh
mvn -B -o test
```

Run the labelled synthetic and original-data examples in the README. The preservation tests save a valid baseline first, attempt an invalid import or simulate promotion failure, and compare the saved bytes exactly. Atomic moves must be supported by your chosen local filesystem; there is no non-atomic fallback. Running on an unsupported filesystem can legitimately make snapshot tests/save commands fail and requires choosing an appropriate destination, not weakening validation.

Source-ID stability, impact identity and resource synchronization require evidence from future snapshots. This milestone makes no such claims.
