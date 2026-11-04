# Verification record — milestone 2, 2026-11-03

## Java execution status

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

## Milestone-2 checks actually executed

- Retrieved the current saved milestone-1 archive and compared all 40 files against the working project before editing: identical.
- Python CSV inspection confirmed the four new comparison files retain the verified complete headers, each side has three permits/five impacts, and every impact joins to a permit.
- Independent Python content assertions confirmed the intended synthetic differences: one new, one removed, one changed and one unchanged permit; all six specified fields differ on `permit-A`. Exact eight-field observation counts are two new, two removed and three equal observations.
- Python ZIP inspection checked both frozen synthetic archives' CRCs, entries and CSV SHA-256 metadata. One has the supported v1 format; the other deliberately uses incompatible v999. These ZIPs were authored with Python and are explicitly not claims of Java save execution.
- Compared the edited tree against the saved milestone-1 archive: original City CSVs, all 18 existing CSV fixtures, and the three original test suites remained byte-identical. The original validation/report models and parser changes were reviewed manually.
- Parsed the updated POM as XML, decoded Java sources as UTF-8, and checked that local Markdown file links resolve.

These checks inspect fixture content and project files. They do not run the Java comparator or establish that its tests pass. No Java compiler or test results are available. The new suites are `SnapshotLoaderTest`, `ComparisonTest` and `ComparisonCliTest`; the symbolic-link case may be skipped when the local host cannot create symlinks.

## Earlier milestone-1 checks actually executed (2026-11-02)

Python standard-library inspection completed successfully for:

- Strict UTF-8 decoding of both original CSVs; comma/quote parsing including embedded newlines; header widths and data-record counts.
- Exact row duplicates, required-field blanks, date formats, interval ordering, join-key uniqueness, unmatched references and one-to-many counts. The detailed measurements are in `observed-snapshot-profile.json` and `data-contract.md`.
- Byte-for-byte comparison of both packaged original CSV copies with the uploads and verification of their SHA-256 hashes.
- Synthetic fixture contents: two base permits / four impacts, three impacts for `permit-A`, repeated street with different segments, quoted commas, escaped quotes, embedded newline, accents and blank optional fields. Independent inspection found the expected one Église/Ville-Marie match.
- Duplicate/unmatched fixture row counts and intentional short-row/malformed-quote/invalid-UTF-8 conditions. The invalid byte and unclosed quote were confirmed to fail decoding/parsing; they are deliberate test inputs.
- Well-formed `pom.xml` as XML and UTF-8 decoding of every Java, Markdown, XML and JSON project file.

These are **data/content checks**, not substitutes for compiling Java, running Apache Commons CSV or executing JUnit. Source review was manual. No throughput, memory benchmark, hiring outcome, live freshness or historical-change claim is made.

## Verification on your machine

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
