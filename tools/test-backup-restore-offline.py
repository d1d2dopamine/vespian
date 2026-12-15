#!/usr/bin/env python3
"""Exercise Backup.build/restore with JVM JSON and a synthetic SQLite database.

The Room, Android, preferences and forecast boundaries are test doubles.
Set VESPIAN_GRADLE_HOME (Gradle 8.13), VESPIAN_JSON_JAR (org.json 20231013),
VESPIAN_COROUTINES_JAR (1.9.0), VESPIAN_SQLITE_JAR (3.46.1.3) and optionally
VESPIAN_JAVA_HOME (17 or later).
"""
import os
from pathlib import Path
import subprocess
import tempfile

root = Path(__file__).resolve().parents[1]
src = root / 'app/src/main/java/dev/vespian'
lib = Path(os.environ['VESPIAN_GRADLE_HOME']) / 'lib'
java = str(Path(os.environ['VESPIAN_JAVA_HOME']) / 'bin/java') if 'VESPIAN_JAVA_HOME' in os.environ else 'java'
jars = [lib / n for n in ('kotlin-stdlib-2.0.21.jar', 'junit-4.13.2.jar', 'hamcrest-core-1.3.jar', 'slf4j-api-1.7.36.jar')]
jars += [Path(os.environ[k]) for k in ('VESPIAN_JSON_JAR', 'VESPIAN_COROUTINES_JAR', 'VESPIAN_SQLITE_JAR')]
cp = os.pathsep.join(map(str, jars))
compiler = [java, '-XX:ActiveProcessorCount=1', '-Xmx384m', '-cp', str(lib / '*'),
            'org.jetbrains.kotlin.cli.jvm.K2JVMCompiler']
sources = [src / p for p in ('db/Entities.kt', 'db/Dao.kt', 'export/Backup.kt')]
sources += sorted((root / 'tools/backup-tests').glob('*.kt'))
with tempfile.TemporaryDirectory(prefix='vespian-backup-') as tmp:
    subprocess.run(compiler + ['-no-stdlib', '-no-reflect', '-jvm-target', '17', '-classpath', cp,
                               '-d', tmp, *map(str, sources)], check=True)
    subprocess.run([java, '-XX:ActiveProcessorCount=1', '-Xmx384m', '-cp', tmp + os.pathsep + cp,
                    f'-Dvespian.dao={src / "db/Dao.kt"}', 'org.junit.runner.JUnitCore',
                    'dev.vespian.db.BackupRestoreHarness', 'dev.vespian.db.LightRestoreHarness'], check=True)
