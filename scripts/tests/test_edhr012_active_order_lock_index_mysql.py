"""EDHR-012 isolated MySQL regression. Requires Docker and mysql:8.0 image."""
import pathlib
import subprocess
import time
import uuid

ROOT = pathlib.Path(__file__).resolve().parents[2]
MIGRATION = ROOT / 'IntRuoyiBackend/sql/mysql/20261205_mes_pqc_aggregate_active_order_lock_index.sql'
NAME = 'edhr012-test-' + uuid.uuid4().hex[:12]


def docker(*args, input=None, check=True):
    return subprocess.run(['docker', *args], input=input, text=True, capture_output=True, check=check)


def sql(statement, check=True):
    return docker('exec', '-i', NAME, 'mysql', '-uroot', '-N', 'edhr012', input=statement + ';', check=check)


def main():
    # This fixture tests SQL and row locks; its disposable data needs no persistence.
    docker('run', '-d', '--name', NAME, '--network', 'none', '--tmpfs', '/var/lib/mysql:rw,size=1g', '--label', 'codex.task=edhr012-index-test', '-e', 'MYSQL_ALLOW_EMPTY_PASSWORD=yes', 'mysql:8.0')
    try:
        for _ in range(90):
            if docker('exec', NAME, 'mysql', '--protocol=TCP', '-h127.0.0.1', '-uroot', '-N', '-e', 'SELECT 1', check=False).returncode == 0:
                break
            time.sleep(1)
        else:
            raise RuntimeError('Isolated MySQL did not become ready')
        docker('exec', NAME, 'mysql', '-uroot', '-e', 'CREATE DATABASE edhr012')
        sql('''CREATE TABLE mes_pqc_process_inspection_aggregate_detail (
          id BIGINT PRIMARY KEY, tenant_id BIGINT NOT NULL, active_order_id BIGINT,
          deleted BIT NOT NULL DEFAULT 0, route_process_id BIGINT NOT NULL,
          process_id BIGINT NOT NULL, sample_no INT NOT NULL, item_code VARCHAR(64) NOT NULL,
          KEY old_tenant(tenant_id)) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
          INSERT INTO mes_pqc_process_inspection_aggregate_detail VALUES
          (1,1,25,0,1,1,1,'A'),(2,1,28,0,1,1,1,'B'),(3,1,31,0,1,1,1,'C');''')
        query = 'SELECT * FROM mes_pqc_process_inspection_aggregate_detail WHERE tenant_id=1 AND active_order_id=28 AND deleted=0 ORDER BY route_process_id,process_id,sample_no,item_code,id FOR UPDATE'
        before = sql('SELECT * FROM mes_pqc_process_inspection_aggregate_detail ORDER BY id').stdout
        plan_before = sql('EXPLAIN ' + query).stdout
        assert 'Using filesort' in plan_before, plan_before
        migration = MIGRATION.read_text(encoding='utf-8-sig')
        sql(migration)
        sql(migration)
        plan_after = sql('EXPLAIN ' + query).stdout
        assert 'idx_mes_pqc_aggregate_active_order' in plan_after and 'Using filesort' not in plan_after, plan_after
        assert sql('SELECT * FROM mes_pqc_process_inspection_aggregate_detail ORDER BY id').stdout == before
        first = subprocess.Popen(['docker','exec','-i',NAME,'mysql','-uroot','-N','edhr012'], stdin=subprocess.PIPE, stdout=subprocess.PIPE, stderr=subprocess.PIPE, text=True)
        first.stdin.write('START TRANSACTION; ' + query.replace('active_order_id=28', 'active_order_id=25') + ';\n')
        first.stdin.flush()
        for _ in range(50):
            held = sql("SELECT COUNT(*) FROM performance_schema.data_locks WHERE OBJECT_SCHEMA='edhr012' AND OBJECT_NAME='mes_pqc_process_inspection_aggregate_detail' AND INDEX_NAME='PRIMARY' AND LOCK_TYPE='RECORD' AND LOCK_STATUS='GRANTED' AND LOCK_DATA='1'").stdout.strip()
            if held == '1':
                break
            time.sleep(0.1)
        else:
            raise RuntimeError('First transaction did not acquire fixture primary row lock')
        second = sql('SET innodb_lock_wait_timeout=1; START TRANSACTION; ' + query + '; COMMIT;')
        assert first.poll() is None, 'First transaction ended before second lock'
        first.stdin.write('COMMIT;\n')
        first.stdin.close()
        first.wait(timeout=15)
        assert first.returncode == 0, first.stderr.read()
        assert '\t28\t' in second.stdout, second.stdout
        sql('ALTER TABLE mes_pqc_process_inspection_aggregate_detail DROP INDEX idx_mes_pqc_aggregate_active_order, ADD INDEX idx_mes_pqc_aggregate_active_order(tenant_id)')
        failure = sql(migration, check=False)
        assert failure.returncode != 0 and 'definition mismatch' in failure.stderr, failure.stderr
        sql('ALTER TABLE mes_pqc_process_inspection_aggregate_detail DROP INDEX idx_mes_pqc_aggregate_active_order, ADD UNIQUE INDEX idx_mes_pqc_aggregate_active_order(tenant_id,active_order_id,deleted,route_process_id,process_id,sample_no,item_code)')
        assert sql(migration, check=False).returncode != 0
        sql('ALTER TABLE mes_pqc_process_inspection_aggregate_detail DROP INDEX idx_mes_pqc_aggregate_active_order, ADD INDEX idx_mes_pqc_aggregate_active_order(tenant_id,active_order_id,deleted,route_process_id,process_id,sample_no,item_code(8))')
        assert sql(migration, check=False).returncode != 0
        sql('DROP TABLE mes_pqc_process_inspection_aggregate_detail')
        assert sql(migration, check=False).returncode != 0
        print('PASS: before/after EXPLAIN, concurrent order locks, unchanged rows, repeat migration, wrong index and missing table rejected')
        print(plan_before.strip())
        print(plan_after.strip())
    finally:
        label = docker('inspect','--format','{{ index .Config.Labels "codex.task" }}', NAME).stdout.strip()
        if label != 'edhr012-index-test':
            raise RuntimeError('Container ownership label mismatch; cleanup refused')
        docker('rm','-f',NAME)


if __name__ == '__main__':
    main()
