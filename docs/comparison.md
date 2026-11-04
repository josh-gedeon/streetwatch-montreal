# Milestone 2: conservative local comparison

`--compare FILE.zip` selects an existing StreetWatch baseline. `--permits` and `--impacts` remain mandatory. Since milestone 3, supply at least one `--street`, a valid `--watchlist FILE`, or both. The user chooses which observation is the baseline; the application does not establish chronology from timestamps, URLs or file order.

The existing candidate importer and its duplicate/rejection policies remain authoritative. Comparison and snapshot saving are allowed only when both the candidate and baseline are valid. A rejected candidate can stop the command before the baseline is read; no comparison or save is then attempted.

## Archive contract and safety

`SnapshotLoader` opens the baseline read-only and never extracts or rewrites it. It requires:

- Exactly `permits.csv`, `impacts.csv` and `metadata.properties`, without directory entries, unknown entries or duplicate entry names.
- Archive format `streetwatch-baseline-v1`, including the files produced by the milestone-1 writer. An unsupported format is rejected explicitly.
- At most 41 MiB for the ZIP, 20 MiB uncompressed per CSV and 64 KiB for metadata. Declared sizes, bounded reads and CRCs must agree.
- Nonduplicated metadata keys, matching SHA-256 CSV hashes and counts matching the validated permit/impact models. Duplicate permit rows are counted according to the existing collapse policy; impact duplicates count individually.
- A parseable `imported_at` and a separately parseable or `unknown` `retrieved_at`, with the corresponding `user-supplied` or `unknown` provenance.
- CSV decoding, headers, fields, dates, duplicates and joins satisfying the **same** `CsvImporter` rules as local candidates. A matching hash cannot bypass data validation.

Archive hashes/CRCs detect inconsistent bytes; they are not authentication or proof of City provenance. Metadata URLs, labels and file timestamps supply no comparison identity or ordering. Optional extra metadata properties are ignored. The loader reports archive errors as `INVALID_BASELINE` and prefixes original importer diagnostic sources with `baseline/`, preserving their codes and record references.

`--snapshot` may save the valid candidate to a different path after comparison validation, using the existing verified-candidate/atomic-promotion mechanism. Identical normalized paths and existing filesystem aliases (including symbolic links or hard links) between `--compare` and `--snapshot` are refused with exit 2. The original input-CSV overwrite guard also remains. Milestone 3 adds the same protection for watchlist files. Baseline-only reports retain their existing information and now also show the effective street searches.

The original local-filesystem/single-writer assumption still applies. No concurrent-path-replacement defense, locking, power-loss guarantee or automatic baseline rotation has been added. The original unexecuted AI-delivery checks and the subsequently successful local macOS milestone-3 build/tests are recorded separately in [verification.md](verification.md). Comparison itself has no persistent writes unless the user explicitly supplies a separate snapshot destination.

## Permit rules

An exact case-sensitive `Permit.id` matches permits across the supplied inputs. IDs are never trimmed, case-folded or converted to numbers. This is the requested matching rule; it does **not** prove that City identifiers persist across dates.

| Category | Meaning in these two supplied inputs |
| --- | --- |
| `NEW` | ID is in the candidate, absent from the entire baseline. |
| `REMOVED` | ID is in the baseline, absent from the entire candidate. |
| `CHANGED` | Same ID; one or more specified imported model fields differ. |
| `UNCHANGED` | Same ID; none of those fields differ. |

Compared fields are **borough, announced start, announced end, status, reason and source load date**. Each difference has a separate baseline/candidate value. Times compare as parsed `Instant` values, so equivalent UTC/offset representations are equal. Missing optional load date is distinguished from a supplied value. Text fields use the established imported-model representations; display/search normalization is not applied by the comparator.

Permit number and unmodeled CSV fields are deliberately outside the requested changed-field list. A changed permit is never simultaneously labelled new or removed. A load-date difference is reported only as a differing source-field value; it establishes neither when a real event occurred nor source freshness.

## Impact observation rules

No unique impact ID exists in the observed schema. Equality for matching is **only** the exact tuple:

```text
permitId, sourceStreetId, streetName, fromStreet, toStreet,
roadImpact, sidewalkImpact, bikePathImpact
```

The importer retains those raw cell strings alongside the unchanged display models. This avoids losing spaces/accents/case through the pre-existing display trimming. Decoded cell values are compared, not CSV quoting style or record delimiters. Existing handling of an absent optional column as an empty value is retained. IDs remain exact in all cases.

Matching preserves multiplicity: two identical baseline rows and three identical candidate rows mean two unchanged observations plus one new observation. No duplicate row is merged or dropped by comparison. Queues pair otherwise indistinguishable equal observations only to show record references; that pairing does not establish an individual impact's stable identity.

If any tuple field differs, the two observations are separate, yielding a removed observation and a new observation when both are in report scope. The current `StreetImpact` model's only remaining field is `sourceRecord`; it is explicitly excluded because record position is not a semantic change. Therefore **impact `CHANGED` is always zero in milestone 2**. Tests for a “changed impact” assert the conservative removed-plus-new result, while reordered exact observations stay unchanged.

Unmodeled source columns such as `length`, parking counts and transit-impact categories remain preserved in CSV bytes but are not compared. Expanding that comparison would require an explicit contract/model change. This report is not a raw full-file diff.

## Filter scope and counts

The existing `Report.matches` behavior is reused independently on the baseline and candidate: OR between accent/case-insensitive street-name substrings and optional normalized exact borough matching. Cross-street endpoints are not searched. Relevant permits are the union of IDs associated with filtered impacts on either side; permits without matching impacts are outside a street-filtered report.

Milestone 3 changes only how the street search list can be supplied. A watchlist is completely loaded and validated before CSV import, then its terms are appended to any explicit `--street` values. The same effective list is passed to both sides and shown in the report. An invalid watchlist exits with code 2 before comparison or saving. See the [README](../README.md) for the file format and demonstration; impact identity and `CHANGED=0` semantics are unchanged.

Identity/existence is checked in the **complete** valid inputs before relevant entries are reported. This conservative interpretation prevents filter boundaries from creating false additions/removals. For example, the same permit moving from Ville-Marie to Verdun is still `CHANGED` under a Ville-Marie filter. An otherwise identical impact remains `UNCHANGED`, with `baseline=true`, `candidate=false` filter visibility. A new impact outside the filter is omitted even when its permit has another relevant impact.

Counts are separate for unique permit models and individual impact observations. Each category is mutually exclusive within its entity type. Changed permits with several differing fields count once, and unchanged observations retain their counts. Output explicitly says it covers filtered results rather than every dataset change.

Impact source references identify data-record positions in the baseline/candidate CSVs, excluding headers and not treating quoted newlines as extra records. Permit rows show the associated matching impact references, clearly labelled as such; no unavailable permit CSV row number is fabricated. Raw text is quoted/escaped so whitespace differences remain visible.

Exit 0 means the comparison succeeded, including differences found or no matches. Invalid arguments remain 2; invalid candidate/baseline is 3; save failure is 4. No inference is made that construction began, finished, was cancelled or physically changed. No downloads, scheduling, web UI, database or notifications are implemented.
