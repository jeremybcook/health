# Health

Local-first weight dashboard. The React frontend reads weight history from a Spring Boot backend, which stores data in SQLite and can sync with Garmin.

## Features

- View the latest measurement and filter, sort, and chart weight history.
- Switch between pounds and kilograms; the dashboard remembers your choice.
- Optionally sync new measurements from Garmin and see the last successful sync.

![Health dashboard with fictional demo data](docs/images/health-dashboard.png)

## Technology

React, TypeScript, Vite, Java, Spring Boot, and SQLite.

## Getting started

The project requires JDK 21 or newer, Maven, Node.js 22.12 or newer, npm, and an existing SQLite database with a weights table. Backend dependencies are hosted on GitHub Packages and require authentication. See the [backend guide](backend/README.md) and [frontend guide](frontend/README.md) for setup and run instructions.

Garmin sync is disabled by default and requires an API key and a database migration. The backend binds to loopback by default; it has no application login and should not be exposed to a network without additional security.

## Full Garmin history

Garmin Connect's app and website generally show only about the most recent
year of weight history. This dashboard can display your full history, but the
older records must first be obtained through a full data export from Garmin
and imported into the dashboard's SQLite database. Without that initial
export and import, the dashboard can show only the measurements already in
the database. See the [backend guide](backend/README.md) for database and
import details.

For screenshots and demos, generate a separate database of fictional data as
described in the [backend guide](backend/README.md#fictional-demo-database).

## Checks

- Backend: run `mvn test` from `backend`. Tests use temporary SQLite databases.
- Frontend: run `npm run build` and `npm run lint` from `frontend`.

GitHub Actions builds and tests the backend with Java 21 and 25. Sync imports prevent duplicate sample IDs and commit new records and the last-success timestamp together.

## Architecture

```mermaid
flowchart TD
    accTitle: Health weight data flow
    accDescr: The dashboard uses separate weight and sync controllers. Weight reads and sync imports use the weight service and repository. A sync metadata repository stores the last successful sync time. A separate local import loads an export directly into SQLite.
    Dashboard["React dashboard"]
    subgraph Backend["Spring Boot backend"]
        WeightController["Weight controller"]
        WeightService["Weight service"]
        WeightRepository["Weight repository"]
        SyncController["Sync controller"]
        SyncService["Sync service"]
        SyncWorker["Garmin sync worker"]
        SyncRepository["Sync metadata repository"]
    end
    Database[("SQLite database")]
    Garmin["Garmin Connect API"]
    Export["Garmin JSON export"]

    Dashboard -->|"requests weight history"| WeightController
    WeightController -->|"reads weights"| WeightService
    WeightService -->|"reads and inserts"| WeightRepository
    WeightRepository -->|"SQL"| Database
    Dashboard -->|"starts sync and checks status"| SyncController
    SyncController -->|"starts sync and reads status"| SyncService
    SyncController -->|"reads last success"| SyncRepository
    SyncService -->|"runs sync"| SyncWorker
    SyncWorker -->|"fetches weights"| Garmin
    SyncWorker -->|"imports weights"| WeightService
    WeightService -->|"records sync success"| SyncRepository
    SyncRepository -->|"SQL"| Database
    Export -->|"local initial import"| Database
```

Sync is optional and can also be started from the command line. The separate
initial export import writes directly to an existing, empty weights table.
