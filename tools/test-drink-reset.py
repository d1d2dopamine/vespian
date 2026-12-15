#!/usr/bin/env python3
"""Run the app's drink-reset DAO statement on synthetic SQLite rows."""
from datetime import datetime, timedelta, timezone
from pathlib import Path
import re
import sqlite3
import unittest

SRC = Path(__file__).resolve().parents[1] / 'app/src/main/java/dev/vespian'
DAO = (SRC / 'db/Dao.kt').read_text().split('interface SipDao {', 1)[1].split('\n}', 1)[0]
DB = (SRC / 'db/Db.kt').read_text()


def query(method):
    return re.search(r'@Query\("([^"]+)"\)\s*suspend fun ' + method + r'\(', DAO)[1]


def at(hour, minute=0):
    return int(datetime(2026, 12, 14, hour, minute, tzinfo=timezone.utc).timestamp() * 1000)


class DrinkResetTest(unittest.TestCase):
    def setUp(self):
        self.db = sqlite3.connect(':memory:')
        self.addCleanup(self.db.close)
        migration = DB.split('private val MIGRATION_4_5', 1)[1].split('private val MIGRATION_5_6', 1)[0]
        # Join the actual CREATE strings used by the app, in their original order.
        statements = re.findall(r'db\.execSQL\(\s*((?:"[^"]*"\s*\+?\s*)+)\)', migration)
        self.assertEqual(len(statements), 2)
        for statement in statements:
            self.db.execute(''.join(re.findall(r'"([^"]+)"', statement)))

    def add(self, drank, logged, kind=0, slack=0):
        self.db.execute('INSERT INTO sips (at, loggedAt, kind, slackMinutes) VALUES (?, ?, ?, ?)',
                        (drank, logged, kind, slack))

    def reset(self, kind=0):
        # The old name remains supported here so these same fixtures can be
        # run against a checkout from before the fix.
        method = 'clearLoggedBetween' if 'fun clearLoggedBetween(' in DAO else 'clearSince'
        self.db.execute(query(method), {'from': at(4), 'through': at(5, 1), 'kind': kind})

    def undo(self, kind=0):
        params = {'from': at(4), 'through': at(5, 1), 'kind': kind}
        if 'fun undoLastLoggedBetween(' in DAO:
            self.db.execute(query('undoLastLoggedBetween'), params)
        else:
            row = self.db.execute(query('lastLogged'), params).fetchone()
            if row is not None:
                self.db.execute('DELETE FROM sips WHERE id = ?', (row[0],))

    def rows(self):
        return self.db.execute('SELECT at, loggedAt, kind, slackMinutes FROM sips ORDER BY id').fetchall()

    def test_undo_with_only_a_prior_timed_drink_keeps_it(self):
        # A current day may have an aggregate-only count (e.g. legacy history).
        # Undoing it must not remove the previous day's timed entry.
        prior = (at(3, 45), at(3, 45), 0, 0)
        self.add(*prior)
        self.undo()
        self.assertEqual(self.rows(), [prior])

    def test_undo_removes_last_tap_even_if_its_effective_time_is_earlier(self):
        first = (at(4, 10), at(4, 10), 0, 0)
        other = (at(4, 30), at(4, 30), 1, 0)
        self.add(*first)
        self.add(at(2, 30), at(5), slack=60)
        self.add(*other)
        self.undo()
        self.assertEqual(self.rows(), [first, other])

    def test_undo_excludes_future_taps_and_breaks_same_millisecond_ties(self):
        first = (at(4, 30), at(5, 1), 0, 30)
        future = (at(5, 1), at(5, 1) + 1, 0, 0)
        self.add(*first)
        self.add(at(2, 30), at(5, 1), slack=60)
        self.add(*future)
        self.undo()
        self.assertEqual(self.rows(), [first, future])

    def test_corrected_drink_is_removed_even_before_the_journal_day(self):
        self.add(at(2, 30), at(5), slack=60)  # 05:00 tap, then "2+ hours ago"
        self.reset()
        # This is the DAO window read by Engine.caffeineNow, not a second
        # reimplementation of the delete filter.
        yesterday = at(0) - int(timedelta(days=1).total_seconds() * 1000)
        remaining = self.db.execute(query('between'), {'from': yesterday, 'to': at(5, 1) + 1}).fetchall()
        self.assertEqual(remaining, [])

    def test_previous_journal_day_and_other_kinds_are_kept(self):
        prior = (at(3, 45), at(3, 45), 0, 0)
        other = (at(2, 30), at(5), 1, 60)
        self.add(*prior)
        self.add(*other)
        self.add(at(4, 10), at(4, 10))
        self.reset()
        self.assertEqual(self.rows(), [prior, other])

    def test_includes_start_and_reset_time_but_not_later_logs(self):
        future = (at(5, 1), at(5, 1) + 1, 0, 0)
        self.add(at(4), at(4))
        self.add(at(5, 1), at(5, 1))
        self.add(*future)
        self.reset()
        self.assertEqual(self.rows(), [future])

    def test_each_drink_kind_uses_its_own_reset(self):
        for kind in (0, 1, 2):
            self.add(at(2, 30), at(5), kind, 60)
        self.reset(kind=2)
        self.assertEqual([row[2] for row in self.rows()], [0, 1])
        self.reset(kind=1)
        self.assertEqual([row[2] for row in self.rows()], [0])


if __name__ == '__main__':
    unittest.main(verbosity=2)
