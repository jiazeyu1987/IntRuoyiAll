import json
import hashlib
import unittest
from pathlib import Path


class ReleaseSourceRegistrationTest(unittest.TestCase):
    def test_unique_catalog_and_registration_dashboard(self):
        root = Path(__file__).resolve().parents[2] / 'IntRuoyiBackend/sql/mysql'
        entries = json.loads((root / 'release-sources.json').read_text('utf8'))['migrations']
        self.assertEqual(len(entries), len(set(entries)))
        self.assertEqual(1, entries.count('20261230_registration_certificate_dashboard.sql'))

    def test_dashboard_grants_come_from_registration_not_file_taxonomy(self):
        root = Path(__file__).resolve().parents[2] / 'IntRuoyiBackend/sql/mysql'
        mid = '20261230_registration_certificate_dashboard'
        sql = (root / (mid + '.sql')).read_text('utf8')
        self.assertIn('dependsOn=20261023_registration_certificate_management_menu_hierarchy_identity;', sql)
        self.assertIn('requiresTargetPreflight=true', sql.splitlines()[0])
        self.assertIn('src.menu_id=991601', sql)
        self.assertEqual(1, sql.count('INSERT INTO system_role_menu'))
        self.assertEqual(1, sql.count('CALL install_registration_dashboard_20261230();'))
        self.assertEqual(1, sql.count('DROP PROCEDURE '))
        self.assertIn("JSON_CONTAINS(CAST(menu_ids AS JSON),'991601','$')", sql)
        preflight = (root / 'target-preflight' / (mid + '.preflight.sql')).read_text('utf8')
        for text in (sql, preflight):
            self.assertNotIn('990230', text)
            for clause in ('id=991601', 'parent_id=990253', "component='dcc/registration-certificate/index/index'",
                           "permission='dcc:registration-certificate:query-current'", 'id=992630',
                           "component_name='RegistrationDashboard'", 'JSON_VALID(menu_ids)'):
                self.assertIn(clause, text)
        self.assertEqual(1, preflight.count('TARGET_PREFLIGHT_PASS:' + mid))
        for reason in ('ROUTINE_CONFLICT', 'INVALID_SOURCE', 'TARGET_CONFLICT', 'INVALID_PACKAGE',
                       'GRANT_CONFLICT', 'SORT_OVERFLOW'):
            self.assertIn('TARGET_PREFLIGHT_BLOCKED:' + mid + ':' + reason, preflight)

    def test_release_migrations_have_unique_names(self):
        root = Path(__file__).resolve().parents[2] / 'IntRuoyiBackend/sql/mysql'
        entries = json.loads((root / 'release-sources.json').read_text('utf8'))['migrations']
        self.assertCountEqual(entries, set(entries))

    def test_executive_document_dashboard_follows_both_dashboard_migrations(self):
        root = Path(__file__).resolve().parents[2] / 'IntRuoyiBackend/sql/mysql'
        entries = json.loads((root / 'release-sources.json').read_text('utf8'))['migrations']
        grant = '20261231_zz_dcc_executive_document_dashboard.sql'
        self.assertEqual(entries.count(grant), 1)
        sql = (root / grant).read_text('utf8')
        for dependency in ('20261231_dcc_document_dashboard', '20261231_registration_dashboard_roles'):
            self.assertLess(entries.index(dependency + '.sql'), entries.index(grant))
            self.assertIn(dependency, sql.splitlines()[0])
        self.assertIn('prod', sql.splitlines()[0])
        self.assertIn("r.code='dcc_executive_viewer'", sql)
        self.assertIn('rm.menu_id=992640', sql)
        self.assertNotIn('system_user_role', sql.lower())
        self.assertNotIn('update system_tenant_package', sql.lower())

    def test_registration_dashboard_menu_is_in_release_sources(self):
        repo = Path(__file__).resolve().parents[2]
        root = repo / 'IntRuoyiBackend/sql/mysql'
        entries = json.loads((root / 'release-sources.json').read_text('utf8'))['migrations']
        changes = json.loads((repo / 'config/menu-migrations.json').read_text('utf8'))['changes']
        dashboard = '20261230_registration_certificate_dashboard.sql'
        restriction = '20261231_registration_dashboard_roles.sql'
        self.assertEqual(entries.count(restriction), 1)
        self.assertLess(entries.index(dashboard), entries.index(restriction))
        sql = (root / restriction).read_text('utf8')
        self.assertIn('dependsOn=' + dashboard[:-4], sql.splitlines()[0])
        self.assertIn('prod', sql.splitlines()[0])
        self.assertEqual(2, sql.count("r.code IN ('dcc_registration_certificate_approver','dcc_executive_viewer','tenant_admin','super_admin')"))
        self.assertIn("REPLACE(c.name,' ','')='文控2.0'", sql)
        self.assertIn("'集团管理层','dcc_executive_viewer',850,t.category_id,5,'',0,2", sql)
        self.assertIn('rm.menu_id<>992630', sql)
        self.assertNotIn('system_user_role', sql.lower())
        self.assertNotIn('system_role_department', sql.lower())
        self.assertNotIn('update system_tenant_package', sql.lower())
        self.assertIn('rm.menu_id=992630 AND rm.deleted=0', sql)
        self.assertIn("JSON_CONTAINS(CAST(p.menu_ids AS JSON),'992630','$')", sql)
        for value in ('dcc/registration-certificate/dashboard/index', 'dcc:registration-certificate:dashboard'):
            linked = [item for item in changes if item['value'] == value]
            self.assertTrue(linked)
            for item in linked:
                self.assertIn('IntRuoyiBackend/sql/mysql/' + restriction, item['migrations'])
        self.assertEqual(entries.count(dashboard), 1)
        self.assertTrue((root / dashboard).is_file())
        self.assertIn('prod', (root / dashboard).read_text('utf8').splitlines()[0])

    def test_release_rehearsal_scope_and_operation_preferences(self):
        root = Path(__file__).resolve().parents[2] / 'IntRuoyiBackend/sql/mysql'
        mid = '20261221_mes_release_rehearsal_config'
        check = (root / 'target-preflight' / (mid + '.preflight.sql')).read_text('utf8')
        entries = json.loads((root / 'release-sources.json').read_text('utf8'))['migrations']
        for name in (mid, '20261219_system_operation_preference'):
            self.assertEqual(1, entries.count(name + '.sql'))
        sql = (root / (mid + '.sql')).read_text('utf8')
        for clause in ("BINARY t.name=BINARY '测试A'", "t.deleted=b'0'", "c.deleted=b'0'",
                       "c.config_key='mes.release.rehearsal.inspection-required'"):
            self.assertIn(clause, sql)
            self.assertIn(clause, check)
        self.assertEqual(check.count('TARGET_PREFLIGHT_PASS:' + mid), 1)
        for reason in ('AMBIGUOUS_TENANT', 'DUPLICATE_CONFIG', 'INVALID_VALUE'):
            self.assertIn('TARGET_PREFLIGHT_BLOCKED:' + mid + ':' + reason, check)
        self.assertIn("BINARY c.value NOT IN ('true','false')", check)
        self.assertNotIn('INSERT INTO', check.upper())

    def test_route_product_correction_preflight(self):
        root = Path(__file__).resolve().parents[2] / 'IntRuoyiBackend/sql/mysql'
        mid = '20261218_mes_route_product_correction'
        sql = (root / (mid + '.sql')).read_text('utf8')
        entries = json.loads((root / 'release-sources.json').read_text('utf8'))['migrations']
        self.assertEqual(1, entries.count(mid + '.sql'))
        self.assertIn('dependsOn=20261217_mes_route_product_migration;', sql)
        self.assertIn('requiresTargetPreflight=true', sql)
        check = (root / 'target-preflight' / (mid + '.preflight.sql')).read_text('utf8')
        self.assertEqual('-- release-target-preflight: migrationId=' + mid + '; allowedEnvironments=test,backup,prod',
                         check.splitlines()[0])
        for token in ('mes_route_correction_20261218', 'mes_pro_route_product_migration',
                      'idx_route_product_correction', 'tenant_id,correction_id,id',
                      "column_type='bigint'", "is_nullable='YES'", 'column_default IS NULL', "extra=''"):
            self.assertIn(token, sql)
            self.assertIn(token, check)
        for token in ('information_schema.routines', 'COUNT(*)=3', 'MIN(non_unique)=1',
                      'COUNT(sub_part)=0', "index_name='PRIMARY'"):
            self.assertIn(token, check)
        for reason in ('ROUTINE_CONFLICT', 'INVALID_BASE', 'INDEX_CONFLICT', 'INVALID_CORRECTION'):
            self.assertIn('TARGET_PREFLIGHT_BLOCKED:' + mid + ':' + reason, check)
        self.assertEqual(1, check.count('TARGET_PREFLIGHT_PASS:' + mid))

    def test_route_migration_policy_targets_only_test_a(self):
        root = Path(__file__).resolve().parents[2] / 'IntRuoyiBackend/sql/mysql'
        mid = '20261218_mes_route_product_migration_test_a_policy'
        entries = json.loads((root / 'release-sources.json').read_text('utf8'))['migrations']
        self.assertEqual(1, entries.count(mid + '.sql'))
        self.assertNotIn('20261217_mes_route_product_migration_test1_policy.sql', entries)
        migration = (root / (mid + '.sql')).read_text('utf8')
        check = (root / 'target-preflight' / (mid + '.preflight.sql')).read_text('utf8')
        self.assertIn('allowedEnvironments=test;', migration.splitlines()[0])
        self.assertTrue(check.splitlines()[0].endswith('allowedEnvironments=test'))
        for sql, count in ((migration, 4), (check, 3)):
            self.assertEqual(count, sql.count("t.deleted=b'0' AND t.status=0 AND t.name='测试A'"))
            self.assertNotIn('测试1', sql)
            for guard in ('INVALID_TENANT_SCOPE', 'BATCH_APPROVAL_NOT_DEPLOYED_OR_INACTIVE',
                          'POLICY_CONFLICT', 'mes-route-batch-change-approval-v1', 'd.SUSPENSION_STATE_=1'):
                self.assertIn(guard, sql)
        self.assertIn('IF ROW_COUNT()<>1 THEN', migration)
        self.assertIn("SELECT t.id,'MES','MES','ROUTE_PRODUCT_MIGRATION','PUBLISH','DRAFT','BPM_REQUIRED'", migration)
        self.assertEqual(1, check.count('TARGET_PREFLIGHT_PASS:' + mid))

    def test_frozen_progress_preflight_matches_signed_evidence_and_queue(self):
        root = Path(__file__).resolve().parents[2] / 'IntRuoyiBackend/sql/mysql'
        mid = '20261217_mes_test1_frozen_progress'
        migration = (root / (mid + '.sql')).read_text('utf8')
        check = (root / 'target-preflight' / (mid + '.preflight.sql')).read_text('utf8')
        self.assertEqual('-- release-target-preflight: migrationId=' + mid + '; allowedEnvironments=test',
                         check.splitlines()[0])
        self.assertIn('dependsOn=20261217_mes_output_v1_event_boundary,', migration)
        self.assertIn(migration.split('JOIN (\n', 1)[1].split(') verified ON')[0], check)
        self.assertIn(migration.split('active_order_id, writer)\n')[1].split('ON DUPLICATE KEY')[0], check)
        self.assertEqual(1, check.count('TARGET_PREFLIGHT_PASS:' + mid))
        for clause in ("COLUMN_NAME='output_v1_last_event_id'", "IS_NULLABLE <> 'YES'",
                       "'tenant_id,active_order_id'", "NON_UNIQUE=0 AND INDEX_NAME <> 'PRIMARY'",
                       "id=186 AND name='测试1'", 'verified) <> 10', 'requested) <> 21'):
            self.assertIn(clause, check)
        for reason in ('UNSAFE_QUEUE', 'INVALID_BOUNDARY', 'INVALID_TENANT_SCOPE', 'FROZEN_EVIDENCE_CHANGED'):
            self.assertIn('TARGET_PREFLIGHT_BLOCKED:' + mid + ':' + reason, check)

    def test_completed_order_picker_preflight_matches_visible_completed_orders(self):
        root = Path(__file__).resolve().parents[2] / 'IntRuoyiBackend/sql/mysql'
        mid = '20261221_mes_completed_order_picker_summary'
        sql = (root / (mid + '.sql')).read_text('utf8')
        check = (root / 'target-preflight' / (mid + '.preflight.sql')).read_text('utf8')
        scope = sql[sql.index('FROM mes_pro_process_pool_active_order'):sql.index('ON DUPLICATE')].strip()
        self.assertIn(scope, check)
        self.assertIn('s.tenant_id = ao.tenant_id', scope)
        self.assertIn('tenant_id,active_order_id', check)
        self.assertIn('mes_pro_active_order_dirty', check)
        self.assertIn('NON_UNIQUE=0', check)
        self.assertEqual(1, check.count('TARGET_PREFLIGHT_PASS:' + mid))
        self.assertIn('TARGET_PREFLIGHT_BLOCKED:' + mid, check)
        self.assertNotRegex(check.upper(), r'(INSERT|UPDATE|DELETE|REPLACE|ALTER|DROP)')

    def test_pqc_summary_refresh_preflights(self):
        root = Path(__file__).resolve().parents[2] / 'IntRuoyiBackend/sql/mysql'
        for simulated, name in enumerate(('initial', 'simulated_initial')):
            mid = f'20261217_mes_pqc_{name}_task_summary'
            with self.subTest(mid=mid):
                sql = (root / (mid + '.sql')).read_text('utf8')
                check = (root / 'target-preflight' / (mid + '.preflight.sql')).read_text('utf8')
                self.assertIn('migrationId=' + mid + ';', check)
                self.assertEqual(1, check.count('TARGET_PREFLIGHT_PASS:' + mid))
                self.assertIn('TARGET_PREFLIGHT_BLOCKED:' + mid, check)
                self.assertIn('mes_pro_active_order_dirty', check)
                self.assertIn('tenant_id,active_order_id', check)
                scope = sql[sql.index('FROM mes_pro_process_pool_active_order'):sql.index('ON DUPLICATE')].strip()
                self.assertIn(f'ao.simulated = {simulated}', scope)
                self.assertIn(scope, check)
                self.assertNotIn('INSERT INTO', check)


    def test_production_order_rename_matches_data_sync_menu_and_preflight(self):
        root = Path(__file__).resolve().parents[2] / 'IntRuoyiBackend/sql/mysql'
        mid = '20261214_mes_production_order_display_name'
        migration = (root / (mid + '.sql')).read_text('utf8')
        self.assertIn('dependsOn=20261117_edhr_data_sync_root_menu;', migration.splitlines()[0])
        self.assertEqual(2, migration.count('id=5530 AND parent_id=991511'))
        self.assertNotIn('parent_id=900220', migration)
        check = (root / 'target-preflight' / (mid + '.preflight.sql')).read_text('utf8')
        self.assertEqual(1, check.count('TARGET_PREFLIGHT_PASS:' + mid))
        for table in ('system_menu', 'system_dict_type'):
            identity = migration.split('SELECT 1 FROM ' + table, 1)[1].split(') THEN', 1)[0]
            self.assertIn('SELECT 1 FROM ' + table + identity.rstrip(), check)
        self.assertIn('MENU_IDENTITY_CHANGED', check)
        self.assertIn('DICTIONARY_IDENTITY_CHANGED', check)

    def test_kingdee_target_code_has_immutable_ddl_admission_and_current_contract(self):
        root = Path(__file__).resolve().parents[2] / 'IntRuoyiBackend/sql/mysql'
        catalog = json.loads((root / 'release-sources.json').read_text('utf8'))
        original = '20261128_erp_kingdee_sync_target_code.sql'
        admission = '20261129_erp_kingdee_sync_target_admission'
        self.assertIn(original, catalog['migrations'])
        self.assertIn(admission + '.sql', catalog['migrations'])
        edges = [item for item in catalog['migrationDependencies'] if item['file'] == original]
        self.assertEqual(1, len(edges))
        self.assertEqual('b757f65db49cdc1001de0ac97d932ededdea795455318f9521ab611bfb19ada5', edges[0]['sha256'])
        packaged = (root / original).read_bytes().replace(b'\r\n', b'\n').replace(b'\n', b'\r\n')
        self.assertEqual(edges[0]['sha256'], hashlib.sha256(packaged).hexdigest())
        self.assertEqual([admission], edges[0]['dependsOn'])
        header = (root / (admission + '.sql')).read_text('utf8').splitlines()[0]
        self.assertIn('dependsOn=20260612_erp_kingdee_sync_runtime;', header)
        self.assertIn('requiresTargetPreflight=true', header)
        self.assertIn('applyOrder=1', header)
        preflight = (root / 'target-preflight' / (admission + '.preflight.sql')).read_text('utf8')
        self.assertEqual(1, preflight.count('TARGET_PREFLIGHT_PASS:' + admission))
        contracts = json.loads((root / 'database-contracts/catalog.json').read_text('utf8'))
        self.assertIn({'id': 'erp-kingdee-sync-target-code', 'file': 'erp-kingdee-sync-target-code.sql'},
                      contracts['contracts'])

    def test_product_binding_migration_requires_formal_admission_without_rewriting_history(self):
        root = Path(__file__).resolve().parents[2] / 'IntRuoyiBackend/sql/mysql'
        catalog = json.loads((root / 'release-sources.json').read_text(encoding='utf-8'))
        original = '20261125_dcc_registration_certificate_products.sql'
        admission = '20261127_dcc_registration_certificate_products_admission'
        edges = [item for item in catalog['migrationDependencies'] if item['file'] == original]
        self.assertEqual(1, len(edges))
        self.assertEqual('053edc551e2a9ebc87c47fda9e1c0e095245b6c4b09b754d90cc066be13b0123', edges[0]['sha256'])
        # The release checkout explicitly pins SQL to CRLF on every host.
        packaged_original = (root / original).read_bytes().replace(b'\r\n', b'\n').replace(b'\n', b'\r\n')
        self.assertEqual(edges[0]['sha256'], hashlib.sha256(packaged_original).hexdigest())
        self.assertIn(admission, edges[0]['dependsOn'])
        self.assertIn(admission + '.sql', catalog['migrations'])
        header = (root / (admission + '.sql')).read_text('utf-8').splitlines()[0]
        self.assertIn('type=schema', header)
        self.assertIn('requiresTargetPreflight=true', header)
        self.assertIn('applyOrder=1', header)
        self.assertNotIn('20261125_dcc_registration_certificate_products', header)
        check = (root / 'target-preflight' / (admission + '.preflight.sql')).read_text('utf-8')
        self.assertIn('migrationId=' + admission + ';', check)
        self.assertEqual(1, check.count('TARGET_PREFLIGHT_PASS:' + admission))

    def test_multi_certificate_successor_preserves_and_supersedes_both_old_rules(self):
        root = Path(__file__).resolve().parents[2] / 'IntRuoyiBackend/sql/mysql'
        mid = '20261127_dcc_registration_certificate_multi_products'
        catalog = json.loads((root / 'release-sources.json').read_text('utf-8'))
        self.assertIn(mid + '.sql', catalog['migrations'])
        text = (root / (mid + '.sql')).read_text('utf-8')
        header = text.splitlines()[0]
        self.assertIn('supersedes=20261125_dcc_registration_certificate_products,20261127_dcc_registration_certificate_products_admission;', header)
        self.assertIn('requiresTargetPreflight=true', header)
        self.assertIn('PRIMARY KEY(tenant_id,certificate_id,product_catalog_id)', text)
        check = (root / 'target-preflight' / (mid + '.preflight.sql')).read_text('utf-8')
        self.assertEqual(1,check.count('TARGET_PREFLIGHT_PASS:' + mid))
        self.assertIn('UNRESOLVED_PRODUCT',check)
        self.assertIn('SNAPSHOT_PRODUCT_MISMATCH',check)
        self.assertNotIn('MULTIPLE_CERTIFICATES',check)
        self.assertNotIn('RELATION_CERTIFICATE_MISMATCH',check)

    def test_source_timestamps_and_report_correction_use_forward_migrations(self):
        root = Path(__file__).resolve().parents[2] / 'IntRuoyiBackend/sql/mysql'
        catalog = json.loads((root / 'release-sources.json').read_text(encoding='utf-8'))
        # Packaged CRLF bytes from the published versions, before the in-place edits.
        released = {
            '20260512_erp_base_schema.sql': '92fbb071c7f96a241213b6aa2e09c4138acfbe8be9151069cba696252dc5e4bb',
            '20260613_mes_kingdee_production_material_list.sql': '8fb5ab8719fd6691ef6484c26b3495fcedb2098766e305abd310317861ba7284',
            '20260809_mes_process_pool_report_shared_allocation.sql': '8d7e0822ce5595918fa6252e9d8247ac7c33adfefab45b33d085d483a5790a37',
        }
        for name, checksum in released.items():
            packaged = (root / name).read_bytes().replace(b'\r\n', b'\n').replace(b'\n', b'\r\n')
            self.assertEqual(checksum, hashlib.sha256(packaged).hexdigest(), name)

        timestamps = '20261215_erp_mes_sync_source_create_time.sql'
        audit = '20261217_mes_report_allocation_change_source.sql'
        for name in (timestamps, audit, '20261216_mes_pqc_stage_item_identity.sql',
                     '20261216_mes_pqc_task_draft_quantities.sql', '20261217_system_tenant_clone_template.sql'):
            self.assertEqual(1, catalog['migrations'].count(name), name)
        ddl = (root / timestamps).read_text(encoding='utf-8')
        for table in ('erp_product', 'mes_kingdee_production_material_list'):
            self.assertRegex(ddl, rf'ALTER TABLE `{table}`\s+ADD COLUMN `source_create_time` datetime DEFAULT NULL')
        change = (root / audit).read_text(encoding='utf-8')
        self.assertIn('dependsOn=20260809_mes_process_pool_report_shared_allocation;', change.splitlines()[0])
        self.assertIn('ALTER TABLE `mes_pro_process_pool_report_allocation_adjustment_audit`', change)
        self.assertIn('MODIFY COLUMN `change_source` varchar(32) NOT NULL', change)
        self.assertIn('QUANTITY_CORRECTION/REPORT_CORRECTION', change)

    def test_required_target_preflights_ship_with_registered_migrations(self):
        root = Path(__file__).resolve().parents[2] / 'IntRuoyiBackend/sql/mysql'
        catalog = json.loads((root / 'release-sources.json').read_text(encoding='utf-8'))
        required = set()
        for name in catalog['migrations']:
            with (root / name).open(encoding='utf-8-sig') as migration:
                header = migration.readline()
            if 'requiresTargetPreflight=true' not in header:
                continue
            migration_id = Path(name).stem
            required.add(migration_id)
            with self.subTest(migration=migration_id):
                check = root / 'target-preflight' / (migration_id + '.preflight.sql')
                self.assertTrue(check.is_file(), f'Missing target preflight: {check.name}')
                sql = check.read_text(encoding='utf-8-sig')
                self.assertIn('migrationId=' + migration_id + ';', sql.splitlines()[0])
                self.assertEqual(1, sql.count('TARGET_PREFLIGHT_PASS:' + migration_id))
        self.assertIn('20261215_mes_erp_work_order_create_time', required)

    def test_every_forward_sql_has_one_explicit_disposition(self):
        root = Path(__file__).resolve().parents[2] / 'IntRuoyiBackend/sql/mysql'
        catalog = json.loads((root / 'release-sources.json').read_text(encoding='utf-8'))
        groups = [set(catalog['migrations'])]
        for key in ('sourceReferences', 'excludedSources', 'historicalMigrations'):
            groups.append({item['file'] for item in catalog[key]})
        self.assertEqual(sum(map(len, groups)), len(set.union(*groups)), 'SQL has conflicting release dispositions')
        actual = {p.name for p in root.glob('20*.sql')}
        self.assertEqual(actual, set.union(*groups), 'New SQL must be explicitly reviewed for release')

    def test_registered_migrations_have_explicit_release_metadata(self):
        root = Path(__file__).resolve().parents[2] / 'IntRuoyiBackend/sql/mysql'
        catalog = json.loads((root / 'release-sources.json').read_text('utf-8'))
        for name in catalog['migrations']:
            with self.subTest(migration=name):
                self.assertRegex(
                    (root / name).read_text('utf-8'),
                    r'(?im)^\s*--\s*release-migration\s*:\s*\S',
                    'Registered SQL must declare its release metadata',
                )

    def test_current_database_contracts_have_their_own_catalog_not_migration_ledger(self):
        root = Path(__file__).resolve().parents[2] / 'IntRuoyiBackend/sql/mysql'
        contract_root = root / 'database-contracts'
        catalog = json.loads((contract_root / 'catalog.json').read_text(encoding='utf-8'))
        self.assertEqual('ApplicationDatabaseContract/v1', catalog['schemaVersion'])
        entries = catalog['contracts']
        self.assertTrue(entries)
        self.assertEqual(len(entries), len({entry['id'] for entry in entries}))
        self.assertEqual(len(entries), len({entry['file'] for entry in entries}))
        registered = {entry['file'] for entry in entries}
        self.assertEqual({p.name for p in contract_root.glob('*.sql')}, registered,
                         'Every current contract SQL requires explicit catalog ownership')
        for name in registered:
            self.assertEqual(name, Path(name).name)
            self.assertFalse(name.startswith('20'), 'Current assertions must not enter forward migration scans')
            self.assertNotIn('release-migration:', (contract_root / name).read_text(encoding='utf-8'))


if __name__ == '__main__':
    unittest.main()
