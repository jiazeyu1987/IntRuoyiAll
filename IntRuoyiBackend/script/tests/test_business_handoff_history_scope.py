"""Exercise the mapper SELECT against inline rows; no application database is used."""
import re
import sqlite3
import unittest
from pathlib import Path


class HistoryScopeTest(unittest.TestCase):
    def test_only_my_tenant_history_and_not_current_work(self):
        source = next((Path(__file__).resolve().parents[2] / 'yudao-module-mes/src/main').rglob('MesActiveOrderHandoffTaskMapper.java')).read_text('utf8')
        sql = re.search(r'@Select\("([^"]+)"\)\s*List<MesActiveOrderHandoffTaskDO> ownHistory', source)[1]
        db = sqlite3.connect(':memory:')
        self.addCleanup(db.close)
        db.create_function('FIND_IN_SET', 2, lambda actor, csv: int(str(actor) in csv.split(',')))
        fixtures = """WITH mes_active_order_handoff_task(id,tenant_id,deleted,candidate_user_snapshot,status,notification_only,active_order_id,create_time) AS (VALUES
          (1,1,0,'11,22','TODO',0,1,1),
          (2,1,0,'11,22','DONE',0,1,2),
          (3,1,0,'22','CANCELED',0,1,3),
          (4,1,0,'22','TODO',1,1,4),
          (5,1,0,'22','TODO',0,2,5),
          (6,1,0,'122','DONE',0,1,6),
          (7,2,0,'22','DONE',0,1,7),
          (8,1,1,'22','DONE',0,1,8)
        ), mes_pro_process_pool_active_order(id,tenant_id,deleted,active_status) AS (VALUES
          (1,1,0,'ACTIVE'),(2,1,0,'CLOSED'),(1,2,0,'CLOSED'))
        """
        rows = db.execute(fixtures + sql.replace('#{tenant}', ':tenant').replace('#{actor}', ':actor'), {'tenant': 1, 'actor': 22})
        self.assertEqual([row[0] for row in rows], [5, 4, 3, 2])


if __name__ == '__main__':
    unittest.main()
