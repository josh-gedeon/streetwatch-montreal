# One observed, user-supplied snapshot

The two CSVs in this directory are byte-for-byte copies of the user's original downloads. They were inspected on 2026-11-02. The directory name records that inspection date, **not** a verified download time. Retrieval time is unknown; there is no earlier or later snapshot here.

| File | Bytes | SHA-256 |
| --- | --- | --- |
| `entraves-travaux-en-cours.csv` | 803286 | `136ae49d4e98f9e0d28b77479a0359786c0eb11c1a21c6c07c59c5fe18111829` |
| `impacts-entraves-travaux-en-cours.csv` | 764116 | `d7ff423a4fa9fef031e28ad08c0af58ff981e323fdc8df77ef471afdf122e363` |

Data credit: **Ville de Montréal — Entraves et travaux en cours**, [source dataset](https://donnees.montreal.ca/dataset/info-travaux), [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/). These CSVs are unchanged. Reports and profiles elsewhere in the project are derived by joining, filtering, formatting or aggregating the data; no endorsement is implied.

These are not test fixtures. JUnit uses only the clearly labelled invented files under `src/test/resources/synthetic/`. See [the data contract](../../docs/data-contract.md) for exact URLs and limitations.
