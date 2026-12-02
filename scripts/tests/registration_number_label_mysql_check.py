"""Exercise the registered successor on its historical template rows in isolated MySQL."""
import json
import re
import unittest

from release_20261201_mysql_check import ReleaseAdmissionMysqlTest, ROOT


MID = '20261201_dcc_registration_certificate_number_label_notify_template'
CODE = 'DCC_REGISTRATION_CERTIFICATE_BUSINESS_EVENT'
ACTIVE = f"code='{CODE}' AND deleted=0"
TEMPLATES = ('system_notify_template', 'system_tenant_notify_template')
MESSAGES = ('system_notify_message', 'system_tenant_notify_message')
OLD_PARAMS = ['productName', 'certificateTypeName', 'eventTitle', 'certificateNo', 'effectiveDate', 'expiryDate']
NEW_PARAMS = OLD_PARAMS[:4] + ['certificateNumberLabel'] + OLD_PARAMS[4:]


class NumberLabelTest(ReleaseAdmissionMysqlTest):
    def setUp(self):
        super().setUp()
        shared = (ROOT / 'ruoyi-vue-pro.sql').read_text('utf8')
        tenant = (ROOT / '20261112_tenant_notification_resources.sql').read_text('utf8')
        for table in TEMPLATES + MESSAGES:
            schema = tenant if table.startswith('system_tenant_') else shared
            ddl = re.search(r'CREATE TABLE (?:IF NOT EXISTS )?`' + table + r'`.*?;\n', schema, re.S)
            self.sql(ddl.group())
        self.apply('20260901_dcc_registration_certificate_business_event_notify_template')
        self.sql("""CREATE TABLE system_tenant(id bigint PRIMARY KEY);
                    INSERT INTO system_tenant VALUES (1),(2);""")
        self.sql(re.search(r'INSERT INTO system_tenant_notify_template .*?;', tenant, re.S).group())
        for mid in ('20261120_dcc_registration_certificate_neutral_event_notify_template',
                    '20261122_dcc_registration_certificate_event_template_params',
                    '20261126_dcc_registration_certificate_typed_event_notify_template'):
            self.apply(mid)

    def rows(self, table, where='1'):
        return self.sql(f'SELECT * FROM {table} WHERE {where} ORDER BY id;')

    def test_upgrade_preserves_messages_and_replays_exactly(self):
        for table, messages in zip(TEMPLATES, MESSAGES):
            is_tenant = table == TEMPLATES[1]
            extra_col, extra_value = (',tenant_id', ',1') if is_tenant else ('', '')
            self.sql(f"""UPDATE {table} SET nickname='自定义发送人', status=1, type=8, remark='原备注';
                INSERT INTO {table}(code,deleted,name,content,params,nickname,status,type{extra_col})
                VALUES ('other',0,'无关','其它','[]','其它',0,7{extra_value}),
                       ('{CODE}',1,'停用旧版','历史','[]','归档',1,7{extra_value});""")
            self.sql(f"""INSERT INTO {messages}(tenant_id,user_id,user_type,template_id,template_code,
                    template_nickname,template_content,template_type,template_params,read_status,business_key)
                SELECT 1,22,2,id,code,nickname,'产品《甲》的 FDA 证已入库。注册证号：K123456。',type,
                    JSON_OBJECT('productName','甲','certificateNo','K123456'),1,'fixture-notice'
                FROM {table} WHERE {ACTIVE} {('AND tenant_id=1' if is_tenant else '')};""")
        snapshots = [self.rows(t) for t in MESSAGES]
        self.assertTrue(all('K123456' in row for row in snapshots))
        excluded = [self.rows(t, 'NOT (' + ACTIVE + ')') for t in TEMPLATES]
        def settings(t):
            return self.sql(f'SELECT id,type,status,nickname,remark,creator,create_time,updater'
                            + (',tenant_id,source_id' if t == TEMPLATES[1] else '')
                            + f' FROM {t} WHERE {ACTIVE} ORDER BY id;')
        before_settings = [settings(t) for t in TEMPLATES]
        def content_params(t):
            return [line.split('\t') for line in self.sql(
                f'SELECT content,params FROM {t} WHERE {ACTIVE} ORDER BY id;').splitlines()]
        old_text = '产品《{productName}》的{certificateTypeName}{eventTitle}。注册证号：{certificateNo}，生效日期：{effectiveDate}，有效期至：{expiryDate}。'
        for t, n in zip(TEMPLATES, (1, 2)):
            self.assertEqual([(old_text, OLD_PARAMS)] * n, [(c, json.loads(p)) for c, p in content_params(t)])
        for run in range(2):
            self.assertEqual('TARGET_PREFLIGHT_PASS:' + MID, self.preflight(MID))
            self.apply(MID)
            for t, n in zip(TEMPLATES, (1, 2)):
                self.assertEqual([(old_text.replace('注册证号：', '{certificateNumberLabel}：'), NEW_PARAMS)] * n,
                                 [(c, json.loads(p)) for c, p in content_params(t)])
            self.assertEqual(snapshots, [self.rows(t) for t in MESSAGES])
            self.assertEqual(excluded, [self.rows(t, 'NOT (' + ACTIVE + ')') for t in TEMPLATES])
            self.assertEqual(before_settings, [settings(t) for t in TEMPLATES])
            current = [self.rows(t) for t in TEMPLATES]
            if run == 0:
                first = current
            else:
                self.assertEqual(first, current)

    def test_missing_or_ambiguous_identity_blocks_without_updates(self):
        for t, reason in zip(TEMPLATES, ('SYSTEM_TEMPLATE_IDENTITY', 'TENANT_TEMPLATES_MISSING')):
            self.sql(f'UPDATE {t} SET deleted=1;')
            before = [self.rows(x) for x in TEMPLATES]
            self.assertTrue(self.preflight(MID).endswith(':' + reason))
            self.sql((ROOT / (MID + '.sql')).read_text('utf8'), rejected=True)
            self.assertEqual(before, [self.rows(x) for x in TEMPLATES])
            self.sql(f'UPDATE {t} SET deleted=0;')
        self.sql(f"""INSERT INTO system_notify_template(name,code,nickname,content,type,status)
                     VALUES('重复','{CODE}','发送人','旧文本',2,0);""")
        before = [self.rows(x) for x in TEMPLATES]
        self.assertTrue(self.preflight(MID).endswith(':SYSTEM_TEMPLATE_IDENTITY'))
        self.sql((ROOT / (MID + '.sql')).read_text('utf8'), rejected=True)
        self.assertEqual(before, [self.rows(x) for x in TEMPLATES])


if __name__ == '__main__':
    cases = unittest.TestSuite(NumberLabelTest(name) for name in NumberLabelTest.__dict__ if name.startswith('test_'))
    raise SystemExit(not unittest.TextTestRunner(verbosity=2).run(cases).wasSuccessful())
