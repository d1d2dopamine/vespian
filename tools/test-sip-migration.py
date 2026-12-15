#!/usr/bin/env python3
"""Exercise the actual Vespian migration SQL and Room 2.6.1 index validation.

Set VESPIAN_ROOM_RUNTIME_JAR to classes.jar extracted from room-runtime-2.6.1.aar
and VESPIAN_KOTLIN_STDLIB_JAR to a Kotlin 1.9+ stdlib. Requires Java 17+.
These are synthetic SQLite fixtures, not a complete Android migration test.
"""
import json
import os
from pathlib import Path
import re
import sqlite3
import subprocess
import tempfile

root = Path(__file__).resolve().parents[1]
src = root / 'app/src/main/java/dev/vespian'
db_code = (src / 'db/Db.kt').read_text()
entities = (src / 'db/Entities.kt').read_text()
sip = entities.split('data class Sip(', 1)[0].rsplit('@Entity(', 1)[1]
assert 'tableName = "sips"' in sip
index_expected = 'indices' in sip
if index_expected:
    assert 'Index(value = ["at"])' in sip, sip
decl = re.search(r'version\s*=\s*(Db\.SCHEMA_VERSION|\d+)', db_code).group(1)
target = int(re.search(r'const val SCHEMA_VERSION = (\d+)', db_code).group(1) if decl == 'Db.SCHEMA_VERSION' else decl)

migration_string = r'"(?:[^"\\]|\\.)*"'
sql_call = re.compile(r'db\.execSQL\(\s*(' + migration_string + r'(?:\s*\+\s*' + migration_string + r')*)\s*\)')

def migrate(db, start, end):
    for version in range(start, end):
        key = f'MIGRATION_{version}_{version + 1}'
        assert key in db_code.split('.addMigrations(', 1)[1], key
        body = re.search(rf'val {key}\s*=.*?(?=\n        (?:private val|@Volatile))', db_code, re.S).group()
        statements = sql_call.findall(body)
        assert statements, key
        for statement in statements:
            db.execute(''.join(json.loads(s) for s in re.findall(migration_string, statement)))

java_source = '''
import androidx.room.util.TableInfo;
import java.util.*;

class RoomIndexWitness {
    public static void main(String[] args) {
        var index = new TableInfo.Index("index_sips_at", false, List.of("at"), List.of("ASC"));
        var expected = new TableInfo("sips", Map.of(), Set.of(),
            args[0].equals("present") ? Set.of(index) : Set.of());
        var actual = new TableInfo("sips", Map.of(), Set.of(),
            args[1].equals("present") ? Set.of(index) : Set.of());
        System.out.println("Room 2.6.1 TableInfo.equals: " + expected.equals(actual));
        if (!expected.equals(actual)) System.exit(1);
    }
}
'''

seed = (22, 1700000000000, 1700000020000, 1, 15)
cases = [(4, False), (5, False), (5, True), (6, False), (6, True)]
with tempfile.TemporaryDirectory(prefix='vespian-sip-migration-') as tmp:
    path = Path(tmp) / 'RoomIndexWitness.java'
    path.write_text(java_source)
    cp = os.pathsep.join(os.environ[k] for k in ('VESPIAN_ROOM_RUNTIME_JAR', 'VESPIAN_KOTLIN_STDLIB_JAR'))
    java_home = os.environ.get('VESPIAN_JAVA_HOME')
    java = str(Path(java_home) / 'bin/java') if java_home else 'java'
    failures = 0
    for start, with_index in cases:
        with sqlite3.connect(':memory:') as db:
            if start >= 5:
                migrate(db, 4, start)
                if not with_index:
                    db.execute('DROP INDEX index_sips_at')
                db.execute('INSERT INTO sips VALUES (?,?,?,?,?)', seed)
            db.execute('CREATE TABLE unrelated_fixture(row TEXT NOT NULL)')
            db.execute('INSERT INTO unrelated_fixture VALUES ("keep")')
            migrate(db, start, target)
            want_rows = [seed] if start >= 5 else []
            assert db.execute('SELECT * FROM sips').fetchall() == want_rows
            assert db.execute('SELECT * FROM unrelated_fixture').fetchall() == [('keep',)]
            seen = db.execute('SELECT name, "unique", origin FROM pragma_index_list("sips")').fetchall()
            if seen:
                assert seen == [('index_sips_at', 0, 'c')], seen
                assert db.execute('SELECT name, "desc" FROM pragma_index_xinfo("index_sips_at") WHERE key=1').fetchall() == [('at', 0)]
            expected = 'present' if index_expected else 'absent'
            actual = 'present' if seen else 'absent'
            proc = subprocess.run([java, '-cp', cp, str(path), expected, actual], capture_output=True, text=True)
            assert 'Room 2.6.1 TableInfo.equals:' in proc.stdout, proc.stderr
            print(f'v{start} (index before: {with_index}) → v{target}: {proc.stdout.strip()}; rows preserved')
            failures += int(proc.returncode != 0)

if target == 7:
    backup_src = (src / 'export/Backup.kt').read_text()
    assert 'root.put("schema_version", Db.SCHEMA_VERSION)' in backup_src
raise SystemExit(int(failures != 0))
