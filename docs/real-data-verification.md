# Real-world dataset verification

## Purpose

StreetWatch's existing executable was checked against two real Montréal roadwork observations to assess CSV compatibility, validation, comparison behavior and permit identity consistency beyond synthetic test fixtures. Verification completed on November 5, 2026; no application features were added.

## Dataset overview

Source: [Ville de Montréal — Entraves et travaux en cours](https://donnees.montreal.ca/dataset/info-travaux), licensed under [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/). Each observation contains a permit CSV and a street-impact CSV.

| Observation | Permits | Impact observations | Retrieval information |
| --- | ---: | ---: | --- |
| Original user-supplied observation | 1,811 | 1,958 | Inspected November 2, 2026; actual retrieval timestamp unknown. |
| Independently retrieved observation | 2,018 | 2,156 | Downloaded November 5, 2026; per-file timestamps recorded. |

The files differ in content. The inspection date does not establish a precise time interval between observations.

## Validation results

Both observations passed StreetWatch validation with **zero warnings or errors**. Their UTF-8 CSV schemas were compatible: identical headers, 43 permit columns and 19 impact columns, with consistent row widths. No duplicate permit IDs, duplicate permit numbers, exact duplicate rows or unmatched impact-to-permit references were found.

An independent Python audit agreed with the application's comparison counts, reported permit IDs/categories and impact source-record references/categories. Import, baseline creation and both comparison commands exited successfully with code `0`.

## Permit identity investigation

These are **whole-dataset independent audit results**, including permits without street impacts:

| Finding | Count |
| --- | ---: |
| Shared permit IDs | 1,376 |
| Original-only IDs | 435 |
| Newly retrieved observation-only IDs | 642 |
| Shared IDs retaining the same permit number | 1,376 |
| Shared permit rows identical across every CSV column | 1,365 |
| Shared permit rows differing only in `load_date` | 11 |

No suspicious ID reuse was found under the checks performed. This supports identity consistency for these two observations, not permanent identifier stability. Permit numbers were checked independently because they are outside StreetWatch's six compared permit fields.

StreetWatch reports permits associated with matching impacts. Even the all-streets run excludes permits without any matching impact; its permit counts were **601 NEW, 403 REMOVED, 9 CHANGED and 1,243 UNCHANGED**. The independent whole-dataset counts were **642, 435, 11 and 1,365**, respectively. These scopes must not be conflated.

## Street impact comparison

The all-streets application run and independent audit agreed:

| NEW | REMOVED | CHANGED | UNCHANGED |
| ---: | ---: | ---: | ---: |
| 669 | 471 | 0 | 1,487 |

`NEW` and `REMOVED` describe presence in the supplied observations. Matching uses eight exact CSV values: `id_request`, `streetid`, `name`, `fromname`, `toname`, `streetimpacttype`, `sidewalk_blockedtype` and `bikepath_blockedtype`.

Under the existing [comparison rules](comparison.md), a difference in any key field produces a removed observation and a new observation, rather than identifying an updated impact. No additional impact fields are classified as changed; row order is ignored, so impact `CHANGED` remains zero by design. Duplicate counts are preserved by the algorithm, but no duplicate impact keys occurred in these inputs.

## Limitations

- Dataset differences do not establish actual construction events; a missing permit does not prove construction ended.
- The original retrieval timestamp is unknown; no precise elapsed interval can be inferred.
- `load_date` changes are not proof of changes in roadwork activity or verified retrieval timestamps.
- The permit and impact resources may not represent an exactly synchronized publication.
- Duplicate impact-key handling was not exercised by this real-data comparison.
- Two observations cannot prove long-term identifier stability or current conditions on the street.

## Verification methodology and evidence

The new CSVs were downloaded separately from official resource URLs into a new directory, with retrieval timestamps, HTTP metadata and SHA-256 content fingerprints recorded. The original files were preserved. The existing JAR imported the new observation, created a separate baseline ZIP from the original bytes and compared against it without saving a candidate archive. Runs covered `rue Ontario Est` and a watchlist containing all 972 observed street names. Independent checks covered complete datasets and reconciled the filtered application reports; hashes confirmed the original files and comparison baseline remained unchanged.

Detailed commands, hashes and results are stored locally and are not included in the repository. Paths relative to the project root:

- Local verification report: `data/retrieved-2026-11-05T172455Z/README.md`
- Local provenance record: `data/retrieved-2026-11-05T172455Z/provenance.json`

Verification logs are stored in the same local evidence directory under `verification/`. These results supplement the historical [verification record](verification.md): the previously reported 132 passing JUnit tests were not rerun during this investigation or this documentation update.
