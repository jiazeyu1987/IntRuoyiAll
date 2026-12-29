"""Checks for the signature inventory and evidence reader. No application services required."""
import contextlib
import importlib.util
import io
import json
from pathlib import Path
from types import SimpleNamespace
import sys
import tempfile
import unittest
from unittest.mock import patch

PREFLIGHT = Path(__file__).resolve().parents[1] / 'preflight'
sys.path.insert(0, str(PREFLIGHT))
import signature_evidence as evidence

spec = importlib.util.spec_from_file_location('signature_gate', PREFLIGHT / 'check-electronic-signatures.py')
gate = importlib.util.module_from_spec(spec)
spec.loader.exec_module(gate)

VIEW = 'views/Example.vue'
HANDLER = VIEW + '#submit'
VUE = """
<ElectronicSignatureDialog :signature="fields" v-model:credential="secret" :confirm-action="submit" />
import ElectronicSignatureDialog from '@/components/SignatureCredentialInput/ElectronicSignatureDialog.vue'
const fields = createSignature()
const submit = () => submitExample(fields.capture())
"""
TAP = """TAP version 13
# Subtest: entry:views/Example.vue:submit
ok 1 - entry:views/Example.vue:submit
1..1
# tests 1
# pass 1
# fail 0
# cancelled 0
# skipped 0
# todo 0
"""
CLASS = 'example.BusinessTest'
REF = 'BusinessTest#approval'
EVENT = dict(id='example', rule='R01', file='pages/proof.txt', note='页面核验记录', status='passed', kind='signing')


def standard():
    rules = {key: {'name': key, 'tests': [REF]} for key in gate.RULES}
    return dict(rules=rules, definitionsWithoutWriter={}, writersWithoutEntry={},
                credentialOnly={}, initialCredentials={}, forwardedSessions={})


def action():
    return dict(id='example', name='签署', role='办理人', module='MES', action='APPROVE',
                service='Review.java#approve', writer='Write.java#record', result='审批完成',
                ui=[HANDLER], api='Controller.java#approve', tests={'R05': [REF]}, dialogs=[HANDLER])


class NodeSourceTest(unittest.TestCase):
    def test_runner_and_catalog_admit_static_js_but_never_browser_scripts(self):
        for item in ('tests/e2e/save-static.spec.js', 'tests/e2e/sign-static.spec.cjs', evidence.ENTRY_TEST):
            self.assertTrue(evidence.is_node_test(item))
        for item in ('tests/e2e/save.e2e.js', 'tests/e2e/real.spec.js',
                     'tests/e2e/../do-write-static.spec.js', 'tests/unit/../run.test.cjs'):
            self.assertFalse(evidence.is_node_test(item))


class StructureTest(unittest.TestCase):
    def test_shared_evidence_does_not_replace_an_action_test(self):
        row = action()
        row['tests'] = {}
        errors = []
        gate.validate_rows(standard(), [row], errors)
        self.assertIn('缺少业务专项测试', str(errors))

    def test_duplicate_ids_invalid_rule_empty_role_and_missing_entry(self):
        row = action()
        row.update(role=' ', ui=[], tests={'R13': [REF]})
        errors = []
        gate.validate_rows(standard(), [action(), row], errors)
        for token in ['重复', 'R13', 'role', '缺少页面']:
            self.assertIn(token, str(errors))

    def test_duplicate_json_keys_cannot_hide_rules(self):
        with self.assertRaisesRegex(ValueError, '重复键'):
            json.loads('{"R01":1,"R01":2}', object_pairs_hook=gate.unique_object)

    def test_core_rules_and_exception_reasons_are_required(self):
        spec = standard()
        del spec['rules']['R04']
        spec['definitionsWithoutWriter']['MES:NEW'] = ' '
        errors = []
        gate.validate_rows(spec, [action()], errors)
        self.assertEqual(len(errors), 2)

    def test_caller_does_not_replace_removed_method(self):
        errors = []
        gate.check_anchor('Example.java#sign', ['void submit(){sign();}'], errors)
        gate.check_anchor(HANDLER, ['submit()'], errors, java=False)
        self.assertEqual(len(errors), 2)

    def test_unregistered_test_reference(self):
        errors = []
        gate.validate_regression({'java': [CLASS], 'node': [evidence.ENTRY_TEST]},
                                 {REF, 'WrongClass#one', 'tests/unit/new.test.cjs'}, errors)
        self.assertEqual(len(errors), 2)

    def test_missing_and_extra_action_definitions(self):
        errors = []
        gate.compare('动作', {'MES:NEW'}, {'MES:RETIRED'}, errors)
        self.assertIn('未登记 MES:NEW', str(errors))
        self.assertIn('登记已失效 MES:RETIRED', str(errors))

    def test_direct_writes_rejected(self):
        for source in ('UPDATE system_electronic_signature SET value=1',
                       'DELETE FROM mes_batch_signature_fact',
                       'INSERT INTO dcc_file_signature_fact VALUES (1)',
                       'ElectronicSignatureRecordMapper store; store.insert(row);',
                       'new ElectronicSignatureTransactionExecutor(mapper, audit);',
                       'ElectronicSignatureRecordDO.builder()'):
            with self.subTest(source=source):
                errors = []
                gate.scan_backend('Business.java', source, errors)
                self.assertTrue(errors)

    def test_one_insert_only_in_transaction_executor(self):
        source = 'ElectronicSignatureRecordMapper records; records.insert(row);'
        errors = []
        gate.scan_backend('ElectronicSignatureTransactionExecutor.java', source, errors)
        self.assertFalse(errors)
        gate.scan_backend('ElectronicSignatureTransactionExecutor.java', source + 'records.updateById(row);', errors)
        self.assertTrue(errors)

    def test_unregistered_writer_detected_for_each_service_entry(self):
        for method in ('sign', 'signAuthorized', 'executeAuthenticated'):
            with self.subTest(method=method):
                source = 'ElectronicSignatureService es;\npublic void submit() { es.' + method + '(command); }'
                errors = []
                actual = gate.scan_backend('New.java', source, errors)
                gate.compare('写入方法', actual, set(), errors)
                self.assertIn('未登记 New.java#submit', str(errors))

    def test_missing_query_and_pdf_verification(self):
        errors = []
        gate.check_common({'SignatureGovernanceRecordServiceImpl.java':
                           'public byte[] exportRecordsPdf(List args){appendRecord(record);}'}, errors)
        self.assertIn('PDF 导出未按顺序核验', str(errors))
        self.assertIn('未使用统一签名事实查询', str(errors))

    def test_batch_timeline_requires_formal_facts_and_matching_batch_source(self):
        service = 'MesProEdhrBatchExecutionServiceImpl.java'
        mapper = 'MesProBatchRecordExecutionSignatureMapper.java'
        sources = {
            service: 'public Result getReviewTimeline(Long id) { return '
                     'executionSignatureMapper.selectTimelineListByBatchId(batch.getId()); }',
            mapper: 'default List<S> selectTimelineListByBatchId(Long batchId) { return selectFormalSignatures('
                    'null, query.in(S::getReviewSourceType, "EDHR_BATCH", "EDHR_BATCH_VOID")'
                    '.eq(S::getReviewSourceId, batchId)); }'
        }
        errors = []
        gate.check_common(sources, errors)
        self.assertNotIn('批次时间线', str(errors))
        for key, original, wrong in [(service, 'executionSignatureMapper', 'batchSignatureMapper'),
                                     (mapper, 'selectFormalSignatures', 'selectList'),
                                     (mapper, 'getReviewSourceId', 'getExecutionId'),
                                     (mapper, 'EDHR_BATCH_VOID', 'PROCESS_POOL_EVENT')]:
            errors = []
            gate.check_common({**sources, key: sources[key].replace(original, wrong)}, errors)
            self.assertIn('批次时间线', str(errors))

    def test_dialog_session_and_credential_contract(self):
        errors = []
        self.assertEqual(gate.scan_vue(VIEW, VUE, {HANDLER}, standard(), errors), ({HANDLER}, 1))
        self.assertFalse(errors)
        for invalid in (VUE.replace('fields.capture()', '{}'), VUE.replace('createSignature()', '{}'),
                        VUE.replace('v-model:credential', ':credential'), VUE.replace('submit"', 'wrong"'),
                        VUE + VUE, '<SignatureCredentialInput credential-only />',
                        '<input v-model="form.signaturePassword" />', "<el-input v-model='form.sealPassword' />"):
            with self.subTest(source=invalid):
                errors = []
                gate.scan_vue(VIEW, invalid, {HANDLER}, standard(), errors)
                self.assertTrue(errors)

    def test_same_file_different_handler_not_accepted(self):
        errors = []
        gate.check_entries([action()], {VIEW + '#other'}, {VIEW: [VUE]}, errors)
        self.assertIn('未关联弹框提交方法', str(errors))

    def test_an_opener_with_only_a_declaration_is_not_an_entry(self):
        row = action()
        row['ui'].append(VIEW + '#opener')
        errors = []
        gate.check_entries([row], {HANDLER}, {VIEW: [VUE + 'const opener = () => {}']}, errors)
        self.assertIn('仅有声明', str(errors))


class EvidenceTest(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.root = Path(temp.name)
        self.folder = self.root / 'proof'
        (self.folder / 'pages').mkdir(parents=True)
        (self.folder / 'pages/proof.txt').write_text('验收记录', encoding='utf8')
        (self.folder / 'node').mkdir()
        self.node = self.folder / 'node' / (Path(evidence.ENTRY_TEST).name + '.tap')
        self.node.write_text(TAP, encoding='utf8')
        evidence.save(self.folder / 'java.json', [[CLASS, 'approval(boolean)[1]', 'passed']])
        self.args = SimpleNamespace(strict=False, evidence=self.folder, report=self.folder / 'matrix.html')
        self.row = action()
        self.spec = standard()
        self.config = {'java': [CLASS], 'node': [evidence.ENTRY_TEST]}

    def report(self):
        with patch.object(evidence, 'regression', return_value=self.config), contextlib.redirect_stdout(io.StringIO()):
            return evidence.report(self.spec, [self.row], self.args)

    def test_common_and_structure_never_pass_for_business_coverage(self):
        self.args.strict = True
        self.assertTrue(self.report())
        self.assertEqual(self.row['cells']['R01'][0], '结构')
        self.assertEqual(self.row['cells']['R07'][0], '待补')

    def test_strict_mode_requires_actual_page_rules_even_with_all_related_tests(self):
        self.row['tests'] = {key: [REF] for key in gate.RULES}
        self.args.strict = True
        evidence.save(self.folder / 'pages.json', [EVENT])
        self.assertTrue(self.report())
        self.assertIn('R11', self.row['missingPages'])
        self.assertFalse(self.row['evidenceComplete'])
        evidence.save(self.folder / 'pages.json', [dict(EVENT, rule=r) for r in evidence.PAGE_RULES])
        self.assertEqual(self.report(), [])
        self.assertTrue(self.row['evidenceComplete'])
        self.row['gap'] = '入口未确认'
        self.assertTrue(self.report())
        self.assertFalse(self.row['evidenceComplete'])

    def test_failed_page_must_override_passed_test(self):
        self.row['tests']['R01'] = [REF]
        evidence.save(self.folder / 'pages.json', [dict(EVENT, status='failed')])
        self.assertTrue(self.report())
        self.assertEqual(self.row['cells']['R01'][0], '失败')

    def test_readback_is_separate_and_cannot_prove_signing_or_time_input(self):
        self.args.strict = True
        self.row['tests'] = {key: [REF] for key in gate.RULES}
        readback = [dict(EVENT, rule=r, kind='readback') for r in ('R03', 'R04', 'R10', 'R11')]
        evidence.save(self.folder / 'pages.json', readback)
        self.assertTrue(self.report())
        self.assertEqual(self.row['pageScope'], '仅回读')
        self.assertEqual(self.row['missingPages'], ['R01', 'R02', 'R03', 'R04'])
        evidence.save(self.folder / 'pages.json', readback + [dict(EVENT, rule=r) for r in evidence.SIGNING_RULES])
        self.assertEqual(self.report(), [])
        self.assertEqual(self.row['pageScope'], '签署操作')
        for key in ('R01', 'R02'):
            evidence.save(self.folder / 'pages.json', [dict(EVENT, rule=key, kind='readback')])
            with self.assertRaisesRegex(ValueError, '只回读'):
                self.report()

    def test_missing_method_not_hidden_by_passing_page_or_class(self):
        self.row['tests']['R01'] = ['BusinessTest#missing']
        evidence.save(self.folder / 'pages.json', [EVENT])
        self.assertIn('缺少测试结果', str(self.report()))
        self.assertEqual(self.row['cells']['R01'][0], '未完成')

    def test_missing_test_class_with_same_short_name(self):
        self.config['java'].append('other.BusinessTest')
        self.assertIn('other.BusinessTest', str(self.report()))

    def test_missing_or_incomplete_tap_rejected(self):
        self.node.unlink()
        self.assertIn('未运行', str(self.report()))
        for invalid in (TAP.replace('# pass 1', ''), TAP.replace('1..1', '1..3'), TAP.replace('# tests 1', '# tests 2')):
            self.node.write_text(invalid, encoding='utf8')
            with self.assertRaises(ValueError):
                self.report()

    def test_wrong_dialog_and_duplicate_java_instances_fail(self):
        self.node.write_text(TAP.replace(':submit', ':other'), encoding='utf8')
        self.assertIn('缺少弹框提交方法检查', str(self.report()))
        evidence.save(self.folder / 'java.json', [[CLASS, 'approval', 'passed']] * 2)
        with self.assertRaisesRegex(ValueError, '重复'):
            self.report()

    def test_skipped_or_failed_java_fails_non_strict_report(self):
        for status in ('skipped', 'failed'):
            evidence.save(self.folder / 'java.json', [[CLASS, 'approval', status]])
            self.assertTrue(self.report())

    def test_missing_outside_unused_or_invalid_page_evidence(self):
        (self.folder / 'outside.txt').write_text('xxx', encoding='utf8')
        (self.folder / 'pages/empty.txt').touch()
        for field, value in [('file', 'pages/../outside.txt'), ('file', 'pages/absent.txt'),
                             ('file', 'pages/empty.txt'), ('rule', 'R99'), ('id', 'other'), ('note', ' '),
                             ('kind', ''), ('kind', 'unknown')]:
            with self.subTest(field=field, value=value):
                evidence.save(self.folder / 'pages.json', [dict(EVENT, **{field: value})])
                with self.assertRaises(ValueError):
                    self.report()

    def test_incomplete_collection_preserves_previous_results_but_blocks_reuse(self):
        proof = self.folder / 'java.json'
        previous = proof.read_bytes()
        with patch.object(evidence, 'ROOT', self.root):
            with self.assertRaisesRegex(ValueError, '缺少 Surefire 报告'):
                evidence.collect_java(self.folder, [CLASS])
            self.assertEqual(previous, proof.read_bytes())
            with self.assertRaisesRegex(ValueError, '收集未完成'):
                self.report()
            path = self.root / 'IntRuoyiBackend/yudao-module-example/target/surefire-reports/TEST-example.BusinessTest.xml'
            path.parent.mkdir(parents=True)
            path.write_text('<testsuite tests="1"><testcase classname="example.BusinessTest" '
                            'name="approval"/></testsuite>', encoding='utf8')
            self.assertTrue(evidence.collect_java(self.folder, [CLASS]))
        self.assertFalse(self.report())
        self.assertEqual(json.loads(proof.read_text(encoding='utf8')), [[CLASS, 'approval', 'passed']])

    def test_cross_module_export_suite_is_required_from_the_server_reactor(self):
        path = self.root / 'IntRuoyiBackend/yudao-server/target/surefire-reports/TEST-example.BusinessTest.xml'
        path.parent.mkdir(parents=True)
        path.write_text('<testsuite tests="1"><testcase classname="example.BusinessTest" name="export[1]"/>'
                        '</testsuite>', encoding='utf8')
        with patch.object(evidence, 'ROOT', self.root):
            self.assertTrue(evidence.collect_java(self.folder, [CLASS]))
            self.assertEqual(json.loads((self.folder / 'java.json').read_text(encoding='utf8')),
                             [[CLASS, 'export[1]', 'passed']])
            path.unlink()
            with self.assertRaisesRegex(ValueError, "缺少 Surefire 报告"):
                evidence.collect_java(self.folder, [CLASS])
            self.assertTrue((self.folder / 'java-collection-pending').exists())

    def test_surefire_collector_ignores_properties_and_failure_details(self):
        path = self.root / 'IntRuoyiBackend/yudao-module-example/target/surefire-reports/TEST-example.BusinessTest.xml'
        path.parent.mkdir(parents=True)
        path.write_text('<testsuite tests="1"><properties><property name="private" value="omit-me"/></properties>'
                        '<testcase classname="example.BusinessTest" name="approval"><error>omit-me</error>'
                        '</testcase></testsuite>', encoding='utf8')
        with patch.object(evidence, 'ROOT', self.root):
            self.assertFalse(evidence.collect_java(self.folder, [CLASS]))
        self.assertEqual(json.loads((self.folder / 'java.json').read_text(encoding='utf8')), [[CLASS, 'approval', 'failed']])

    def test_embedded_evidence_cannot_close_the_script(self):
        evidence.save(self.folder / 'pages.json', [dict(EVENT, note='</script><b>detail</b>')])
        self.assertFalse(self.report())
        html = self.args.report.read_text(encoding='utf8')
        self.assertNotIn('/*DATA*/', html)
        self.assertNotIn('</script><b>', html)


if __name__ == '__main__':
    unittest.main()
