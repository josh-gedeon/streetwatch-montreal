# Verification record — 2026-11-02

## Java execution status

| Check | Result |
| --- | --- |
| Java runtime | Available: OpenJDK 17.0.20 at `/usr/bin/java`. A runtime alone is insufficient to build. |
| Java compiler (`javac`) | Unavailable. |
| Maven (`mvn`) | Unavailable. |
| Production/test compilation | **NOT RUN**. |
| Maven build / executable JAR packaging | **NOT RUN**. No prebuilt JAR is supplied. |
| JUnit | **NOT RUN**. 32 test methods are present, including parameterized cases. There is no passing test count or Surefire report. |
| Java CLI walkthrough | **NOT RUN**. README output is explicitly expected output, not an execution transcript. |
| Java snapshot atomic replacement | **NOT RUN**. Failure-preservation behavior is specified by tests and implementation, not proven by an executed Java test here. |
| Live City CSV download | **UNVERIFIED**; direct access was blocked with HTTP 403 in this environment. Local originals supplied by the user were used instead. |

One bounded package-installation attempt failed with environment permission errors (`setgroups: Operation not permitted`, `seteuid: Invalid argument` and an apt transport failure). No repeated installation attempts were made. A subsequent executable-path check still found neither Maven nor `javac`. Java dependency resolution and plugin compatibility therefore also remain unexecuted checks.

## Checks actually executed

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
