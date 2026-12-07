# StreetWatch Montréal

[![Java CI](https://github.com/josh-gedeon/streetwatch-montreal/actions/workflows/ci.yml/badge.svg)](https://github.com/josh-gedeon/streetwatch-montreal/actions/workflows/ci.yml)

A Java desktop and command-line application for exploring, validating, and comparing Montréal roadwork datasets using municipal open data.

## Desktop Application

![StreetWatch Montréal desktop interface](docs/streetwatch-desktop.png)

Example search for rue Ontario Est in Ville-Marie using the included municipal datasets.

| Dataset metric | Result |
|---|---:|
| Roadwork permits | 1,811 |
| Street-impact records | 1,958 |
| Matching impacts | 11 |
| Automated tests | 172 |

## Features

- **Desktop interface:** Java Swing application with file selection, street searches, borough filtering, and diagnostic messages.
- **Command-line interface:** Search, save, and compare local roadwork datasets.
- **Data validation:** Detect malformed CSV records, invalid values, and unmatched permit references.
- **Dataset integration:** Join roadwork permits and street impacts using exact permit identifiers.
- **Watchlists:** Save reusable street searches in local text files.
- **Snapshot comparison:** Identify added, removed, modified, and unchanged permit records across supplied datasets.
- **Safe persistence:** Save validated datasets in ZIP archives with SHA-256 integrity checks.

## Technical Stack

| Technology | Purpose |
|---|---|
| Java 17 | Application logic |
| Java Swing | Desktop interface |
| Apache Commons CSV | CSV parsing |
| Maven | Build and dependency management |
| JUnit 5 | Automated testing |
| GitHub Actions | Continuous integration |

## Getting Started

### Requirements

- JDK 17 or newer
- Apache Maven
- Git

### Clone and build

```bash
git clone https://github.com/josh-gedeon/streetwatch-montreal.git
cd streetwatch-montreal
mvn -B clean verify
```

### Launch the desktop application

```bash
java -cp target/streetwatch.jar ca.streetwatch.DesktopMain
```

Select the two CSV files located in `data/observed-2026-11-02/`, enter a street name and optionally a borough, then click Search.

### Run from the command line

```bash
java -jar target/streetwatch.jar \
  --permits data/observed-2026-11-02/entraves-travaux-en-cours.csv \
  --impacts data/observed-2026-11-02/impacts-entraves-travaux-en-cours.csv \
  --street "rue Ontario Est" \
  --borough "Ville-Marie"
```

Display all available options:

```bash
java -jar target/streetwatch.jar --help
```

## Engineering Highlights

- Hash-map-based dataset joins with expected linear matching complexity.
- Duplicate-preserving comparison using maps and queues.
- Separation of data models, validation, reporting, persistence, and interface components.
- Background processing with SwingWorker to keep the interface responsive.
- Snapshot validation and atomic file replacement.
- Automated tests covering normal operations, invalid inputs, edge cases, and desktop functionality.

## Testing and Verification

The final application passed 172 automated tests during local verification.

Run the test suite:

```bash
mvn test
```

GitHub Actions automatically builds and tests the application on Java 17.

## Documentation

- [Data contract and validation](docs/data-contract.md)
- [Dataset comparison rules](docs/comparison.md)
- [Real-world dataset verification](docs/real-data-verification.md)
- [Development and verification history](docs/verification.md)

## Scope and Limitations

StreetWatch compares supplied local datasets. It does not automatically download data, monitor live roadwork, send notifications, or establish whether construction is currently active.

## Data Attribution

Municipal data provided by [Ville de Montréal — Entraves et travaux en cours](https://donnees.montreal.ca/dataset/info-travaux), licensed under [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/).

The original CSV files are included unchanged. Application reports transform their contents through validation, filtering, joining, and comparison. No municipal endorsement is implied.

## About

A personal software engineering project by Joshua Gedeon, Computer Science and Artificial Intelligence student at McGill University, exploring data processing, Java desktop development, data structures, and automated testing.
