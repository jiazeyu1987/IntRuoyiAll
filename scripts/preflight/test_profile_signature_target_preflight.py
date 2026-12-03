import sqlite3
import unittest
from pathlib import Path


class ProfileSignatureTargetPreflightTest(unittest.TestCase):
    migration_id = '20261202_profile_signature_settings_menu'

    def check_state(self, rows):
        source = (Path(__file__).resolve().parents[2] / 'IntRuoyiBackend/sql/mysql/target-preflight'
                  / (self.migration_id + '.preflight.sql')).read_text(encoding='utf-8')
        with sqlite3.connect(':memory:') as db:
            db.execute('CREATE TABLE system_menu (id INTEGER PRIMARY KEY, type INTEGER, path TEXT, '
                       'component TEXT, component_name TEXT, permission TEXT, status INTEGER, '
                       'visible INTEGER, deleted INTEGER)')
            db.executemany('INSERT INTO system_menu VALUES (?,?,?,?,?,?,?,?,?)', rows)
            return db.execute(source).fetchone()[0]

    def original(self):
        return [900418, 2, 'my-signature', 'signature-governance/index',
                'SignatureGovernanceMySignature', 'signature-governance:policy:query', 0, 1, 0]

    def test_accepts_original_and_already_converted_menu(self):
        original = self.original()
        converted = [900418, 3, '', '', '', original[5], 0, 0, 0]
        for row in (original, converted):
            with self.subTest(row=row):
                self.assertEqual('TARGET_PREFLIGHT_PASS:' + self.migration_id, self.check_state([row]))

    def test_rejects_missing_deleted_disabled_or_conflicting_identity(self):
        cases = [[]]
        for index, value in ((0, 900419), (1, 1), (2, 'another-page'), (3, 'another/component'),
                             (4, 'AnotherComponent'), (5, 'another:permission'), (6, 1), (8, 1)):
            row = self.original()
            row[index] = value
            cases.append([row])
        partial = self.original()
        partial[1] = 3
        cases.append([partial])
        for rows in cases:
            with self.subTest(rows=rows):
                self.assertTrue(self.check_state(rows).startswith('TARGET_PREFLIGHT_BLOCKED:'))


if __name__ == '__main__':
    unittest.main()
