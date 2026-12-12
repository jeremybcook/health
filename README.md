# Health

Local-first weight dashboard. The React frontend reads weight history from a Spring Boot backend, which stores data in SQLite and can sync with Garmin.

See the [backend guide](backend/README.md) and [frontend guide](frontend/README.md) for setup.

## Architecture

```mermaid
flowchart TD
    accTitle: Health weight data flow
    accDescr: The dashboard reads weights from SQLite through the weight API. An optional sync fetches Garmin weights, validates them, and stores new records in SQLite.
    Dashboard["React dashboard"]
    WeightAPI["Spring Boot weight API"]
    Sync["Spring Boot sync"]
    Database[("SQLite database")]
    Garmin["Garmin Connect API"]

    Dashboard -->|"requests weight history"| WeightAPI
    WeightAPI -->|"reads measurements"| Database
    Dashboard -->|"starts sync and checks status"| Sync
    Sync -->|"fetches weights"| Garmin
    Sync -->|"validates and stores new measurements"| Database
```

Sync is optional and can also be started from the command line.
