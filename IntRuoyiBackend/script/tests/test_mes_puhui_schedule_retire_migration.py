from pathlib import Path


SQL = Path(__file__).resolve().parents[1] / ".." / "sql/mysql/20261212_mes_puhui_schedule_retire.sql"
source = SQL.read_text(encoding="utf-8")

assert "release-migration:" in source and "type=data" in source
assert "`id` = 900104" in source
assert "SET `status` = 1" in source
assert "JSON_TABLE(" in source
assert "`existing_menu`.`menu_id` <> 900104" in source
assert "`menu_id` = 900104" in source and "`deleted` = b'1'" in source
assert "SIGNAL SQLSTATE '45000'" in source
preflight = (SQL.parent / "target-preflight" / (SQL.stem + ".preflight.sql")).read_text(encoding="utf-8")
assert f"migrationId={SQL.stem};" in preflight
assert f"TARGET_PREFLIGHT_PASS:{SQL.stem}" in preflight
assert f"TARGET_PREFLIGHT_BLOCKED:{SQL.stem}" in preflight
for identity in ("id = 900104", "parent_id = 900120", "mes:pro-puhui-schedule:query",
                 "MesProPuhuiSchedule", "mes/pro/puhui-schedule/index", "JSON_VALID(menu_ids)"):
    assert identity in preflight, identity
print("Puhui schedule retirement migration contract passed")
