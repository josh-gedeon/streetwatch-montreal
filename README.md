# StreetWatch Montréal — milestone 2

A Java command-line application for importing Montréal's announced roadwork CSV pair, validating it, joining all street impacts to permits, and reporting streets of interest. Milestone 2 adds an explicit, local comparison against a saved baseline ZIP. It compares the supplied observations; it does not automatically track live changes or establish events on the street.

**Build verification: compilation, Maven build, JUnit tests and Java CLI execution are NOT RUN in the delivery environment.** Maven and `javac` remain unavailable. The earlier milestone-1 installation attempt failed; milestone 2 did not retry installations. This archive contains source, not a tested executable. Checks actually performed are recorded in [verification.md](docs/verification.md).

## Set up, build and test

Install a **JDK 17 or newer** (including `javac`) and **Maven 3.6.3 or newer**, then open a terminal in this directory:

```sh
java -version
javac -version
mvn -version
mvn -B verify
```

`verify` compiles production and test code, runs JUnit and packages the executable `target/streetwatch.jar`. Dependencies and Maven plugins need internet access on the first build. The application and tests make **no network requests**. Once the dependencies/plugins are cached:

```sh
mvn -B -o test
```

An empty cache will make offline Maven fail before it can run the tests. JUnit reports are written to `target/surefire-reports/`. No Maven wrapper is included; it would still need a Maven distribution download.

Java 17 records keep the models small. Apache Commons CSV 1.14.1 is the sole direct runtime dependency; its normal transitive dependencies are included by Maven. JUnit Jupiter 5.12.2 is test-only. The Shade plugin packages an executable JAR. No web framework or database is required.

## Run with the supplied original snapshot

The two original uploads are included unchanged under `data/observed-2026-11-02/`. That date is the **inspection date**, not a verified retrieval or publication date.

```sh
java -jar target/streetwatch.jar \
  --permits data/observed-2026-11-02/entraves-travaux-en-cours.csv \
  --impacts data/observed-2026-11-02/impacts-entraves-travaux-en-cours.csv \
  --street "Sainte-Catherine" \
  --borough "Ville-Marie" \
  --label "Original user-supplied Montréal snapshot"
```

Add `--snapshot snapshots/baseline.zip` to save the entire validated pair, regardless of the report filter. Omit it for a read-only import/report. The command refuses to use an input CSV as the snapshot destination.

Without `--compare`, the original baseline-only behavior is preserved. To compare, supply a previously saved StreetWatch archive with `--compare FILE.zip`. If also saving a candidate, choose a distinct `--snapshot` path; the comparison baseline is always read-only.

```sh
java -jar target/streetwatch.jar --help
```

| Option | Meaning |
| --- | --- |
| `--permits FILE`, `--impacts FILE` | Required local UTF-8 CSV files. Maximum 20 MiB per file. |
| `--street TEXT` | Required; substring of the **affected street's `name`**, ignoring case/accents. Repeat for OR matching. Intersection names are not searched. |
| `--borough NAME` | Optional exact borough name after case/accent, whitespace and dash normalization. No borough aliases are inferred. |
| `--snapshot FILE.zip` | Optional complete baseline save after validation. |
| `--compare FILE.zip` | Optional read-only StreetWatch baseline-v1 archive; load/validate it and compare the candidate. Must differ from the snapshot destination, including existing file aliases. |
| `--retrieved-at DATE_TIME` | Optional known retrieval time with offset, e.g. `2026-11-02T14:30:00Z`. User-supplied, never inferred from file modification time or `load_date`. |
| `--label TEXT` | Describe input provenance; use `SYNTHETIC DEMO` for fixtures. |

No watchlist configuration is persisted in this milestone: repeat `--street` arguments when running the command. Street filtering tolerates accents, case, extra whitespace and common dash variants; it does not equate arbitrary abbreviations, apostrophe variants or nicknames. Matching does not modify source identifiers. Displayed announced intervals use `America/Toronto`; the source `load_date` is displayed separately.

Exit codes: **0** success (including changes found or zero matches); **2** invalid command; **3** rejected candidate or invalid/missing/incompatible baseline; **4** snapshot save failure. Diagnostics go to stderr and the report goes to stdout. CSV record numbers count data records, excluding the header; quoted embedded newlines do not increment the record count. Record zero means a file/header problem.

## Compare two local observations

Create a synthetic baseline using the existing save behavior:

```sh
java -jar target/streetwatch.jar \
  --permits src/test/resources/synthetic/comparison-baseline-permits.csv \
  --impacts src/test/resources/synthetic/comparison-baseline-impacts.csv \
  --street "rue" --label "SYNTHETIC BASELINE" \
  --snapshot snapshots/comparison-baseline.zip
```

Then compare a synthetic candidate, optionally saving it separately:

```sh
java -jar target/streetwatch.jar \
  --permits src/test/resources/synthetic/comparison-candidate-permits.csv \
  --impacts src/test/resources/synthetic/comparison-candidate-impacts.csv \
  --street "rue" --label "SYNTHETIC CANDIDATE" \
  --compare snapshots/comparison-baseline.zip \
  --snapshot snapshots/comparison-candidate.zip
```

Expected counts specified by the tests, **not an executed Java transcript**:

```text
Matching permits: NEW=1 | REMOVED=1 | CHANGED=1 | UNCHANGED=1
Matching impact observations: NEW=2 | REMOVED=2 | CHANGED=0 | UNCHANGED=3
Matching changes found between the supplied baseline and candidate.
```

The changed permit retains its exact ID and reports borough, announced start/end, status, reason and source load-date differences individually. One Église impact has a different road-impact field: it becomes a removed observation plus a new observation. It is not identified as an updated impact. Reordering equal observations only changes their displayed source references.

The existing street/borough filters are applied independently on both sides. An entry is relevant when it matches on either side, while existence/matching is checked against the complete validated datasets. Thus a permit moving out of the selected borough remains `CHANGED`, rather than being falsely classified as absent. Counts are separate for permits and impact observations; a permit is counted once. Unchanged matching entries are included in counts and detail rows.

Exact impact matching uses the eight raw cell values corresponding to `permitId`, `sourceStreetId`, `streetName`, `fromStreet`, `toStreet`, `roadImpact`, `sidewalkImpact` and `bikePathImpact`. Duplicate observations retain their multiplicity. Existing display/search trimming is unchanged; separate raw values ensure whitespace differences cannot be hidden during comparison. The current impact model has **no additional compared semantic fields**, so impact `CHANGED` is always zero. `sourceRecord` is only a reference, and unmodeled CSV columns remain outside comparison.

Missing, corrupt or incompatible baselines are rejected with exit 3, never interpreted as no changes. Neither a rejected baseline nor a rejected candidate can reach snapshot saving. Snapshot format remains `streetwatch-baseline-v1`, compatible with milestone-1 archives. Full rules, validation limits and conservative choices are documented in [comparison.md](docs/comparison.md).

## Synthetic input-to-report walkthrough

These fixtures are invented examples using the verified column names. They are **not historical city data**.

```sh
java -jar target/streetwatch.jar \
  --permits src/test/resources/synthetic/permits.csv \
  --impacts src/test/resources/synthetic/impacts.csv \
  --street "eglise" --borough "Ville-Marie" \
  --label "SYNTHETIC DEMO" \
  --snapshot snapshots/demo-baseline.zip
```

Expected results specified by the tests, **not an executed CLI transcript**:

- Two permits and four impacts are accepted. `permit-A` has three impacts; two are different segments on the same street. `0002` remains a string, including its leading zeroes.
- `eglise` matches `rue de l'Église` in Ville-Marie: one matching impact, permit number `SYN-001`, source data record 2.
- Blank segment endpoints display as `not supplied`. The quoted comma in `Trottoir, côté école` remains part of one field.
- The interval begins `2026-11-02T09:00:00-05:00`. Retrieval time is `unknown`; import time is recorded separately. The report explicitly says this is a baseline with no historical changes evaluated.

Expected report excerpts:

```text
Baseline only: historical changes are not evaluated.
Permits: 2 | impact rows: 4 | matching impacts: 1
- rue de l'Église | Ville-Marie
  Permit: SYN-001 [id=permit-A]
  Segment: not supplied -> not supplied
```

To exercise a rejected import after saving the valid demo, rerun that command with `--impacts src/test/resources/synthetic/impacts-unmatched.csv` and the same snapshot path. Expected: exit 3, `UNMATCHED_REFERENCE` at impact data record 5, and byte-for-byte preservation of the previous ZIP. JUnit asserts this behavior; it has not been executed here.

## Validation and duplicate policy

The implementation contract is detailed in [data-contract.md](docs/data-contract.md), including exact headers, source URLs, attribution and snapshot measurements.

| Situation | Policy |
| --- | --- |
| Missing required header/value, malformed record, wrong width, invalid UTF-8, invalid timestamp/interval or unmatched reference | Reject the **whole candidate**. Do not report partial data or save it. Other available rows can still produce diagnostics. |
| Exact duplicate permit row | Warn and retain one permit model. Equality compares all parsed cells, including unmodeled columns. Raw CSV bytes remain unchanged in the saved archive. |
| Same permit `id`, different row | Error; no row is treated as authoritative. |
| Same permit number, different request IDs | Warn and keep both. Permit number is not the join key. |
| Exact duplicate impact row | Warn and **preserve both observations**. There is no source impact ID proving they are one entity. |
| Several impacts with the same parent, street or segment | Preserve all; no composite identity is invented. |
| Permit without an impact | Accept. It cannot appear in a street-specific report. |
| Header-only resource | Reject conservatively; a genuinely empty feed would need explicit review before relaxing this rule. |
| Blank optional field or omitted optional report column | Accept; display `not supplied`. A present nonblank `load_date` must still parse as an offset timestamp. |

Required permit headers/values are `id`, `permit_permit_id`, `boroughid`, `duration_start_date`, `duration_end_date`. Required impact headers/values are `id_request`, `streetid`, `name`. Header names are exact and case-sensitive; column order may vary. Duplicate or blank header names are rejected. Unknown columns are retained in raw data, checked for row width and included in duplicate comparisons, but their business semantics are not validated. This is a deliberately limited milestone-1 validator, not a complete City schema validator.

IDs are opaque case-sensitive strings. No numeric conversion, trimming, case-folding or cross-day matching is applied to `id`, `permit_permit_id`, `id_request` or the raw `streetid` field. Whitespace-only required values are invalid. Human-readable names may be trimmed for display/search.

## Safe baseline saving

`SnapshotStore` receives an immutable import result containing the **exact bytes already validated**. It writes a temporary ZIP in the destination directory, then verifies both CSV entries and the metadata against that candidate before an atomic replacement. It does not reread potentially modified input files after validation.

The archive contains `permits.csv`, `impacts.csv` and `metadata.properties`: input label, import time, separately supplied/unknown retrieval time, SHA-256 hashes, counts, source-reference URLs and `historical_changes=not_evaluated`. That last property describes the saved standalone baseline: comparison results are not stored inside it. Original `load_date` values remain in the CSV; they are not renamed or promoted to a retrieval/update timestamp. Comparison results are printed only when explicitly requested with `--compare`.

Validation failure never reaches the save operation. Atomic-move failure has no non-atomic fallback; unsupported filesystems fail the command instead of knowingly replacing the baseline unsafely. Use a local filesystem and one writer at a time. Filesystem-specific atomic replacement has **not been exercised here**. This design does not promise power-loss durability, locking between processes, an archive history, or recovery from a concurrently modified destination. A leftover temporary file after a cleanup error is never considered the baseline.

## Live download — unverified here

The URLs are documented by the official dataset catalogues. Direct downloads were blocked by this environment (HTTP 403); a successful live download is **not verified**. Local import is the supported development path. The original uploaded files supply the schema evidence.

If your machine can access the resources, this separate shell command downloads into a **new temporary directory**, without touching any saved baseline. It requires `curl` and `mktemp`; it is not part of normal tests:

```sh
streetwatch_download_dir="$(mktemp -d)" &&
curl --fail --location --show-error \
  'https://donnees.montreal.ca/dataset/667342f7-f667-4c3c-9837-65e81312cd8d/resource/cc41b532-f12d-40fb-9f55-eb58c9a2b12b/download/entraves-travaux-en-cours.csv' \
  --output "$streetwatch_download_dir/permits.csv" &&
curl --fail --location --show-error \
  'https://donnees.montreal.ca/dataset/667342f7-f667-4c3c-9837-65e81312cd8d/resource/a2bc8014-488c-495d-941b-e7ae1999d1bd/download/impacts-entraves-travaux-en-cours.csv' \
  --output "$streetwatch_download_dir/impacts.csv" &&
printf 'Downloaded candidate directory: %s\nPair retrieval completed at: %s\n' \
  "$streetwatch_download_dir" "$(date -u +%Y-%m-%dT%H:%M:%SZ)"
```

A successful HTTP response does not establish schema validity or that the two downloads are synchronized. Import the candidate explicitly with `--permits` and `--impacts`; only supply `--retrieved-at` when its provenance is known. Failed or partial downloads are untrusted candidates, never an automatically promoted snapshot.

## File layout and algorithm

| File/directory | Responsibility |
| --- | --- |
| `pom.xml` | Java 17, pinned Maven plugins, CSV/JUnit dependencies, executable JAR packaging. |
| `src/main/java/ca/streetwatch/Permit.java`, `StreetImpact.java` | Readable source models; no invented impact identity. |
| `CsvImporter.java`, `Diagnostic.java`, `ImportResult.java` | UTF-8/CSV validation, diagnostics, duplicate policy, immutable candidate and join. |
| `Report.java`, `Main.java` | Filtering, formatting, arguments and exit codes. |
| `SnapshotStore.java` | Complete-candidate ZIP verification and atomic promotion. |
| `SnapshotLoader.java` | Read-only archive/metadata validation and reuse of the CSV importer. |
| `Comparison.java`, `ComparisonReport.java` | Exact permit/observation comparison, filtered counts and source references. |
| `src/test/java/ca/streetwatch/` | Import, CLI and preservation tests with explicit expected outcomes. |
| `src/test/resources/synthetic/` | 22 labelled CSV fixtures and two synthetic ZIP fixtures; includes deliberately invalid inputs. |
| `data/observed-2026-11-02/` | Original user-provided pair plus provenance note; not read by JUnit. |
| `docs/` | Data contract, comparison rules, machine-readable observed profile and verification record. |

The importer builds a hash map from exact permit `id` to permit. It then looks up each impact's `id_request` once and appends a joined record. There is no map keyed by street that could overwrite additional impacts. Expected join work is **O(P + I)** for P permit rows and I impact rows, assuming ordinary hash-map behavior. CSV parsing and duplicate hashing additionally scan the input bytes/cell contents. Space is **O(P + I + B)** including retained input bytes B and parsed rows/diagnostics. Filter work grows with the number/length of search terms; sorting M matches costs **O(M log M)** comparisons. No benchmark claims are made.

Comparison uses hash lookups for permits and queues of equal impact observations, preserving duplicate counts. Expected matching work is linear in the two sides' rows plus input text, with extra sorting from the existing report filters and sorted relevant permit IDs. Both validated snapshots remain in memory. No runtime or performance benchmark has been executed here.

Implemented: local import, validation, optional baseline saving, explicit baseline ZIP loading, filtered comparison and source-field differences. Unimplemented: automatic/live tracking, downloads inside the application, scheduling, persistent watchlists, browser interface, database, maps, predictions and notifications. The manual download recipe above is unchanged from milestone 1 and remains unverified.

Unverified across future real snapshots: request/permit ID stability, impact identity, street-name consistency, schema/type changes, `load_date` semantics and synchronization of the two resources. The one original observed snapshot proves none of these longitudinal properties; synthetic comparisons do not supply that missing evidence.

## Attribution

Original data: **Ville de Montréal — Entraves et travaux en cours**, [dataset](https://donnees.montreal.ca/dataset/info-travaux), licensed under [Creative Commons Attribution 4.0](https://creativecommons.org/licenses/by/4.0/). Original files included here are unchanged; StreetWatch's reports join, compare, filter and format their content. No City endorsement is implied. Synthetic fixtures are separately labelled and are not observations from Montréal.
