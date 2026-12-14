import sqlite3
import subprocess
import sys
import tempfile
import unittest
from contextlib import closing
from datetime import datetime, timedelta, timezone
from pathlib import Path


SCRIPT = Path(__file__).with_name("create_demo_db.py")


class DemoDatabaseTest(unittest.TestCase):
    def test_creates_dashboard_data_and_empty_sync_metadata(self):
        with tempfile.TemporaryDirectory() as directory:
            output = Path(directory) / "demo.db"
            subprocess.run([sys.executable, str(SCRIPT), "--output", str(output)], check=True)
            with closing(sqlite3.connect(output.as_uri() + "?mode=ro", uri=True)) as db:
                count, first, latest = db.execute(
                    "SELECT COUNT(*), MIN(timestamp_gmt), MAX(timestamp_gmt) FROM weights"
                ).fetchone()
                self.assertEqual(count, 180)
                self.assertEqual(latest - first, 179 * 24 * 60 * 60 * 1000)
                self.assertGreater(latest, (datetime.now(timezone.utc) - timedelta(days=3)).timestamp() * 1000)
                self.assertEqual(db.execute("SELECT COUNT(*) FROM sync_metadata").fetchone()[0], 0)
                self.assertEqual(
                    db.execute("SELECT version FROM schema_migrations").fetchone()[0], "001_sync_metadata"
                )
                self.assertIsNotNone(db.execute(
                    "SELECT sample_pk, timestamp_gmt, local_timestamp, weight_g, bmi, body_fat_pct, "
                    "body_water_pct, bone_mass_g, muscle_mass_g, physique_rating, visceral_fat, "
                    "metabolic_age, weight_delta_g FROM weights ORDER BY timestamp_gmt DESC LIMIT 1"
                ).fetchone())

    def test_refuses_to_replace_existing_file(self):
        with tempfile.TemporaryDirectory() as directory:
            output = Path(directory) / "existing.db"
            output.write_bytes(b"existing file")
            result = subprocess.run(
                [sys.executable, str(SCRIPT), "--output", str(output)], capture_output=True, text=True
            )
            self.assertNotEqual(result.returncode, 0)
            self.assertIn("Refusing to overwrite", result.stderr)
            self.assertEqual(output.read_bytes(), b"existing file")


if __name__ == "__main__":
    unittest.main()
