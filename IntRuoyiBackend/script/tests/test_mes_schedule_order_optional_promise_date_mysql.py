"""Exercise the release migration against MySQL, using a task-owned database."""
from __future__ import annotations

import subprocess
import uuid
from pathlib import Path

import pytest


ROOT = Path(__file__).resolve().parents[2]
MIGRATION = ROOT / "sql/mysql/20261203_mes_schedule_order_optional_promise_date.sql"
ORIGINAL_SCHEMA = ROOT / "sql/mysql/20260610_mes_schedule_order_p1.sql"
INDEX_DEFINITION = """
SELECT NON_UNIQUE, INDEX_NAME, SEQ_IN_INDEX, COLUMN_NAME, INDEX_TYPE
FROM information_schema.STATISTICS
WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='mes_pro_schedule_order'
ORDER BY INDEX_NAME, SEQ_IN_INDEX;
"""


def mysql(sql: str, database: str | None = None) -> subprocess.CompletedProcess[str]:
    command = [
        "docker", "exec", "-i", "int-ruoyi-mysql", "sh", "-lc",
        'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" exec mysql -uroot '
        "--default-character-set=utf8mb4 --batch --skip-column-names"
        + (f" {database}" if database else ""),
    ]
    return subprocess.run(command, input=sql, text=True, encoding="utf-8",
                          capture_output=True, check=False)


def query(database: str, sql: str) -> str:
    result = mysql(sql, database)
    assert result.returncode == 0, result.stderr
    return result.stdout.strip()


@pytest.fixture
def database():
    name = f"schedule_promise_{uuid.uuid4().hex[:12]}"
    result = mysql(f"CREATE DATABASE `{name}` CHARACTER SET utf8mb4;")
    assert result.returncode == 0, result.stderr
    try:
        yield name
    finally:
        result = mysql(f"DROP DATABASE `{name}`;")
        assert result.returncode == 0, result.stderr


def test_migration_allows_single_and_batch_admission_without_changing_existing_dates(database):
    # Use the real historical MySQL table, not the more permissive H2 test schema.
    original = ORIGINAL_SCHEMA.read_text(encoding="utf-8")
    query(database, original[original.index("CREATE TABLE"):].split(";", 1)[0] + ";")
    query(database, """
INSERT INTO mes_pro_schedule_order
  (code, work_order_id, product_id, quantity, route_id, promise_date, tenant_id)
VALUES ('EXISTING', 100, 20, 10, 30, '2026-12-28', 176);
""")
    columns = "(code, work_order_id, product_id, quantity, route_id, tenant_id)"
    single = f"INSERT INTO mes_pro_schedule_order {columns} VALUES ('SINGLE', 101, 20, 10, 30, 176);"
    rejected = mysql(single, database)
    assert rejected.returncode != 0
    assert "promise_date" in rejected.stderr and "default value" in rejected.stderr
    existing = query(database, "SELECT * FROM mes_pro_schedule_order ORDER BY id;")
    indexes = query(database, INDEX_DEFINITION)

    migration = MIGRATION.read_text(encoding="utf-8")
    query(database, migration)
    assert query(database, "SELECT * FROM mes_pro_schedule_order ORDER BY id;") == existing
    assert query(database, INDEX_DEFINITION) == indexes
    assert query(database, """
SELECT IS_NULLABLE, DATA_TYPE, COLUMN_DEFAULT IS NULL
FROM information_schema.COLUMNS
WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='mes_pro_schedule_order' AND COLUMN_NAME='promise_date';
""") == "YES\tdate\t1"

    # The mapper omits null fields. Both one selected order and two selected orders must persist.
    query(database, single)
    query(database, f"""
START TRANSACTION;
INSERT INTO mes_pro_schedule_order {columns}
VALUES ('BATCH-A', 102, 20, 10, 30, 176), ('BATCH-B', 103, 20, 2019, 30, 176);
COMMIT;
""")
    query(database, """
INSERT INTO mes_pro_schedule_order
  (code, work_order_id, product_id, quantity, route_id, promise_date, tenant_id)
VALUES ('EXPLICIT-NULL', 104, 20, 10, 30, NULL, 176),
       ('WITH-DATE', 105, 20, 10, 30, '2026-12-30', 176);
UPDATE mes_pro_schedule_order SET promise_date='2026-12-29' WHERE code='SINGLE';
""")
    assert query(database, "SELECT COUNT(*) FROM mes_pro_schedule_order WHERE promise_date IS NULL;") == "3"
    assert query(database, "SELECT promise_date FROM mes_pro_schedule_order WHERE code='SINGLE';") == "2026-12-29"
    assert query(database, "SELECT promise_date FROM mes_pro_schedule_order WHERE code='WITH-DATE';") == "2026-12-30"
    before_repeat = query(database, "SELECT * FROM mes_pro_schedule_order ORDER BY id;")
    query(database, migration)
    assert query(database, "SELECT * FROM mes_pro_schedule_order ORDER BY id;") == before_repeat
    assert query(database, INDEX_DEFINITION) == indexes

    # Uniqueness remains enforced after relaxing only the date constraint.
    duplicate = mysql(f"INSERT INTO mes_pro_schedule_order {columns} VALUES ('DUPLICATE', 101, 20, 10, 30, 176);", database)
    assert duplicate.returncode != 0 and "Duplicate entry" in duplicate.stderr


@pytest.mark.parametrize("missing_column", [False, True])
def test_migration_fails_when_required_schema_is_missing(database, missing_column):
    if missing_column:
        query(database, "CREATE TABLE mes_pro_schedule_order (id bigint PRIMARY KEY);")
    result = mysql(MIGRATION.read_text(encoding="utf-8"), database)
    assert result.returncode != 0
    expected = "Unknown column" if missing_column else "doesn't exist"
    assert expected in result.stderr
