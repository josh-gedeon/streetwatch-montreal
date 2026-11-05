# StreetWatch Montréal — milestone 3

A Java command-line application for importing Montréal's announced roadwork CSV pair, validating it, joining street impacts to permits, and reporting streets of interest. Milestone 2 added an explicit, local comparison against a saved baseline ZIP. Milestone 3 adds reusable street searches in a local UTF-8 watchlist file.

It compares supplied observations. It does not automatically track live changes or establish what happened on the street.

## Real-world dataset verification

On November 5, 2026, the existing executable was verified against two real Montréal roadwork dataset observations with zero validation warnings or errors. An independent audit agreed with the application, and all 1,376 shared permit IDs retained the same permit number. The original observation's retrieval time remains unknown, and dataset differences do not establish actual construction events or permanent ID stability. This later external-download investigation supplements the historical verification records below; downloading remains outside the application. See the [technical summary](docs/real-data-verification.md) for dataset counts, comparison results, methodology and limitations.

## Verification status

### Milestone 3 local macOS verification — 2026-11-04

**BUILD SUCCESS: `mvn -B clean verify` completed in both the separate milestone-3 review folder and the original Git repository after integration.** The local Maven output recorded **132 tests, 0 failures, 0 errors, 0 skipped**: 91 retained milestone-2 tests and 41 new watchlist tests (20 in `WatchlistReaderTest` and 21 in `WatchlistCliTest`). The executable JAR was packaged successfully. Maven Shade reported overlapping resource/manifest warnings, not failed tests.

The following **three synthetic CLI demonstrations were executed in the separate milestone-3 review folder**, using `target/streetwatch.jar`:

1. Watchlist-only baseline creation reported 3 permits, 5 impact rows and **4 matching impacts**, and reported the validated baseline saved at `snapshots/milestone-3-demo/baseline.zip`.
2. Watchlist-only comparison reported permits **NEW=0, REMOVED=0, CHANGED=1, UNCHANGED=1** and impacts **NEW=1, REMOVED=1, CHANGED=0, UNCHANGED=3**. The command did not request a candidate snapshot.
3. Comparison using the watchlist plus `--street "Nouvelle"` reported permits **NEW=1, REMOVED=0, CHANGED=1, UNCHANGED=1** and impacts **NEW=2, REMOVED=1, CHANGED=0, UNCHANGED=3**. The CLI reported that it saved the candidate separately without modifying the comparison baseline.

The CLI output is evidence of those executions. The baseline ZIP's before-and-after bytes were **not independently compared during the manual demonstrations**. Preservation and alias scenarios have automated tests, but not every filesystem or race condition is verified. These synthetic inputs are not real historical Montréal changes.

### Milestone 3 original AI delivery environment

**Java compilation, Maven, JUnit and packaged CLI execution were NOT RUN in the original Milestone-3 delivery environment**, where Maven and `javac` were unavailable. Its Python fixture and ZIP checks were not Java verification. No installation was retried and no dependency was added. The successful local macOS checks above happened after delivery. See [verification.md](docs/verification.md) for the separated records.

### Historical milestone 2 local verification — 2026-11-04

Milestone 2 was built and tested locally on macOS:

- `mvn -B verify` completed successfully in the separately extracted milestone 2 project.
- After copying the updated source, tests, documentation and build configuration into the original Git repository, `mvn -B clean verify` also completed with BUILD SUCCESS.
- All 91 tests passed: 0 failures, 0 errors and 0 skipped.
- The packaged JAR displayed its help successfully.
- Synthetic baseline creation succeeded.
- A read-only synthetic comparison produced the documented expected counts:

```text
Matching permits: NEW=1 | REMOVED=1 | CHANGED=1 | UNCHANGED=1
Matching impact observations: NEW=2 | REMOVED=2 | CHANGED=0 | UNCHANGED=3
Matching changes found between the supplied baseline and candidate.
```

The packaged CLI demonstrations were run in the separately extracted milestone 2 project before its source files were copied into the original repository. The original repository then passed a clean build and all 91 tests.

These checks verify the local build, existing automated tests and demonstrated CLI workflow. They do not establish identifier stability across real City snapshots, prove all possible cases correct, or demonstrate that dataset differences correspond to real-world roadwork events.

### Original delivery environment

Compilation, Maven build, JUnit tests and Java CLI execution were not run in the original delivery environment because Maven and `javac` were unavailable. The earlier milestone-1 installation attempt failed; milestone 2 did not retry installations.

The original archive contained source code, not a locally verified executable. The successful macOS checks above were performed after delivery. The original delivery-environment verification record is in [verification.md](docs/verification.md); the local results above are a separate record.

## Set up, build and test

Install a JDK 17 or newer, including `javac`, and Maven 3.6.3 or newer. Open a terminal in the directory containing `pom.xml`:

```sh
java -version
javac -version
mvn -version
mvn -B clean verify
```

`clean` removes previous build output. `verify` compiles production and test code, runs JUnit and packages the executable `target/streetwatch.jar`.

Dependencies and Maven plugins need internet access on the first build. The application and tests make no network requests. Once the required dependencies and plugins are cached:

```sh
mvn -B -o test
```

An empty or incomplete cache will make offline Maven fail before it can run the tests. JUnit reports are written to `target/surefire-reports/`. No Maven wrapper is included.

Java 17 records keep the models small. Apache Commons CSV 1.14.1 is the sole direct runtime dependency; its normal transitive dependencies are included by Maven. JUnit Jupiter 5.12.2 is test-only. The Shade plugin packages an executable JAR. No web framework or database is required.

## Run with the supplied original snapshot

The two original uploads are included unchanged under `data/observed-2026-11-02/`. That date is the inspection date, not a verified retrieval or publication date.

```sh
java -jar target/streetwatch.jar \
  --permits data/observed-2026-11-02/entraves-travaux-en-cours.csv \
  --impacts data/observed-2026-11-02/impacts-entraves-travaux-en-cours.csv \
  --street "Sainte-Catherine" \
  --borough "Ville-Marie" \
  --label "Original user-supplied Montréal snapshot"
```

Add `--snapshot snapshots/baseline.zip` to save the entire validated pair, regardless of the report filter. Omit it for a read-only import/report. The command refuses to use an input CSV as the snapshot destination.

Without `--compare`, baseline-only behavior is preserved: no historical comparison is performed. To compare, supply a previously saved StreetWatch archive with `--compare FILE.zip`. If also saving a candidate, choose a distinct `--snapshot` path; the comparison baseline is always read-only.

Display command help:

```sh
java -jar target/streetwatch.jar --help
```

| Option | Meaning |
| --- | --- |
| `--permits FILE`, `--impacts FILE` | Required local UTF-8 CSV files. Maximum 20 MiB per file. |
| `--street TEXT` | Substring of the affected street's `name`, ignoring case/accents. Repeat for OR matching. Supply `--street`, `--watchlist`, or both. Intersection names are not searched. |
| `--watchlist FILE` | One UTF-8 text file, at most 64 KiB, with one street search per line. Read and validate it before importing CSVs. Its searches combine with every `--street` using OR. |
| `--borough NAME` | Optional exact borough name after case/accent, whitespace and dash normalization. No borough aliases are inferred. |
| `--snapshot FILE.zip` | Optional complete baseline save after validation. |
| `--compare FILE.zip` | Optional read-only StreetWatch baseline-v1 archive; load/validate it and compare the candidate. Must differ from the snapshot destination, including existing file aliases. |
| `--retrieved-at DATE_TIME` | Optional known retrieval time with offset, e.g. `2026-11-02T14:30:00Z`. User-supplied, never inferred from file modification time or `load_date`. |
| `--label TEXT` | Describe input provenance; use a clearly synthetic label for fixtures. |

Street searches can persist in the text file you supply with `--watchlist`. The application reads it only when a command runs and never edits it. It starts no background monitoring. `--permits` and `--impacts` remain required, and commands using only `--street` still work.

Street filtering tolerates accents, case, extra whitespace and common dash variants. It does not equate arbitrary abbreviations, apostrophe variants or nicknames. Matching does not modify source identifiers.

Displayed announced intervals use `America/Toronto` in the baseline report. Comparison field differences may display UTC instants with a `Z` suffix. The source `load_date` is displayed separately and is not treated as proof of when work changed.

Exit codes:

| Code | Meaning |
| --- | --- |
| `0` | Success, including changes found or zero matches. |
| `2` | Invalid command or watchlist argument, read or content error. |
| `3` | Rejected candidate or invalid, missing or incompatible baseline. |
| `4` | Snapshot save failure. |

Diagnostics go to stderr and the report goes to stdout. CSV record numbers count data records, excluding the header; quoted embedded newlines do not increment the record count. Record zero means a file/header problem.

## Watchlists: format and behavior

An example is provided in `examples/watchlist.txt`:

```text
# SYNTHETIC DEMO: searches from the supplied comparison fixtures
Sainte-Catherine
rue de l'Église
```

- Use one literal street search per line. Empty/whitespace-only lines and lines whose first non-whitespace character is `#` are ignored.
- Surrounding whitespace, including Unicode spaces, is removed. Spelling, interior spaces/tabs and duplicate terms are preserved. An inline `#` stays part of the search: `Sainte-Catherine # east` searches that entire text.
- LF, CRLF and CR line endings are accepted, with or without a final newline. One leading UTF-8 BOM is accepted as an encoding signature.
- The whole file, including comments, newlines and any BOM, must be at most **65,536 bytes (64 KiB)** and valid UTF-8. It must supply at least one term whose existing `Report.normalize` result is not blank. For example, a term consisting only of a combining accent is rejected. After trimming, embedded control characters are rejected except tabs used as spacing.
- Every malformed/unsearchable term rejects the entire file, even when other terms or explicit `--street` arguments are valid. Errors identify the file and, for bad terms, the one-based physical line. No CSV import or snapshot save follows a watchlist error.
- Only one `--watchlist` is accepted. Effective terms are explicit `--street` arguments in their CLI order, followed by watchlist terms in file order. All use **OR**. Both ordinary and comparison reports display the effective list.
- Keep only street searches in this file. Boroughs remain a single optional `--borough` argument; paths and other options stay on the command line. There is no credentials/configuration/command syntax: non-comment lines are literal search text and are never executed.

Snapshot output must not point to the watchlist, its normalized path, or an existing symbolic/hard-link alias. Existing CSV-input and comparison-baseline overwrite protections remain. Watchlists are not embedded in baseline ZIPs, and the ZIP format, duplicate policies and comparison identity rules are unchanged. The existing local-filesystem/single-writer assumptions still apply.

## Beginner watchlist demonstration — synthetic only

Build with `mvn -B clean verify` first. Run the commands below from the project directory. They read the supplied invented fixtures and write demonstration snapshots only under `snapshots/milestone-3-demo/`. None of the inputs or test fixtures is a snapshot destination. These three commands **were executed successfully on macOS on 2026-11-04 in the separate milestone-3 review folder**. The commands remain reproducible examples; the snapshots they create are synthetic.

Create a baseline using the watchlist:

```sh
java -jar target/streetwatch.jar \
  --permits src/test/resources/synthetic/comparison-baseline-permits.csv \
  --impacts src/test/resources/synthetic/comparison-baseline-impacts.csv \
  --watchlist examples/watchlist.txt \
  --label "SYNTHETIC WATCHLIST BASELINE" \
  --snapshot snapshots/milestone-3-demo/baseline.zip
```

Compare the candidate with that saved baseline, without saving anything:

```sh
java -jar target/streetwatch.jar \
  --permits src/test/resources/synthetic/comparison-candidate-permits.csv \
  --impacts src/test/resources/synthetic/comparison-candidate-impacts.csv \
  --watchlist examples/watchlist.txt \
  --label "SYNTHETIC WATCHLIST CANDIDATE" \
  --compare snapshots/milestone-3-demo/baseline.zip
```

Add one explicit street to the watchlist searches and save the candidate separately:

```sh
java -jar target/streetwatch.jar \
  --permits src/test/resources/synthetic/comparison-candidate-permits.csv \
  --impacts src/test/resources/synthetic/comparison-candidate-impacts.csv \
  --watchlist examples/watchlist.txt --street "Nouvelle" \
  --label "SYNTHETIC COMBINED SEARCHES" \
  --compare snapshots/milestone-3-demo/baseline.zip \
  --snapshot snapshots/milestone-3-demo/candidate.zip
```

Results **observed in the local macOS CLI output** on 2026-11-04:

| Command | Observed result |
| --- | --- |
| Create baseline with watchlist | 3 permits / 5 total impact rows imported, **4 matching impacts**. The complete validated pair is saved. |
| Compare with watchlist | Permits: NEW=0, REMOVED=0, CHANGED=1, UNCHANGED=1. Impacts: NEW=1, REMOVED=1, CHANGED=0, UNCHANGED=3. |
| Compare with watchlist plus `--street "Nouvelle"` | Permits: NEW=1, REMOVED=0, CHANGED=1, UNCHANGED=1. Impacts: NEW=2, REMOVED=1, CHANGED=0, UNCHANGED=3. |

To edit the watchlist, open `examples/watchlist.txt` in a text editor, change or add street searches, and save as UTF-8 plain text. On macOS you can run `open -e examples/watchlist.txt` to open it in TextEdit. Keep it in plain-text format and save with Command-S. Run a command again to use your edits. Do not put borough settings, paths, passwords or commands into this street-search file.

The path through the code is simple:

1. `WatchlistReader` reads the text file, validates it and returns a Java `List<String>` containing `Sainte-Catherine` and `rue de l'Église`.
2. `Main` combines that list with any `--street` terms. With `--street "Nouvelle"`, the effective list is `Nouvelle`, `Sainte-Catherine`, `rue de l'Église`.
3. The existing `Report.matches` normalizes searches and checks affected street names. A row matches if **any** term matches, subject to the optional borough filter.
4. The ordinary report displays matching rows, or the existing comparator applies those same filters to the two valid observations. It still reports dataset differences, not real-world roadwork events.

The two demonstration streets were checked against the actual synthetic CSVs. `rue Disparue` is outside this watchlist, so the filtered comparison does not report its removal. `Nouvelle` adds the candidate's `rue Nouvelle` observation when supplied explicitly.

## Compare two local observations

These fixtures are invented examples, not historical Montréal observations.

### 1. Create the “before” baseline

```sh
java -jar target/streetwatch.jar \
  --permits src/test/resources/synthetic/comparison-baseline-permits.csv \
  --impacts src/test/resources/synthetic/comparison-baseline-impacts.csv \
  --street "rue" \
  --label "SYNTHETIC BASELINE" \
  --snapshot snapshots/comparison-baseline.zip
```

This command was executed successfully during historical milestone-2 local verification. It reported:

```text
Validated baseline snapshot saved. Historical changes were not evaluated.
Permits: 3 | impact rows: 5 | matching impacts: 5
```

The snapshot contains the complete validated pair, not only entries matching `"rue"`.

### 2. Compare the “after” candidate

```sh
java -jar target/streetwatch.jar \
  --permits src/test/resources/synthetic/comparison-candidate-permits.csv \
  --impacts src/test/resources/synthetic/comparison-candidate-impacts.csv \
  --street "rue" \
  --label "SYNTHETIC CANDIDATE" \
  --compare snapshots/comparison-baseline.zip
```

This command was also executed successfully during historical milestone-2 local verification. Its output matched the counts specified by the tests:

```text
Matching permits: NEW=1 | REMOVED=1 | CHANGED=1 | UNCHANGED=1
Matching impact observations: NEW=2 | REMOVED=2 | CHANGED=0 | UNCHANGED=3
Matching changes found between the supplied baseline and candidate.
```

The demonstrated command did not request a candidate snapshot save.

To additionally save the candidate, add:

```sh
--snapshot snapshots/comparison-candidate.zip
```

Use a destination different from the comparison baseline. This optional combined comparison-and-save variant was not part of the recorded manual demonstration.

### Understanding the results

| Permit ID | Result |
| --- | --- |
| `0002` | Unchanged compared permit fields. |
| `permit-A` | Changed borough, announced start/end, status, reason and source load date. |
| `permit-new` | Present only in the candidate. |
| `permit-removed` | Present only in the baseline. |

The changed permit retains its exact ID. Each differing field is reported separately, but the permit is counted once.

One Église impact has a different road-impact field. It becomes a removed observation plus a new observation rather than being identified as an updated impact. Reordering equal observations only changes their displayed source references.

NEW and REMOVED describe presence in the supplied datasets, not real-world events.

### Filtering and matching rules

The street/borough filters are applied independently on both sides. An entry is relevant when it matches on either side, while existence/matching is checked against the complete validated datasets.

Thus a permit moving out of the selected borough remains `CHANGED`, rather than being falsely classified as absent. Counts are separate for permits and impact observations. Unchanged matching entries are included in counts and detail rows.

Exact impact matching uses the eight raw cell values corresponding to:

- `permitId`
- `sourceStreetId`
- `streetName`
- `fromStreet`
- `toStreet`
- `roadImpact`
- `sidewalkImpact`
- `bikePathImpact`

Duplicate observations retain their multiplicity. Existing display/search trimming is unchanged; separate raw values ensure whitespace differences cannot be hidden during comparison.

The current impact model has no additional compared semantic fields, so impact `CHANGED` is always zero. `sourceRecord` is only a reference, and unmodeled CSV columns remain outside comparison.

Missing, corrupt or incompatible baselines are rejected with exit 3, never interpreted as no changes. Neither a rejected baseline nor a rejected candidate can reach snapshot saving.

Snapshot format remains `streetwatch-baseline-v1`, compatible with milestone-1 archives. Full rules, validation limits and conservative choices are documented in [comparison.md](docs/comparison.md).

## Additional synthetic input-to-report walkthrough

These fixtures are invented examples using the verified column names. They are not historical City data.

```sh
java -jar target/streetwatch.jar \
  --permits src/test/resources/synthetic/permits.csv \
  --impacts src/test/resources/synthetic/impacts.csv \
  --street "eglise" --borough "Ville-Marie" \
  --label "SYNTHETIC DEMO" \
  --snapshot snapshots/demo-baseline.zip
```

The following outcomes are specified by the tests. This separate manual walkthrough was not executed in the recorded local CLI session:

- Two permits and four impacts are accepted. `permit-A` has three impacts; two are different segments on the same street. `0002` remains a string, including its leading zeroes.
- `eglise` matches `rue de l'Église` in Ville-Marie: one matching impact, permit number `SYN-001`, source data record 2.
- Blank segment endpoints display as `not supplied`. The quoted comma in `Trottoir, côté école` remains part of one field.
- The interval begins `2026-11-02T09:00:00-05:00`. Retrieval time is `unknown`; import time is recorded separately.
- The report explicitly says this is a baseline with no historical changes evaluated.

Expected report excerpts:

```text
Baseline only: historical changes are not evaluated.
Permits: 2 | impact rows: 4 | matching impacts: 1
- rue de l'Église | Ville-Marie
  Permit: SYN-001 [id=permit-A]
  Segment: not supplied -> not supplied
```

To exercise a rejected import after saving the valid demo, rerun that command with `--impacts src/test/resources/synthetic/impacts-unmatched.csv` and the same snapshot path.

Expected: exit 3, `UNMATCHED_REFERENCE` at impact data record 5, and byte-for-byte preservation of the previous ZIP. This behavior is asserted by the automated tests; this separate rejection command was not manually demonstrated in the recorded local session.

## Validation and duplicate policy

The implementation contract is detailed in [data-contract.md](docs/data-contract.md), including exact headers, source URLs, attribution and snapshot measurements.

| Situation | Policy |
| --- | --- |
| Missing required header/value, malformed record, wrong width, invalid UTF-8, invalid timestamp/interval or unmatched reference | Reject the whole candidate. Do not report partial data or save it. Other available rows can still produce diagnostics. |
| Exact duplicate permit row | Warn and retain one permit model. Equality compares all parsed cells, including unmodeled columns. Raw CSV bytes remain unchanged in the saved archive. |
| Same permit `id`, different row | Error; no row is treated as authoritative. |
| Same permit number, different request IDs | Warn and keep both. Permit number is not the join key. |
| Exact duplicate impact row | Warn and preserve both observations. There is no source impact ID proving they are one entity. |
| Several impacts with the same parent, street or segment | Preserve all; no stable impact identity is invented. |
| Permit without an impact | Accept. It cannot appear in a street-specific report. |
| Header-only resource | Reject conservatively; a genuinely empty feed would need explicit review before relaxing this rule. |
| Blank optional field or omitted optional report column | Accept; display `not supplied`. A present nonblank `load_date` must still parse as an offset timestamp. |

Required permit headers/values are `id`, `permit_permit_id`, `boroughid`, `duration_start_date`, `duration_end_date`.

Required impact headers/values are `id_request`, `streetid`, `name`.

Header names are exact and case-sensitive; column order may vary. Duplicate or blank header names are rejected. Unknown columns are retained in raw data, checked for row width and included in duplicate comparisons, but their business semantics are not validated.

This is a deliberately limited validator inherited from milestone 1, not a complete City schema validator.

IDs are opaque case-sensitive strings. No numeric conversion, trimming or case-folding is applied to `id`, `permit_permit_id`, `id_request` or the raw `streetid` field.

Comparison matches exact permit IDs across the two supplied observations; it does not establish that those IDs are stable across future real snapshots or reconcile changed IDs.

Whitespace-only required values are invalid. Human-readable names may be trimmed for display/search.

## Safe baseline saving

`SnapshotStore` receives an immutable import result containing the exact bytes already validated. It writes a temporary ZIP in the destination directory, then verifies both CSV entries and the metadata against that candidate before an atomic replacement.

It does not reread potentially modified input files after validation.

The archive contains:

- `permits.csv`
- `impacts.csv`
- `metadata.properties`

Metadata includes the input label, import time, separately supplied or unknown retrieval time, SHA-256 hashes, counts, source-reference URLs and `historical_changes=not_evaluated`.

That last property describes the saved standalone baseline: comparison results are not stored inside it. Original `load_date` values remain in the CSV; they are not renamed or promoted to retrieval/update timestamps. Comparison results are printed only when explicitly requested with `--compare`.

Validation failure never reaches the save operation. Atomic-move failure has no non-atomic fallback; unsupported filesystems fail the command instead of knowingly replacing the baseline unsafely.

Use a local filesystem and one writer at a time.

Milestone-2 and milestone-3 baseline creation succeeded in their respective recorded macOS demonstrations. The integrated milestone-3 project also passed all 132 automated tests. These checks do not exhaustively verify filesystem-specific behavior, power-loss durability or concurrent access. The manual milestone-3 comparison-and-save demonstration did not independently compare the baseline ZIP bytes before and after execution.

This design does not promise locking between processes, an archive history, or recovery from a concurrently modified destination. A leftover temporary file after a cleanup error is never considered the baseline.

## Live download — not locally verified

Live downloading is not implemented inside the application.

Direct downloads were blocked in the original delivery environment with
HTTP 403. No successful live download was demonstrated during the recorded
local verification.

Local CSV import is the supported development path. The original uploaded
files supply the schema evidence.

To use another observation, obtain the two source CSV files separately,
then supply their local paths with `--permits` and `--impacts`.

A successful download alone does not establish schema validity or prove
that the two files are synchronized. Only supply `--retrieved-at` when
the retrieval time is known. Failed or partial downloads must not be
treated as a validated baseline.

## File layout and algorithm

| File/directory | Responsibility |
| --- | --- |
| `pom.xml` | Java 17, pinned Maven plugins, CSV/JUnit dependencies, executable JAR packaging. |
| `Permit.java`, `StreetImpact.java` | Source models; no invented stable impact identity. |
| `CsvImporter.java`, `Diagnostic.java`, `ImportResult.java` | UTF-8/CSV validation, diagnostics, duplicate policy, immutable candidate and join. |
| `Report.java`, `Main.java` | Filtering, formatting, arguments and exit codes. |
| `WatchlistReader.java` | Bounded, strict UTF-8 watchlist loading with file/line errors; returns street search terms. |
| `SnapshotStore.java` | Complete-candidate ZIP verification and atomic promotion. |
| `SnapshotLoader.java` | Read-only archive/metadata validation and reuse of the CSV importer. |
| `Comparison.java`, `ComparisonReport.java` | Exact permit/observation comparison, filtered counts and source references. |
| `src/test/java/ca/streetwatch/` | Existing import/comparison/archive tests plus watchlist reader and CLI tests. |
| `examples/watchlist.txt` | Editable UTF-8 street searches used by the synthetic demonstration. |
| `src/test/resources/synthetic/` | 22 labelled CSV fixtures and two synthetic ZIP fixtures; includes deliberately invalid inputs. |
| `data/observed-2026-11-02/` | Original user-provided pair plus provenance note; not read by JUnit. |
| `docs/` | Data contract, comparison rules, observed profile and verification records separated by milestone. |

Application Java files are under `src/main/java/ca/streetwatch/`.

The importer builds a hash map from exact permit `id` to permit. It then looks up each impact's `id_request` once and appends a joined record. There is no map keyed by street that could overwrite additional impacts.

Expected join work is O(P + I) for P permit rows and I impact rows, assuming ordinary hash-map behavior. CSV parsing and duplicate hashing additionally scan the input bytes/cell contents.

Space is O(P + I + B), including retained input bytes B and parsed rows/diagnostics. Filter work grows with the number/length of search terms; sorting M matches costs O(M log M) comparisons. No benchmark claims are made.

Comparison uses hash lookups for permits and queues of equal impact observations, preserving duplicate counts. Expected matching work is linear in the two sides' rows plus input text, with extra sorting from the existing report filters and sorted relevant permit IDs.

Both validated snapshots remain in memory. Automated test timings and total build time are not application performance benchmarks.

## Scope and limitations

Implemented:

- Local CSV import and validation.
- Joining street impacts to permits.
- Street and optional borough filtering.
- Persistent local watchlist files, read only when a command runs.
- Optional baseline saving.
- Explicit baseline ZIP loading.
- Filtered comparison and source-field differences.

Not implemented:

- Automatic or live tracking.
- Downloads inside the application.
- Scheduling.
- Browser interface.
- Database.
- Maps.
- Predictions.
- Notifications.

Live downloading remains outside the application and was not verified in the recorded local workflow.

Unverified across future real snapshots:

- Request/permit ID stability.
- Impact identity.
- Street-name consistency.
- Schema/type changes.
- `load_date` semantics.
- Synchronization of the two resources.

The one original observed snapshot proves none of these longitudinal properties. Synthetic comparisons do not supply that missing evidence.

## Attribution

Original data: Ville de Montréal — Entraves et travaux en cours, [dataset](https://donnees.montreal.ca/dataset/info-travaux), licensed under [Creative Commons Attribution 4.0](https://creativecommons.org/licenses/by/4.0/).

Original files included here are unchanged. StreetWatch's reports join, compare, filter and format their content. No City endorsement is implied.

Synthetic fixtures are separately labelled and are not observations from Montréal.
