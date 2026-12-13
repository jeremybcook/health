# Health

Local-first weight dashboard. The React frontend reads weight history from a Spring Boot backend, which stores data in SQLite and can sync with Garmin.

See the [backend guide](backend/README.md) and [frontend guide](frontend/README.md) for setup.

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
