import argparse
import math
import sqlite3
from contextlib import closing
from datetime import datetime, time, timedelta, timezone
from pathlib import Path


DEFAULT_OUTPUT = Path(__file__).resolve().parent.parent / "data" / "demo" / "health-demo.db"


def create_database(output: Path) -> None:
    output.parent.mkdir(parents=True, exist_ok=True)
    with output.open("xb"):
        pass

    last_date = datetime.now(timezone.utc).date() - timedelta(days=1)
    with closing(sqlite3.connect(output)) as db, db:
        db.executescript("""
            CREATE TABLE weights (
                sample_pk INTEGER PRIMARY KEY,
                timestamp_gmt INTEGER NOT NULL,
                local_timestamp INTEGER,
                weight_g INTEGER NOT NULL,
                bmi REAL,
                body_fat_pct REAL,
                body_water_pct REAL,
                bone_mass_g INTEGER,
                muscle_mass_g INTEGER,
                physique_rating INTEGER,
                visceral_fat INTEGER,
                metabolic_age REAL,
                weight_delta_g REAL
            );
            CREATE TABLE schema_migrations (version TEXT PRIMARY KEY NOT NULL);
            CREATE TABLE sync_metadata (name TEXT PRIMARY KEY NOT NULL, completed_at TEXT NOT NULL);
            INSERT INTO schema_migrations (version) VALUES ('001_sync_metadata');
        """)
        previous_weight = None
        for day in range(180):
            date = last_date - timedelta(days=179 - day)
            timestamp = int(datetime.combine(date, time(12), timezone.utc).timestamp() * 1000)
            weight = round(82500 - day * 18 + 350 * math.sin(day / 5))
            db.execute("""
                INSERT INTO weights (
                    sample_pk, timestamp_gmt, weight_g, bmi, body_fat_pct, body_water_pct,
                    bone_mass_g, muscle_mass_g, physique_rating, visceral_fat, metabolic_age,
                    weight_delta_g
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """, (
                date.toordinal(), timestamp, weight, round(weight / 1000 / (1.78 ** 2), 1),
                round(22 - day * 0.008 + 0.3 * math.sin(day / 9), 1),
                round(54 + day * 0.006 + 0.3 * math.sin(day / 11), 1),
                3100, 34000, 5, 8, 40.0,
                None if previous_weight is None else weight - previous_weight,
            ))
            previous_weight = weight


def main() -> None:
    parser = argparse.ArgumentParser(description="Create a fictional Health demo database.")
    parser.add_argument("--output", type=Path, default=DEFAULT_OUTPUT, help="New database path; must not exist.")
    args = parser.parse_args()
    try:
        create_database(args.output)
    except FileExistsError:
        parser.error(f"Refusing to overwrite existing file: {args.output}")
    print(f"Created fictional demo database: {args.output.resolve()}")


if __name__ == "__main__":
    main()
