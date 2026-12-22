"""Check local MySQL, or apply with --apply BACKUP.sql (PyMySQL and PyYAML).

Install only the audited-delete trigger on the original local schema. Never run
the product backfill, update migration history or replace a newer trigger.
"""
import argparse
from hashlib import sha256
from pathlib import Path
import re
from urllib.parse import urlparse

import pymysql
import yaml

BACKEND = Path(__file__).resolve().parents[2] / "IntRuoyiBackend"
SQL = BACKEND / "sql/mysql"
MASTER = "dcc_registration_certificate"
NAME = "trg_dcc_reg_cert_master_immutable_bu"
GUARD = NAME + "_install"
ORIGINAL = "4e9deddd5938f846958dc12749e030e42a54cfde41694e7e8b70617beb10e91d"
RETAINED = "eaa0df4bc4292ebd45e863bda911ee2510e1d0815d125f4593a792253c6698be"


def fingerprint(body):
    return sha256(re.sub(r"[\s`]+", "", body).encode()).hexdigest()


def check(condition, message):
    if not condition:
        raise RuntimeError(message)


def current(cur, name):
    cur.execute("""SELECT action_statement, definer, sql_mode=@@sql_mode,
                    character_set_client=@@character_set_client, collation_connection=@@collation_connection
                    FROM information_schema.triggers WHERE trigger_schema=DATABASE()
                    AND event_object_table=%s AND trigger_name=%s
                    AND action_timing='BEFORE' AND event_manipulation='UPDATE'""", (MASTER, name))
    row = cur.fetchone()
    check(row and all(row[2:]), f"Missing trigger or mismatched SQL mode/charset: {name}")
    return fingerprint(row[0]), row[1]


def repair(cur, backup=None):
    migration = (SQL / "20261127_dcc_registration_certificate_retained_delete.sql").read_text(encoding="utf8")
    header = f"TRIGGER {NAME} BEFORE UPDATE ON {MASTER} FOR EACH ROW"
    body = migration.split("CREATE " + header + "\n", 1)[1].split("$$", 1)[0]
    check(fingerprint(body) == RETAINED, "Unexpected retained-delete definition")
    cur.execute("""SELECT trigger_name FROM information_schema.triggers WHERE trigger_schema=DATABASE()
                   AND event_object_table=%s AND action_timing='BEFORE' AND event_manipulation='UPDATE'""", (MASTER,))
    check(cur.fetchall() == ((NAME,),), "Unexpected master UPDATE triggers, inspect before proceeding")
    old, definer = current(cur, NAME)
    if old == RETAINED:
        return "Audited delete already installed"
    check(old == ORIGINAL, "Newer or unknown trigger, refusing to replace it")
    check(definer == "root@localhost", "Unexpected local trigger definer")

    # Require the existing append-only evidence guards and the unique audit key.
    contract = (SQL / "database-contracts/dcc-certificate-retained-delete.sql").read_text(encoding="utf8")
    definitions = dict(re.findall(r"TRIGGER_NAME='(\w+)' AND BINARY .*?=X'([0-9a-fA-F]+)'", contract))
    for suffix in ("snapshot_immutable_bu", "master_immutable_bd", "audit_immutable_bu", "audit_immutable_bd"):
        name = "trg_dcc_reg_cert_" + suffix
        expected = definitions[name]
        cur.execute("""SELECT action_statement FROM information_schema.triggers
                       WHERE trigger_schema=DATABASE() AND trigger_name=%s""", (name,))
        row = cur.fetchone()
        check(row and fingerprint(row[0]) == sha256(bytes.fromhex(expected)).hexdigest(), f"Unexpected {name}")
    cur.execute("""SELECT GROUP_CONCAT(column_name ORDER BY seq_in_index) FROM information_schema.statistics
                   WHERE table_schema=DATABASE() AND table_name='dcc_registration_certificate_audit'
                   AND index_name='uk_dcc_reg_cert_audit_event' AND non_unique=0""")
    check(cur.fetchone()[0] == "tenant_id,event_key", "Missing unique audit key")
    for table, alias in [(MASTER, "OLD|NEW"), (MASTER + "_audit", "a")]:
        fields = sorted(set(re.findall(rf"\b(?:{alias})\.(\w+)", body)))
        cur.execute(f"SELECT {','.join(fields)} FROM {table} LIMIT 0")
    if backup is None:
        return "Original local trigger verified, ready to install audited delete"

    cur.execute(f"SHOW CREATE TRIGGER {NAME}")
    original = cur.fetchone()[2]
    with backup.open("x", encoding="utf8") as f:
        f.write(f"DELIMITER $$\n{original}$$\nDELIMITER ;\n")

    # MySQL DDL commits immediately. Keep a verified guard active throughout
    # the swap, including if creating the final trigger fails.
    create = f"CREATE DEFINER=`root`@`localhost` {header}\n{body}"
    cur.execute(create.replace(NAME, GUARD, 1))
    check(current(cur, GUARD) == (RETAINED, definer), "Installation guard verification failed")
    check(current(cur, NAME) == (ORIGINAL, definer), "Original trigger changed during installation")
    cur.execute(f"DROP TRIGGER {NAME}")
    try:
        cur.execute(create)
    except pymysql.MySQLError:
        cur.execute(original)
        check(current(cur, NAME) == (ORIGINAL, definer), "Restore failed")
        cur.execute(f"DROP TRIGGER {GUARD}")
        raise
    check(current(cur, NAME) == (RETAINED, definer), "Installed trigger verification failed")
    cur.execute(f"DROP TRIGGER {GUARD}")
    return "Installed audited delete, original saved to " + str(backup)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--apply", type=Path, metavar="BACKUP.sql")
    args = parser.parse_args()
    config = BACKEND / "yudao-server/src/main/resources/application-local.yaml"
    source = next(doc["spring"]["datasource"]["dynamic"]["datasource"]["master"]
                  for doc in yaml.safe_load_all(config.read_text(encoding="utf8"))
                  if doc and "datasource" in doc.get("spring", {}))
    url = urlparse(source["url"].removeprefix("jdbc:"))
    check((url.hostname, url.port, url.path) == ("127.0.0.1", 23306, "/ruoyi-vue-pro"), "Not local MySQL")
    with pymysql.connect(host=url.hostname, port=url.port, database=url.path[1:], charset="utf8mb4",
                         user=source["username"], password=str(source["password"]), connect_timeout=5) as db:
        with db.cursor() as cursor:
            cursor.execute("SET SESSION lock_wait_timeout=5")
            print(repair(cursor, args.apply))
