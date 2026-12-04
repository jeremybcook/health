# Health frontend

React and TypeScript frontend for the health application. Requires Node.js
22.12 or newer and npm.

## Run locally

Start the backend in one terminal from `health/backend`, with `HEALTH_DB_URL`
configured as described in the [backend README](../backend/README.md):

```powershell
mvn spring-boot:run
```

In another terminal:

```powershell
Set-Location .\health\frontend
npm.cmd install
npm.cmd run dev
```

Open the local URL printed by Vite (by default `http://localhost:5173`). The
frontend requests the API at `http://127.0.0.1:8080`. Override that address by
setting `VITE_API_BASE_URL` before starting Vite. The backend must allow the
frontend's exact origin through `HEALTH_FRONTEND_ORIGIN` if Vite is configured
to use a different host or port.

When the parent `git` folder is open in VS Code, select **Health frontend
(Vite)** in Run and Debug to start the frontend. Install dependencies first
if needed. This entry requires port 5173 to be free rather than silently using
another port. Start one of the Health API launch configurations separately.
Stop the frontend from the debug toolbar when finished.

The dashboard displays the latest available measurement and a date-filtered
history. Date filters use the browser's local calendar; the API request sends
the corresponding timezone-qualified instants. Displayed measurement times
are rendered in the browser's local timezone. The grid does not edit records.
With backend web sync enabled and the sync metadata migration applied, use
**Sync Garmin** to import new measurements and refresh the dashboard. The
displayed time is the last successful sync in the browser's local timezone.
Select a history column header to sort ascending or descending; missing values
remain at the end. Sorting happens in the browser.
The chart uses the same date-filtered records, plotted chronologically regardless
of table sort order. Select weight, BMI, body fat, or body water; missing values
are omitted. Hover over a point to see its date and value.

Choose lbs or kg using the weight unit selector. The default is lbs, and the
choice is saved in browser local storage. The database and API continue to use
grams; conversion happens only in the dashboard.

Run `npm.cmd run build` to type-check and create a production build, and
`npm.cmd run lint` to run Oxlint.
