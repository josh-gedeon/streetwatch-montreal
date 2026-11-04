# Verified local data contract

Inspected on **2026-11-02** using the two unchanged files supplied by the user. These files are one observed snapshot, not a time series. The user's download time is unknown. Counts below were measured with Python's standard-library CSV parser and strict UTF-8 decoding, independently of the unexecuted Java application.

## Authority, source URLs and licence

- Publisher/dataset: [Ville de Montréal — Entraves et travaux en cours](https://donnees.montreal.ca/dataset/info-travaux).
- Official catalogue mirror and dictionary: [ARTM catalogue](https://donnees.artm.quebec/catalogue/dataset/info-travaux).
- Official resource descriptions: [Données Québec permits](https://www.donneesquebec.ca/recherche/dataset/vmtl-info-travaux/resource/cc41b532-f12d-40fb-9f55-eb58c9a2b12b) and [Données Québec impacts](https://www.donneesquebec.ca/recherche/dataset/vmtl-info-travaux/resource/a2bc8014-488c-495d-941b-e7ae1999d1bd).
- Service scope: [Info entraves et travaux](https://montreal.ca/services/info-entraves-et-travaux). These are announced occupations/roadworks, not a guarantee of observed work on the ground. The service excludes projects on other municipalities' territory and provincial transport-ministry projects.

Exact permit CSV URL:

```text
https://donnees.montreal.ca/dataset/667342f7-f667-4c3c-9837-65e81312cd8d/resource/cc41b532-f12d-40fb-9f55-eb58c9a2b12b/download/entraves-travaux-en-cours.csv
```

Exact impact CSV URL:

```text
https://donnees.montreal.ca/dataset/667342f7-f667-4c3c-9837-65e81312cd8d/resource/a2bc8014-488c-495d-941b-e7ae1999d1bd/download/impacts-entraves-travaux-en-cours.csv
```

The catalogue identifies **Creative Commons Attribution 4.0**. Redistribution/adaptation must give appropriate credit, link the [licence](https://creativecommons.org/licenses/by/4.0/) and indicate changes; it must not imply endorsement. This project credits Ville de Montréal, retains the original uploads unchanged, and identifies joining/filtering/formatting as report transformations. The synthetic fixtures are invented and labelled separately.

Resource discovery/documentation was available; live downloads from this environment were blocked (HTTP 403). Their successful retrieval is **unverified here**. Schema findings come from the uploaded bytes, not from a fabricated or inferred download. Catalogue field descriptions sometimes use older spellings such as `permit_permitid` and `duration_startdate`; those names are **not** substituted for the actual CSV headers below.

## File format and observed sizes

| Property | Permits | Impacts |
| --- | --- | --- |
| Original filename | `entraves-travaux-en-cours.csv` | `impacts-entraves-travaux-en-cours.csv` |
| Bytes | 803,286 | 764,116 |
| Data records, excluding header | 1,811 | 1,958 |
| Fields per record | 43 | 19 |
| Encoding | UTF-8; no BOM | UTF-8; no BOM |
| Delimiter / quoting | Comma; `"` quotes; embedded quotes doubled | Comma; `"` quotes |
| Line endings | LF, including embedded newlines in quoted text | LF |
| Wrong-width or malformed records observed | 0 | 0 |
| Exact duplicates of parsed complete rows | 0 | 0 |

The permit file contains 2,049 LF bytes, more than its 1,812 header/data records because quoted fields contain newlines. Splitting on lines or commas is incorrect. The importer accepts UTF-8 with or without a leading BOM and uses Apache Commons CSV; invalid UTF-8 is an error, never silently replaced. It accepts normal LF/CRLF CSV record endings. Strict row width is checked after parsing quoted fields.

SHA-256 of the supplied permit file:

```text
136ae49d4e98f9e0d28b77479a0359786c0eb11c1a21c6c07c59c5fe18111829
```

SHA-256 of the supplied impact file:

```text
d7ff423a4fa9fef031e28ad08c0af58ff981e323fdc8df77ef471afdf122e363
```

## Exact headers

Permits, in observed order:

```csv
id,permit_permit_id,contractnumber,boroughid,permitcategory,currentstatus,duration_start_date,duration_end_date,reason_category,occupancy_name,submittercategory,organizationname,duration_days_mon_active,duration_days_mon_all_day_round,duration_days_tue_active,duration_days_tue_all_day_round,duration_days_wed_active,duration_days_wed_all_day_round,duration_days_thu_active,duration_days_thu_all_day_round,duration_days_fri_active,duration_days_fri_all_day_round,duration_days_sat_active,duration_days_sat_all_day_round,duration_days_sun_active,duration_days_sun_all_day_round,duration_days_sat_start_time,duration_days_sat_end_time,duration_days_mon_start_time,duration_days_mon_end_time,duration_days_tue_start_time,duration_days_tue_end_time,duration_days_wed_start_time,duration_days_wed_end_time,duration_days_thu_start_time,duration_days_thu_end_time,duration_days_fri_start_time,duration_days_fri_end_time,duration_days_sun_start_time,duration_days_sun_end_time,load_date,longitude,latitude
```

Impacts, in observed order:

```csv
id_request,streetid,streetimpactwidth,streetimpacttype,nbfreeparkingplace,sidewalk_blockedtype,backsidewalk_blockedtype,bikepath_blockedtype,name,shortname,fromname,fromshortname,toname,toshortname,length,isarterial,stmimpact_blockedtype,otherproviderimpact_blockedtype,reservedlane_blockedtype
```

## Fields, actual representations and application types

CSV itself stores text, not typed values. The following distinguishes observed representations from application choices.

| Source field(s) | Observed representation | Milestone-1 interpretation |
| --- | --- | --- |
| permits.`id` | String such as `69330262dee8ef001264a858` | Required opaque `String`; parent join key. Its apparent hex format is not a parsing rule. |
| permits.`permit_permit_id` | String such as `OCC-2512VE04042693` | Required opaque `String`; displayed permit number, **not the join key**. |
| impacts.`id_request` | String such as `69330262dee8ef001264a858` | Required opaque `String`; exact lookup into permits.`id`. |
| permits.`boroughid` | Names such as `Ville-Marie`, `Verdun`, `St-Laurent` | Required human-readable `String`; despite `id` in its name it is not parsed as a numeric ID. |
| impacts.`streetid`, `name` | Names such as `rue Ontario Est `, often with trailing spaces | Both required. Raw `streetid` is retained exactly; `name` is trimmed for display/search. Neither is an impact ID. |
| impacts.`fromname`, `toname` | Intersection street labels or blank | Optional strings; describe the segment, not extra independent impact rows. |
| impacts.`shortname`, `fromshortname`, `toshortname` | Abbreviated labels or blank | Preserved in raw data, not used for joining or searching. |
| permits.`duration_start_date`, `duration_end_date` | All observed values `yyyy-MM-dd'T'HH:mm:ss'Z'` | Required offset date-times, parsed to `Instant`; end must not precede start. Other valid ISO-8601 offsets are accepted. |
| permits.`load_date` | Same UTC timestamp form | Optional `Instant` when present/nonblank; invalid present value is an error. Meaning/freshness is not independently verified. Never retrieval time. |
| permits.`currentstatus`, `reason_category` | French descriptions | Optional report strings; not enums hard-coded to one snapshot. |
| impacts.`streetimpacttype`, `sidewalk_blockedtype`, `bikepath_blockedtype` | French categories, e.g. `Voie de stationnement obstruée`, `Barré`, `Aucun impact / non applicable` | Optional report strings. Blank is not assumed to mean no obstruction. |
| permits.`contractnumber`, `permitcategory`, `occupancy_name`, `submittercategory`, `organizationname` | Text, including accents, commas, quotes/newlines and blanks | Raw preservation only; no field-specific interpretation. |
| permits.`duration_days_*_active`, `duration_days_*_all_day_round` | `t` / `f` | Raw preservation only. Daily schedules are not evaluated. |
| permits.`duration_days_*_start_time`, `duration_days_*_end_time` | `HH:mm`, e.g. `07:30`, or blank | Raw preservation only. The report's permit interval is not a claim of continuous work. |
| permits.`longitude`, `latitude` | Decimal text, e.g. `-73.57532216878346`, `45.465649419534` | Raw preservation only; no coordinates or routing model. |
| impacts.`streetimpactwidth` | Category text, e.g. `0-3 mètres` | Raw preservation only; not treated as a decimal width. |
| impacts.`nbfreeparkingplace`, `length`, `isarterial` | Examples `0`, `61.37`, `t`/`f` | Raw preservation only; no semantic validation or use as identity. |
| impacts.`backsidewalk_blockedtype`, `stmimpact_blockedtype`, `otherproviderimpact_blockedtype`, `reservedlane_blockedtype` | French impact categories | Raw preservation only; omitted from the basic report. |

Only the required subset and fields actually used by this milestone receive semantic validation. Every parsed row must still have the header's field count. Extra columns are retained, and duplicate comparisons include their exact parsed values. This allows benign additions without pretending that unmodeled content has been validated.

## Representative joined observation

The first impact row links to this permit (values copied from the supplied files):

| Field | Value |
| --- | --- |
| permits.`id` = impacts.`id_request` | `69330262dee8ef001264a858` |
| Permit number / borough | `OCC-2512VE04042693` / `Ville-Marie` |
| Start / end | `2025-12-04T19:00:00Z` / `2028-09-30T19:59:59Z` |
| `load_date` | `2025-12-07T00:01:35Z` |
| `streetid` and `name` | `rue Ontario Est ` (a trailing space is present) |
| Segment | `rue Saint-Hubert ` → `rue Saint-Christophe ` |
| `streetimpacttype` | `Voie de stationnement obstruée` |

This is an observation from the uploaded snapshot, not a promise that work is active today. Additional complete representative rows and all per-column blank counts are in [observed-snapshot-profile.json](observed-snapshot-profile.json).

## Uniqueness and join findings

| Measurement | Observed result | What it does **not** establish |
| --- | --- | --- |
| Unique permits.`id` | 1,811 / 1,811 | Stability, reuse or reassignment across days. |
| Unique permits.`permit_permit_id` | 1,811 / 1,811 | That this field is an authoritative foreign key. |
| Unique impacts.`id_request` | 1,655 / 1,958 rows | It is intentionally not a unique impact identifier. |
| Distinct impacts.`streetid` | 834 | Street or impact identity across snapshots. |
| Explicit unique impact ID column | **None** | No synthetic composite key is promoted to a source identity. |
| Duplicate `(id_request, streetid)` pairs | 0 | Future uniqueness of this pair; multiple segments can still be valid. |
| `streetid` equals `name` | Every impact in this pair | A permanent guarantee that they will remain interchangeable. |
| Unmatched impact references | 0 | Transactional synchronization of independently published resources. |
| Permits with no impact | 156 | That they are invalid or irrelevant outside a street report. |
| Permits with more than one impact | 235; maximum 3 | A future upper bound on impact count. |

All valid one-to-many impacts are preserved by the join. In a future file, an exact duplicate permit becomes a warning and one model; a conflicting duplicate `id` rejects the entire candidate. Identical impact rows are warned about but both retained because there is no proven unique impact key. Reused permit numbers across different request IDs are warned about but kept. These are **project policies**, not asserted City guarantees.

## Missing values and borough labels

Blank counts use empty/whitespace-only cell values, not invented sentinels:

| Resource / field | Blank data records |
| --- | --- |
| permits.`contractnumber` | 1,171 |
| permits.`submittercategory` | 71 |
| permits.`organizationname` | 161 |
| Each weekday Monday–Friday `start_time` / `end_time` column | 1,011 per column |
| Saturday `start_time` / `end_time` | 1,741 per column |
| Sunday `start_time` / `end_time` | 1,766 per column |
| impacts.`fromname`, `fromshortname` | 11 each |
| impacts.`toname`, `toshortname` | 8 each |
| Every other field in each file | 0 |

No required join/name/date field was blank in this observed pair. All 5,433 permit timestamp cells parsed as offset date-times; no reversed permit interval was found. Observed `load_date` values range from `2024-10-29T19:06:02Z` to `2026-11-01T00:01:55Z`. That range must not be treated as a download date or as independently verified edit history.

There are 19 distinct borough names. Their literal spellings are listed in the JSON profile. In particular `St-Laurent`, `Rosemont-La Petite-Patrie` and `Villeray-Saint-Michel-Parc-Extension` are source labels; the program does not invent aliases or numeric borough codes. Borough information comes from the joined permit, not an impact column.

## Assumptions to revisit with later snapshots

1. Whether request `id` and permit numbers persist, change or get reused; one snapshot cannot test this.
2. Whether impacts gain a documented identity. Record numbers and row hashes are diagnostics/observations only, not stable keys.
3. Whether the two resources represent the same refresh. An unmatched future reference rejects the candidate instead of silently discarding the row.
4. Whether headers, UTF-8 encoding, timestamp forms, borough labels or missing-value conventions change. The validator must fail visibly if required data no longer satisfies its contract.
5. Whether `load_date` means creation, extraction, update or something else. Do not use it to announce a change until its semantics are established.
6. Whether an empty feed is legitimate. The current conservative rule rejects header-only resources; overriding it requires a deliberate contract change.
7. Whether source rows are complete and accurately reflect announced/actual work. This project does not independently verify on-street conditions.

No identifier stability, historical change or live-download success is claimed.

## Milestone 2 supplement

The observed schema, validation, duplicate policy and provenance above remain unchanged. Explicit comparison of two supplied valid inputs is now implemented; its limited meaning and identity rules are documented in [comparison.md](comparison.md). Raw values for the eight specified impact comparison fields are retained separately so comparison does not inherit display trimming. The original display models and local-file report behavior are preserved. No additional real City snapshot or longitudinal identity evidence has been obtained.
