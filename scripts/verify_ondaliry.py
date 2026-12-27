"""Run from any directory with Python 3. No account or network required."""
import hashlib
import json
import sqlite3
import tempfile
import unittest
import xml.etree.ElementTree as XML
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]


class ForkContract(unittest.TestCase):
    def test_existing_database(self):
        schema = ROOT / "core/data/schemas/com.maxrave.data.db.MusicDatabase/29.json"
        self.assertEqual(hashlib.sha256(schema.read_bytes()).hexdigest(),
                         "dff5d3e9817e85c7036920f692b718830c063856dedc37ffb8c523f14ff29613")
        tables = {e["tableName"]: e["createSql"] for e in json.loads(schema.read_text())["database"]["entities"]}
        with tempfile.TemporaryDirectory() as directory:
            db = Path(directory) / "library.db"
            connection = sqlite3.connect(db)
            connection.execute("PRAGMA foreign_keys = ON")
            for name in ("song", "local_playlist", "pair_song_local_playlist"):
                connection.execute(tables[name].replace("${TABLE_NAME}", name))
            connection.execute("PRAGMA user_version = 29")
            connection.execute("INSERT INTO local_playlist(id,title,inLibrary,downloadState) VALUES (4,'Mix',1,0)")
            song = """INSERT INTO song(videoId,duration,durationSeconds,isAvailable,isExplicit,likeStatus,
                title,videoType,liked,totalPlayTime,downloadState,inLibrary) VALUES (?,'1:20',80,1,0,'','Song','ATV',1,42,0,1)"""
            add = "INSERT INTO pair_song_local_playlist(playlistId,songId,position,inPlaylist) VALUES (4,?,?,1)"
            connection.execute(song, ("old",))
            connection.execute(add, ("old", 0))
            connection.commit()
            connection.close()
            connection = sqlite3.connect(db)
            connection.execute("PRAGMA foreign_keys = ON")
            for i, key in enumerate(("local:sample", "spotify:track:sample"), 1):
                connection.execute(song, (key,))
                connection.execute(add, (key, i))
            connection.commit()
            connection.close()
            connection = sqlite3.connect(db)
            self.assertEqual(connection.execute("PRAGMA user_version").fetchone(), (29,))
            self.assertEqual(connection.execute("PRAGMA foreign_key_check").fetchall(), [])
            self.assertEqual(connection.execute("SELECT songId FROM pair_song_local_playlist ORDER BY position").fetchall(),
                             [("old",), ("local:sample",), ("spotify:track:sample",)])
            self.assertEqual(connection.execute("SELECT liked,totalPlayTime FROM song WHERE videoId='old'").fetchone(), (1, 42))
            connection.close()

    def test_no_original_updater(self):
        for module in ("androidApp", "composeApp", "core", "desktopApp"):
            for f in (ROOT / module).rglob("*.kt"):
                if "src" not in f.parts or "build" in f.relative_to(ROOT).parts:
                    continue
                text = f.read_text().lower()
                for marker in ("simpmusic/releases/latest", "api.github.com/repos/maxrave-dev/simpmusic/releases",
                               "checkforupdate", "fdroid.org/api/v1/packages/com.maxrave.simpmusic", "downloadapk("):
                    self.assertNotIn(marker, text, f"{marker} in {f}")

    def test_android_contract(self):
        app = ROOT / "androidApp"
        self.assertIn('applicationId = "com.ondaliry.music"', (app / "build.gradle.kts").read_text())
        manifest = (app / "src/main/AndroidManifest.xml").read_text()
        self.assertNotIn("REQUEST_INSTALL_PACKAGES", manifest)
        self.assertNotIn("MANAGE_EXTERNAL_STORAGE", manifest)
        self.assertIn("READ_MEDIA_AUDIO", manifest)
        self.assertIn('${applicationId}.FileProvider', manifest)
        res = app / "src/main/res"
        self.assertEqual(XML.parse(res / "values/app_name.xml").find("string").text, "Ondaliry Music")
        icons = list(res.glob("mipmap-anydpi*/ic_launcher*.xml"))
        self.assertGreaterEqual(len(icons), 6)
        for icon in icons:
            self.assertIsNotNone(XML.parse(icon).find("monochrome"))
        for variant, suffix in (("main", ""), ("debug", ".dev")):
            self.assertEqual(XML.parse(app / f"src/{variant}/res/values/app_name.xml").find("string").text, "Ondaliry Music")
            text = (app / f"src/{variant}/res/xml/shortcuts.xml").read_text()
            self.assertIn(f'targetPackage="com.ondaliry.music{suffix}"', text)
        self.assertIn("updates = none", (ROOT / "conveyor.conf").read_text())
        self.assertTrue((ROOT / "LICENSE").is_file())


if __name__ == "__main__":
    unittest.main(verbosity=2)
