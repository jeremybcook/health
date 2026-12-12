# Health

Health is a local-first weight history dashboard. The React frontend reads weight data through a Spring Boot API, with optional Garmin synchronization into a local SQLite database.

For setup and operating instructions, see the [backend guide](backend/README.md) and [frontend guide](frontend/README.md).

## Application Architecture

<!-- mermaid-checked: no \n, no em-dash/en-dash, no {} in labels, subgraphs are id["label"], arrows are -->|"label"|, all subgraphs closed by end, ids unique -->
```mermaid
flowchart TD
    subgraph PresentationLayer["Presentation"]
        Dashboard["React dashboard"]
    end
    subgraph ApplicationLayer["Application"]
        Api["Spring Boot REST API"]
        Sync["Garmin sync pipeline"]
        SyncCli["Explicit sync command"]
        MigrationCli["Schema migration command"]
    end
    subgraph StorageLayer["Local storage"]
        Database[("SQLite database")]
    end
    subgraph ExternalLayer["External service"]
        GarminApi["Garmin Connect Personal API"]
    end

    Dashboard -->|"HTTP requests for history and sync"| Api
    Api -->|"read measurements"| Database
    Api -->|"start and report web sync"| Sync
    SyncCli -->|"run explicit import or preview"| Sync
    Sync -->|"read and store measurements"| Database
    Sync -->|"authenticate and fetch weights"| GarminApi
    GarminApi -->|"weight records"| Sync
    MigrationCli -->|"apply versioned schema change"| Database
```

### Technology Stack Summary

| Layer | Technology | Version | Purpose |
|---|---|---:|---|
| Frontend | React | `^19.3.1` | Dashboard UI |
| Frontend | TypeScript | `~7.0.2` | Frontend implementation |
| Frontend tooling | Vite | `^8.4.0` | Development server and frontend build |
| Backend | Java | 21 | Backend runtime |
| Backend | Spring Boot | 4.2.0 | REST API and application services |
| Persistence | SQLite JDBC | 3.50.3.0 | Local database access |
| Garmin integration | Garmin client | 0.1.0 | Authentication and weight API requests |

### Data Storage & External Services

The backend uses an existing SQLite database configured with `HEALTH_DB_URL`. It stores weight measurements and sync metadata; schema changes are explicit, not applied automatically at startup. Garmin synchronization calls the Garmin Connect Personal API using a key supplied through `GARMIN_PERSONAL_API_KEY`.

### Key Architectural Decisions

- The backend binds to loopback by default. Web synchronization is disabled by default and requires explicit configuration; the dashboard sync endpoint also checks the configured origin and a per-server token.
- Garmin synchronization can be explicitly started from the dashboard or command line. A shared lock prevents concurrent web and CLI syncs.
- Weight imports are idempotent by Garmin sample ID, and successful import data and sync time are committed transactionally.

## Component Relationships

<!-- mermaid-checked: no \n, no em-dash/en-dash, no {} in labels, subgraphs are id["label"], arrows are -->|"label"|, all subgraphs closed by end, ids unique -->
```mermaid
flowchart LR
    subgraph cPresentationLayer["Presentation"]
        cDashboard["React dashboard"]
        cWeightClient["Weight API client"]
        cSyncClient["Sync API client"]
    end
    subgraph cHttpLayer["HTTP API"]
        cWeightController["WeightController"]
        cSyncController["SyncController"]
        cCors["CORS configuration"]
    end
    subgraph cServiceLayer["Application services"]
        cWeightService["WeightService"]
        cSyncCoordinator["SyncCoordinator"]
        cGarminSync["GarminWeightSync"]
    end
    subgraph cEntryLayer["Command line"]
        cSyncCli["Sync command"]
        cMigrationCli["Schema migration command"]
    end
    subgraph cPersistenceLayer["Persistence and coordination"]
        cWeightRepository["WeightRepository"]
        cMetadataRepository["SyncMetadataRepository"]
        cSyncLock["SyncLock"]
        cDatabase[("SQLite database")]
        cLockFile[("Sync lock file")]
    end

    cDashboard -->|"uses"| cWeightClient
    cDashboard -->|"uses"| cSyncClient
    cWeightClient -->|"HTTP GET"| cWeightController
    cSyncClient -->|"HTTP GET and POST"| cSyncController
    cWeightController -->|"queries"| cWeightService
    cSyncController -->|"starts sync and reads status"| cSyncCoordinator
    cSyncController -->|"reads last success"| cMetadataRepository
    cCors -.->|"CORS policy"| cWeightController
    cCors -.->|"CORS policy"| cSyncController
    cSyncCoordinator -->|"guards execution"| cSyncLock
    cSyncCoordinator -->|"runs sync"| cGarminSync
    cSyncCoordinator -->|"checks metadata"| cMetadataRepository
    cSyncCli -->|"guards execution"| cSyncLock
    cSyncCli -->|"runs sync"| cGarminSync
    cMigrationCli -->|"guards migration"| cSyncLock
    cMigrationCli -->|"applies schema change"| cDatabase
    cGarminSync -->|"imports records"| cWeightService
    cWeightService -->|"reads and inserts"| cWeightRepository
    cWeightService -->|"records successful sync"| cMetadataRepository
    cWeightRepository -->|"SQL"| cDatabase
    cMetadataRepository -->|"SQL"| cDatabase
    cSyncLock -->|"creates beside database"| cLockFile
```

### Component Inventory

| Component | Layer | Type | Responsibility |
|---|---|---|---|
| React dashboard | Presentation | UI | Displays latest weight, history, charts, and sync controls |
| Weight API client | Presentation | HTTP client | Loads latest and date-filtered weight records |
| Sync API client | Presentation | HTTP client | Reads sync status and requests a web sync |
| WeightController | HTTP API | REST controller | Serves read-only latest and date-range endpoints |
| SyncController | HTTP API | REST controller | Serves sync status and accepts guarded sync requests |
| CORS configuration | HTTP API | Web configuration | Restricts browser API access to the configured frontend origin |
| WeightService | Application services | Service | Reads measurements and transactionally imports new records |
| SyncCoordinator | Application services | Service | Runs enabled web syncs asynchronously and reports status |
| GarminWeightSync | Application services | Integration service | Fetches, validates, maps, and imports Garmin measurements |
| Sync command | Command line | Application entry point | Runs an explicit Garmin preview or import |
| Schema migration command | Command line | Application entry point | Applies the versioned sync metadata migration |
| WeightRepository | Persistence | Repository | Queries and inserts SQLite weight records |
| SyncMetadataRepository | Persistence | Repository | Reads and records the last successful sync time |
| SyncLock | Coordination | File lock | Prevents overlapping sync or migration operations |
| SQLite database | Persistence | Data store | Stores weights and sync metadata |
| Sync lock file | Coordination | Lock file | Coordinates exclusive operations for the database |
