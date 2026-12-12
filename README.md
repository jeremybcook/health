# Health

Local-first weight dashboard. The React frontend reads weight history from a Spring Boot backend, which stores data in SQLite and can sync with Garmin.

See the [backend guide](backend/README.md) and [frontend guide](frontend/README.md) for setup.

## Architecture

```mermaid
flowchart TD
    accTitle: Health weight data flow
    accDescr: The dashboard reads weights through the backend. Optional Garmin sync saves weights through the same service and repository. A separate local import loads an export directly into SQLite.
    Dashboard["React dashboard"]
    subgraph Backend["Spring Boot backend"]
        WeightAPI["Weight API"]
        Sync["Garmin sync"]
        DataAccess["Weight service and repository"]
    end
    Database[("SQLite database")]
    Garmin["Garmin Connect API"]
    Export["Garmin JSON export"]

    Dashboard -->|"requests weight history"| WeightAPI
    WeightAPI -->|"reads weights"| DataAccess
    Dashboard -->|"starts sync and checks status"| Sync
    Sync -->|"fetches weights"| Garmin
    Sync -->|"imports validated weights"| DataAccess
    DataAccess -->|"reads and writes"| Database
    Export -->|"local initial import"| Database
```

Sync is optional and can also be started from the command line. The separate
initial export import writes directly to an existing, empty weights table.
