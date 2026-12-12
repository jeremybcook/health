# Health

Local-first weight dashboard. The React frontend reads weight history from a Spring Boot backend, which stores data in SQLite and can sync with Garmin.

See the [backend guide](backend/README.md) and [frontend guide](frontend/README.md) for setup.

## Architecture

### System Context

<!-- mermaid-checked: no \n, no em-dash/en-dash, no {} in labels, subgraphs are id["label"], arrows are -->|"label"|, all subgraphs closed by end, ids unique -->
```mermaid
flowchart LR
    ContextUser(("You"))
    HealthSystem["Health"]
    GarminConnect["Garmin Connect"]

    ContextUser -->|"views weight history"| HealthSystem
    HealthSystem -->|"syncs weights"| GarminConnect
```

### Containers

<!-- mermaid-checked: no \n, no em-dash/en-dash, no {} in labels, subgraphs are id["label"], arrows are -->|"label"|, all subgraphs closed by end, ids unique -->
```mermaid
flowchart LR
    ContainerUser(("You"))
    subgraph HealthBoundary["Health"]
        ReactApp["React app"]
        HealthBackend["Spring Boot backend"]
        HealthDatabase[("SQLite file")]
    end
    ExternalGarmin["Garmin Connect API"]

    ContainerUser -->|"uses"| ReactApp
    ReactApp -->|"HTTP"| HealthBackend
    HealthBackend -->|"reads and writes"| HealthDatabase
    HealthBackend -->|"optional weight sync"| ExternalGarmin
```
