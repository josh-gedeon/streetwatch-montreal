# SYNTHETIC fixtures — not historical Montréal data

Every CSV in this directory was authored for tests. Column names and format follow the inspected original downloads; all permit identifiers, relationships and example content are invented. Dates do not establish real work or any historical change. Run demonstrations with `--label "SYNTHETIC DEMO"`.

The base `permits.csv` has two permits: `permit-A` / `SYN-001` in Ville-Marie, and opaque ID `0002` / `SYN-002` in Le Plateau-Mont-Royal. Base `impacts.csv` has four rows: three for `permit-A` (including two different segments of Sainte-Catherine) and one for `0002`. The Église row deliberately has blank optional endpoints. Permit text contains accents, a quoted comma, escaped quotes and an embedded newline.

All variants retain the complete verified header unless intentionally testing a header fault. They are invented candidate inputs, not evidence of historical City snapshots.

| Fixture(s) | Purpose and explicit expected result |
| --- | --- |
| `permits.csv` + `impacts.csv` | Valid; 2 permit models, 4 impacts, 4 joined observations, no diagnostics. |
| `permits-bom.csv` | Same base permits with a UTF-8 BOM; accepted. |
| `permits-duplicate.csv` + `impacts-duplicate.csv` | Repeated complete rows: 2 permit models, 5 preserved impacts; one `DUPLICATE_PERMIT` and one `DUPLICATE_IMPACT` warning. |
| `permits-conflict.csv` | Same request ID with different `organizationname` (an unmodeled field); `CONFLICTING_PERMIT`, rejected. |
| `permits-reused-number.csv` | Distinct request IDs share a permit number; 2 permits / 4 joins preserved with `REUSED_PERMIT_NUMBER` warning. |
| `impacts-unmatched.csv` | Base impacts plus `missing-parent`; `UNMATCHED_REFERENCE` on data record 5; whole candidate rejected. |
| `permits-invalid.csv` | February 30 plus blank required ID/borough. With base impacts: 1 `INVALID_DATE`, 2 `REQUIRED_VALUE`, 4 `UNMATCHED_REFERENCE` errors. |
| `impacts-invalid.csv` | One row with blank `id_request` and `name`; two `REQUIRED_VALUE` errors, no accepted impacts. |
| `permits-missing-header.csv` | Missing `id` header; `MISSING_HEADERS`; base impacts also become unmatched. |
| `impacts-missing-header.csv` | Missing `name` header; `MISSING_HEADERS`. |
| `permits-empty.csv` + `impacts-empty.csv` | Headers only; two `EMPTY_DATA` errors. |
| `impacts-short-row.csv` | Too few fields; `COLUMN_COUNT`. |
| `impacts-malformed.csv` | Unclosed quoted field; `MALFORMED_CSV`. |
| `impacts-duplicate-header.csv` | Duplicate header name; `INVALID_HEADER`. |
| `impacts-invalid-utf8.csv` | Deliberate byte `0xFF`; `INVALID_UTF8`. **Do not “repair” this fixture's encoding.** |

JUnit also creates temporary variants for missing files, opaque-ID case/whitespace, invalid date offsets, reversed intervals, invalid nonblank `load_date`, source-file mutation after validation, and simulated atomic promotion failure. Snapshot tests assert exact previous ZIP bytes are retained after rejection/failure. Tests do not contact the City or treat the original uploaded CSV pair as a changing test dependency.

**Execution status: JUnit NOT RUN in the delivery environment.** Expected results above are test specifications, not a claim of passed tests.

## Milestone 2 additions

| Fixture(s) | Purpose and expected result |
| --- | --- |
| `comparison-baseline-permits.csv`, `comparison-baseline-impacts.csv` | Three permits and five impacts: original A/B examples plus `permit-removed`. |
| `comparison-candidate-permits.csv`, `comparison-candidate-impacts.csv` | Three permits/five impacts: `permit-A` has all six compared fields changed; `0002` is unchanged; `permit-new` replaces `permit-removed`. One Église road-impact identity value differs and other observations are reordered. |
| Both comparison pairs, street `rue`, no borough filter | Permits: 1 new, 1 removed, 1 changed, 1 unchanged. Impacts: 2 new, 2 removed, 0 changed, 3 unchanged. |
| Both comparison pairs, street `Sainte-Catherine`, borough `Ville-Marie` | One changed permit and two unchanged impact observations that match only on the baseline side. A borough-filter transition does not imply absence from the candidate dataset. |
| `baseline-v1-synthetic.zip` | Frozen synthetic archive with the milestone-1 layout, original two-permit/four-impact fixtures, hashes and metadata. Authored independently using Python ZIP tools; **not** an executed Java save or City download. |
| `baseline-incompatible-synthetic.zip` | Same synthetic bytes except format `streetwatch-baseline-v999`; loader and CLI must reject it. |

The comparison tests also create temporary single-cell changes to each of the eight impact identity fields, raw whitespace differences, ID case/space differences, load-date-only changes, reordered records, duplicate-count variations, corrupted metadata and missing/unmatched/invalid archive contents. CLI tests assert unchanged baseline bytes, refusal of equal/aliased destinations, exit codes and no save/report on invalid data. The symbolic-link case is explicitly skipped if the host cannot create symlinks.
