# Health backend

Spring Boot backend for the health application. Requires JDK 21 or newer and
Maven. Weight endpoints are read-only; Garmin sync is explicitly enabled.

## Building

The Garmin client and its dependencies are downloaded from GitHub Packages;
building and installing the libraries locally is not required. GitHub Packages
requires authentication even for public packages. Set the
`GITHUB_PACKAGES_TOKEN` environment variable to a GitHub personal access token
(classic) with `read:packages` access, and configure Maven 3.10 or newer in
`~/.m2/settings.xml` with a server for each repository:

```xml
<settings xmlns="http://maven.apache.org/SETTINGS/1.3.0">
  <servers>
    <server>
      <id>github-client-garmin</id>
      <username>YOUR_GITHUB_USERNAME</username>
      <password>${env.GITHUB_PACKAGES_TOKEN}</password>
      <repositoryOrigins>
        <repositoryOrigin>https://maven.pkg.github.com</repositoryOrigin>
      </repositoryOrigins>
    </server>
    <!-- Repeat the server entry for github-client-http and github-java-libraries. -->
  </servers>
</settings>
```

Merge these entries into existing settings rather than replacing them, and do
not put the token itself in the file. From the `health/backend` directory:

```shell
mvn verify
```

GitHub Actions also builds and tests the backend on Java 21 and 25 for pushes
and pull requests to `main`. It does not publish or deploy the application.

## Weight data access

`WeightService` provides lookup by `sample_pk`, the latest
measurement, and a timestamp range. Ranges use UTC epoch milliseconds, with
an inclusive start and exclusive end. Results are ordered by timestamp and
sample ID; the latest measurement uses the highest sample ID to break timestamp
ties. `Weight` preserves the database's gram and percentage units and nullable
measurements.

The sync inserts new sample IDs without ever changing existing records. Its
database writes and last-success metadata are transactional. The existing
weights table is the baseline; migrations are explicit and never run on startup.

Set `HEALTH_DB_URL` to a SQLite JDBC URL for an existing database. Use SQLite's
`mode=rw` to prevent accidentally creating an empty database. From this folder,
in PowerShell:

```powershell
$dbUri = [System.Uri]::new((Resolve-Path .\health.db).Path).AbsoluteUri
$env:HEALTH_DB_URL = "jdbc:sqlite:$dbUri`?mode=rw"
mvn spring-boot:run
```

When opening the parent `git` folder in VS Code, select **Health API (local,
read-only database)** for read-only access. After applying the migration below,
select **Health API (local, sync enabled)** to enable the dashboard button.
Set `GARMIN_PERSONAL_API_KEY` in the environment inherited by VS Code; never
put it in launch settings or source code. Restart VS Code if its environment
does not contain the variable.

The database path is configurable and is not embedded in the application.
Spring SQL initialization is disabled; the application does not create or
modify the database schema on startup. The HTTP server binds to loopback only
by default so personal health data is not exposed to the network.

Run `mvn test` to test against temporary SQLite databases. Tests do not use
the personal database.

## Fictional demo database

For screenshots and demos, generate 180 days of fictional measurements with
Python 3. From the repository root:

```powershell
python .\scripts\create_demo_db.py
```

This creates `data/demo/health-demo.db`, separate from personal data and ignored
by Git. It refuses to overwrite an existing file. To regenerate it, first stop
the application and remove that specific demo database, or choose a new path
with `--output`.

Stop any running backend first. In a backend terminal started at the repository
root, use the generated database in read-only mode and explicitly disable web
sync, even if it is enabled in your normal environment:

```powershell
Set-Location .\backend
$dbUri = [System.Uri]::new((Resolve-Path ..\data\demo\health-demo.db).Path).AbsoluteUri
$env:HEALTH_DB_URL = "jdbc:sqlite:$dbUri`?mode=ro"
$env:HEALTH_SYNC_ENABLED = "false"
mvn spring-boot:run
```

Start the frontend as described in its [guide](../frontend/README.md). These
environment variables apply to this terminal and its child processes; use a
separate terminal or reset them when returning to your personal database. Do
not run the Garmin command-line import against the demo database.

## Weight API

The read-only API is available at `http://localhost:8080`:

```text
GET /api/weights/latest
GET /api/weights?from=2026-11-01T00:00:00Z&to=2026-12-01T00:00:00Z
```

The range endpoint requires ISO-8601 instants with a timezone. `from` is
inclusive and `to` is exclusive. Values must have millisecond precision;
invalid or missing values return HTTP 400.
Results are ordered by timestamp and sample ID, and returned measurements use
the field names and units of the `Weight` model (for example, `weightGrams`).
The latest endpoint returns HTTP 404 when the database has no measurements.
These endpoints do not modify stored data.

The API allows browser requests from `http://localhost:5173`, Vite's default
development origin. Set `HEALTH_FRONTEND_ORIGIN` if Vite uses a different
origin. The sync endpoint additionally requires this exact Origin and a
per-server token. Web sync is disabled by default; enable it with
`HEALTH_SYNC_ENABLED=true` only when using a writable database. Do not expose
the server on a network interface without adding authentication and transport
security for the personal health data.

## Garmin weight sync

Sync is explicitly invoked from the dashboard or a separate command, never on
server startup. The dashboard shows the last successful sync, including runs
with no new records. Failed syncs and dry runs do not change that timestamp.
The backend runs one sync at a time; the CLI and dashboard coordinate through a
lock file beside the SQLite database. Do not delete the lock file during a sync.

### One-time migration

Before the first import or dashboard sync, stop the backend and other database
writers and make a SQLite-consistent backup (for example with SQLite's backup
API). Keep the backup until you have verified it and the migration. With
`HEALTH_DB_URL` set to the existing database in `mode=rw`, run from this folder:

```powershell
mvn spring-boot:run "-Dstart-class=io.github.jeremybcook.health.sync.SyncSchemaMigrationApplication"
```

Migration `001_sync_metadata` records its version in `schema_migrations`, adds
`sync_metadata`, and leaves the existing weights table unchanged. It can be
rerun safely. It does not create an initial weights schema.

### Credentials and command-line sync

Build the backend as described above. Set `HEALTH_DB_URL` as above and provide
the Garmin personal API key in `GARMIN_PERSONAL_API_KEY` (never put it in
source or command arguments).

From the backend folder, preview the sync, then explicitly import when ready:

```powershell
mvn spring-boot:run "-Dstart-class=io.github.jeremybcook.health.sync.GarminWeightSyncApplication" "-Dspring-boot.run.arguments=--dry-run"
mvn spring-boot:run "-Dstart-class=io.github.jeremybcook.health.sync.GarminWeightSyncApplication" "-Dspring-boot.run.arguments=--import"
```

The job requests `/weight/range` with `includeAll=true` in consecutive 30-day
windows. It starts 30 days before the latest saved measurement and ends today
in the Garmin account's time zone. If the table is empty, it starts on
2020-01-01. Set `HEALTH_GARMIN_ZONE` (default `America/Los_Angeles`) or
`HEALTH_GARMIN_FIRST_DATE` (default `2020-01-01`, used only for an empty table)
to change these settings. The first date must precede all desired history.
An entry arriving more than 30 days before the latest saved measurement is not
automatically picked up.

The response must contain every daily entry and each entry's `samplePk`,
`timestampGMT`, and whole-number weight in grams. A single-entry summary may
use `latestWeight` when `allWeightMetrics` is empty. Incomplete responses or
failed requests abort the job before writes. The API's `date` value is stored
as its local epoch-millisecond value in `local_timestamp`. The dry run fetches
and validates the same data but makes no database writes; its count is a preview
and may differ if another process writes concurrently. Both commands require
network access and make real Garmin requests. Error responses can contain
sensitive data; take care when sharing logs.
