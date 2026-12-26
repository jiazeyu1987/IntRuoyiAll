"""Validate the signature inventory against the worktree, without starting the application."""
import argparse
from collections import defaultdict
import json
from pathlib import Path
import re
import subprocess
import sys

from signature_evidence import ENTRY_TEST, is_node_test, regression, report

ROOT = Path(__file__).resolve().parents[2]
CONF = ROOT / 'config/electronic-signature'
FRONT = ROOT / 'IntRuoyiFronted'
RULES = tuple('R%02d' % n for n in range(1, 13))
ADAPTERS = {
    'BpmApprovalSignatureSubjectAdapter.java': 'BPM',
    'DccControlledFileSignatureSubjectAdapter.java': 'DCC',
    'MesWorkOrderAbnormalSignatureAdapter.java': 'MES_WORK_ORDER',
    'MesBatchRecordSignatureSubjectAdapter.java': 'MES',
    'ShowroomSignatureSubjectAdapter.java': 'SHOWROOM',
}
CORE = {
    'ElectronicSignatureServiceImpl.java': ('findAction(', 'new ElectronicSignatureTransactionExecutor('),
    'ElectronicSignatureTransactionExecutor.java': ('SignatureBusinessTime.validate(', '.signedAt(signedAt)',
                                                     '.businessOccurredAt(completedAt)', 'appendCreation(row)'),
    'ElectronicSignatureQueryServiceImpl.java': ('inspect(Long', '.verifyRecord('),
    'SignatureGovernanceRecordMapper.xml': ('FROM system_electronic_signature ',),
    'MesProBatchRecordExecutionSignatureMapper.java': ('FROM mes_batch_signature_fact ',),
    'MesProEdhrBatchExecutionServiceImpl.java': ('getReviewTimeline(',),
    'SignatureGovernanceRecordServiceImpl.java': ('signatureQueryService.inspect(', 'exportRecordsPdf(List.of('),
    'DccElectronicSignatureManagementServiceImpl.java': ('isExportEvidenceValid(', 'signatureRecords.exportRecordsPdf('),
}
METHOD = re.compile(r'(?m)^\s*(?:public|protected|private)\s+[\w.,<>?\[\] ]+\s+(\w+)\s*\([^;{}]*\)\s*(?:throws [^{]+)?\{')
DIALOG = re.compile(r"""<ElectronicSignatureDialog\b((?:"[^"]*"|'[^']*'|[^"'>])*)>""", re.S)


def read(path):
    return path.read_text(encoding='utf-8-sig')


def unique_object(pairs):
    obj = {}
    for key, value in pairs:
        if key in obj:
            raise ValueError(f'重复键 {key}')
        obj[key] = value
    return obj


def inventory():
    standard = json.loads(read(CONF / 'standard.json'), object_pairs_hook=unique_object)
    rows = []
    for file in sorted((CONF / 'actions').glob('*.json')):
        items = json.loads(read(file), object_pairs_hook=unique_object)
        if not isinstance(items, list) or not items:
            raise ValueError(f'{file.name} 需要非空数组')
        rows.extend(dict(row, group=file.stem) for row in items)
    return standard, rows


def compare(kind, actual, expected, errors):
    errors.extend(f'{kind} 未登记 {v}' for v in sorted(actual - expected))
    errors.extend(f'{kind} 登记已失效 {v}' for v in sorted(expected - actual))


def validate_rows(standard, rows, errors):
    if set(standard['rules']) != set(RULES):
        errors.append('标准必须包含 R01 至 R12')
    for category in ('definitionsWithoutWriter', 'writersWithoutEntry', 'credentialOnly', 'initialCredentials'):
        if not all(v.strip() for v in standard[category].values()):
            errors.append(f'{category} 必须说明例外原因')
    ids, refs = set(), set()
    for key, rule in standard['rules'].items():
        if not rule['name'].strip() or not isinstance(rule['tests'], list):
            errors.append(f'{key} 规则名称或测试列表无效')
        else:
            refs.update(rule['tests'])
    if not rows:
        errors.append('未发现业务动作')
    for row in rows:
        key = row['id']
        for field in ('name', 'role', 'service', 'writer', 'action', 'module', 'result'):
            if not isinstance(row.get(field), str) or not row[field].strip():
                errors.append(f'{key} 缺少 {field}')
        if key in ids or not re.fullmatch('[a-z0-9]+(-[a-z0-9]+)*', key):
            errors.append(f'重复或无效的动作编号 {key}')
        ids.add(key)
        if not isinstance(row['ui'], list) or not isinstance(row['tests'], dict) or not all(row['ui']):
            raise ValueError(f'{key} 的 ui 应为数组，tests 应为对象')
        if not row['tests']:
            errors.append(f'{key} 缺少业务专项测试，应至少关联一条规则')
        if (not row['ui'] or not row.get('api') or 'gap' in row) and not row.get('gap', '').strip():
            errors.append(f'{key} 缺少页面或接口，须说明原因')
        for rule, values in row['tests'].items():
            if rule not in RULES or not isinstance(values, list) or not values or not all(isinstance(v, str) for v in values):
                errors.append(f'{key} 测试登记无效 {rule}')
            else:
                refs.update(values)
    return refs


def validate_regression(config, refs, errors):
    for key in ('java', 'node'):
        if not config[key] or len(config[key]) != len(set(config[key])):
            errors.append(f'{key} 回归清单为空或重复')
    java = {cls.split('.')[-1] for cls in config['java']}
    node = set(config['node'])
    if ENTRY_TEST not in node:
        errors.append('回归清单缺少弹框提交方法检查')
    for ref in sorted(refs):
        if (ref not in node if ref.startswith('tests/') else ref.partition('#')[0] not in java):
            errors.append(f'引用的测试未纳入回归清单 {ref}')


def check_anchor(ref, candidates, errors, *, java=True):
    name, sep, sym = ref.partition('#')
    if not sep or not name or not re.fullmatch(r'[\w$]+', sym):
        errors.append(f'锚点格式错误 {ref}')
        return
    # A call left behind after a method is removed must not count as its declaration.
    pattern = (r'\b[\w.<>?,\[\]]+\s+' + re.escape(sym) + r'\s*\([^;{}]*\)\s*(?:throws [^{]+)?\{'
               if java else r'\b(?:const|let|var|function)\s+' + re.escape(sym) + r'\b')
    if sum(bool(re.search(pattern, text)) for text in candidates) != 1:
        errors.append(f'锚点不存在或不唯一 {ref}')


def registered_actions(src):
    result = set()
    for filename, module in ADAPTERS.items():
        source = src[filename]
        if module == 'MES':
            constants = dict(re.findall(r'\b(ACTION_\w+)\s*=\s*"(\w+)"',
                                        src['MesProBatchRecordExecutionSignatureService.java']))
            codes = {constants[k] for k in re.findall(r'\baction\(\s*\w+\.(ACTION_\w+)', source)}
            stages = src['MesReleaseRehearsalService.java'].split('enum Stage', 1)[1].split(';', 1)[0]
            codes.update(k + '_RELEASE_REHEARSAL' for k in re.findall(r'\b([A-Z]+)\s*\(', stages))
        elif module == 'MES_WORK_ORDER':
            codes = set(re.findall(r'String ACTION\s*=\s*"(\w+)"', source))
        elif module == 'DCC':
            codes = set(re.findall(r'\baction\(\s*"(\w+)"', source))
        else:
            codes = set(re.findall(r'new SignatureActionDefinition\([^,]+,\s*"(\w+)"', source))
            codes.update(re.findall(r'centerAction\("(\w+)"', source))
        if not codes:
            raise ValueError(f'不能解析签名动作 {filename}')
        result.update(module + ':' + code for code in codes)
    return result


def scan_backend(name, source, errors):
    writers = set()
    if re.search(r'(?i)\b(?:(?:insert|replace)\s+(?:ignore\s+)?into|delete\s+from|update)\s+'
                 r'(?:[\w\x60]+\.)?\x60?(?:system_electronic_signature|dcc_file_signature_fact|mes_batch_signature_fact)\b', source):
        errors.append(f'{name} 直接写统一表或只读签名视图')
    if not name.endswith('.java') or 'ElectronicSignature' not in source:
        return writers
    writes = []
    for var in set(re.findall(r'\bElectronicSignatureRecordMapper\s+(\w+)', source)):
        writes.extend(re.findall(rf'\b{var}\s*\.\s*((?:insert|update|delete|save|upsert)\w*)\s*\(', source))
    if name == 'ElectronicSignatureTransactionExecutor.java':
        if writes != ['insert']:
            errors.append('正式签名执行器只能有一次 insert 写入')
    else:
        if writes:
            errors.append(f'{name} 直接写签名 Mapper')
        if name != 'ElectronicSignatureVerifiedFactService.java' and re.search(
                r'new\s+ElectronicSignatureRecordDO\s*\(|ElectronicSignatureRecordDO\s*\.\s*builder\s*\(', source):
            errors.append(f'{name} 自行构造签名行')
    if name == 'ElectronicSignatureServiceImpl.java':
        return writers
    if re.search(r'\bnew\s+ElectronicSignatureTransactionExecutor\s*\(', source):
        errors.append(f'{name} 未经统一服务调用签名执行器')
    for var in set(re.findall(r'\bElectronicSignatureService\s+(\w+)', source)):
        for call in re.finditer(rf'\b{var}\s*\.\s*(?:sign|executeAuthenticated|signAuthorized)\s*\(', source):
            methods = list(METHOD.finditer(source, 0, call.start()))
            if not methods:
                errors.append(f'{name} 签名调用未能定位到方法')
            else:
                writers.add(f'{name}#{methods[-1].group(1)}')
    return writers


def check_common(src, errors):
    for name, tokens in CORE.items():
        if name not in src:
            errors.append(f'缺少统一签名链路文件 {name}')
            continue
        for token in tokens:
            if token not in src[name]:
                errors.append(f'{name} 缺少公共签名调用 {token}')
    mapper = src.get('SignatureGovernanceRecordMapper.xml', '')
    for query in ('selectSignatureRecordPage', 'selectSignatureRecordByGlobalId'):
        select = re.search(rf'<select id="{query}".*?</select>', mapper, re.S)
        if not select or '<include refid="signatureFacts"' not in select[0]:
            errors.append(f'{query} 未使用统一签名事实查询')
    timeline = src.get('MesProEdhrBatchExecutionServiceImpl.java', '')
    timeline = timeline.partition(' getReviewTimeline(')[2].partition('\n    }')[0]
    if ('executionSignatureMapper.selectTimelineListByBatchId(batch.getId())' not in timeline
            or 'batchSignatureMapper.' in timeline):
        errors.append('批次时间线未限定为统一签名查询')
    query = src.get('MesProBatchRecordExecutionSignatureMapper.java', '')
    query = query.partition(' selectTimelineListByBatchId(')[2].partition('}')[0]
    if not all(key in query for key in ('return selectFormalSignatures(', '::getReviewSourceType,',
                                        '"EDHR_BATCH"', '"EDHR_BATCH_VOID"', '::getReviewSourceId, batchId')):
        errors.append('批次时间线缺少正式签名查询或批次来源限定')
    pdf = src.get('SignatureGovernanceRecordServiceImpl.java', '')
    pdf = pdf.partition('public byte[] exportRecordsPdf(')[2].partition('document.save(')[0]
    for token in ('inspect(record)', '!"VALID".equals(verification.verificationStatus())',
                  'resolveSignatureImage(record, detail.evidence().imageState())', 'appendRecord('):
        _, found, pdf = pdf.partition(token)
        if not found:
            errors.append(f'PDF 导出未按顺序核验记录和签名图片 {token}')
            break


def scan_vue(name, source, ui, standard, errors):
    source = re.sub(r'<!--.*?-->', '', source, flags=re.S)
    if re.search(r'<(?:electronic-signature-dialog|signature-credential-input)\b', source):
        errors.append(f'{name} 请使用统一组件原名以登记签名入口')
    if '<SignatureCredentialInput' in source and not name.endswith('/ElectronicSignatureDialog.vue'):
        if name not in standard['credentialOnly'] or not re.search(r'<SignatureCredentialInput\b[^>]*\bcredential-only\b', source):
            errors.append(f'{name} 单独使用凭据输入框')
    for tag in re.findall(r'<(?:el-input|input)\b[^>]*>', source, re.I):
        field = re.search(r"""(?:v-model(?:\.\w+)*|:model-value)\s*=\s*["']([^"']*(?:signaturePassword|signPassword|signaturePin|signCredential|signatureCredential|sealPassword))["']""", tag, re.I)
        if field and name + '#' + field[1] not in standard['initialCredentials']:
            errors.append(f'{name} 手写签名输入框 {field[1]}')
    tags = list(DIALOG.finditer(source))
    imported = re.search(r"""import\s+ElectronicSignatureDialog\s+from\s+['"]@/components/SignatureCredentialInput/ElectronicSignatureDialog.vue['"]""", source)
    if tags and not imported:
        errors.append(f'{name} 未导入统一签名弹框')
    if 'components/SignatureCredentialInput/ElectronicSignatureDialog.vue' in source and not tags:
        errors.append(f'{name} 未找到登记的统一签名弹框')
    sessions = set()
    handlers = set()
    for tag in tags:
        attrs = tag.group(1)
        var = re.search(r':signature="(\w+)"', attrs)
        handler = re.search(r':confirm-action="(?:\(\)\s*=>\s*)?(\w+)', attrs)
        credential = 'v-model:credential=' in attrs or (':credential=' in attrs and '@update:credential=' in attrs)
        if not var or not handler or not credential:
            errors.append(f'{name} 弹框缺少签名会话、凭据或提交处理')
            continue
        ref = name + '#' + handler[1]
        handlers.add(ref)
        if ref not in ui:
            errors.append(f'弹框入口未登记 {ref}')
        session = var[1]
        if session in sessions:
            errors.append(f'{name} 多个弹框共用 {session}')
        sessions.add(session)
        key = name + '#' + session
        forward = standard['forwardedSessions'].get(key)
        if forward:
            parent, session = forward.split('#')
            parent_source = read(FRONT / 'src' / parent)
            if f':signature-session="{session}"' not in parent_source or f'{session}.capture()' not in parent_source:
                errors.append(f'{key} 上层未传入并捕获签名会话')
        else:
            if not re.search(rf'\b{session}\s*=\s*createSignature\(\)', source):
                errors.append(f'{key} 未使用统一签名会话')
            if not re.search(rf'\b{session}\s*\.\s*capture\(\)', source):
                errors.append(f'{key} 未捕获完成时间')
    return handlers, len(tags)


def check_entries(rows, handlers, anchors, errors):
    for row in rows:
        row['dialogs'] = sorted(handlers.intersection(row['ui']))
        if row.get('gap'):
            continue
        if not row['dialogs']:
            errors.append(f"{row['id']} 未关联弹框提交方法")
        for ref in row['ui']:
            file, _, symbol = ref.partition('#')
            if ref not in handlers and not any(len(re.findall(rf'\b{re.escape(symbol)}\b', s)) > 1 for s in anchors[file]):
                errors.append(f'{ref} 仅有声明，未发现入口调用')


def check(standard, rows):
    errors = []
    refs = validate_rows(standard, rows, errors)
    config = regression()
    validate_regression(config, refs, errors)
    expected_classes = set(config['java'])
    refs.update(config['node'])
    ui = {u for a in rows for u in a['ui']}
    java = {a[k] for a in rows for k in ('api', 'service', 'writer') if a.get(k)}
    needed = {v.split('#')[0] for v in java | ui | refs}
    src, anchors, tests = {}, defaultdict(list), defaultdict(list)
    writers, adapters, dialogs, credentials = set(), set(), set(), set()
    handlers, classes = set(), set()
    count = 0
    tracked = subprocess.check_output(
        ['git', 'ls-files', '-co', '--exclude-standard', '-z', '--', 'IntRuoyiBackend', 'IntRuoyiFronted/src'],
        cwd=ROOT).decode().split('\0')
    for path in tracked:
        if not path:
            continue
        file = ROOT / path
        name = file.name
        if '/src/test/java/' in path and path.endswith('.java'):
            cls = path.split('/src/test/java/', 1)[1][:-5].replace('/', '.')
            if cls in expected_classes:
                classes.add(cls)
                tests[file.stem].append(read(file))
        elif '/src/main/' in path and path.endswith(('.java', '.xml', '.sql')):
            data = file.read_bytes()
            if name in needed:
                anchors[name].append(data.decode('utf-8-sig'))
            if name in CORE or name in ADAPTERS or name in ('MesProBatchRecordExecutionSignatureService.java', 'MesReleaseRehearsalService.java'):
                if name in src:
                    errors.append(f'签名链路源文件重名 {name}')
                src[name] = data.decode('utf-8-sig')
            if b'ElectronicSignature' in data or b'signature' in data.lower():
                text = data.decode('utf-8-sig')
                if re.search(r'implements\s+ElectronicSignatureSubjectAdapter\b', text):
                    adapters.add(name)
                writers.update(scan_backend(name, text, errors))
        elif path.startswith('IntRuoyiFronted/src/') and name.endswith('.vue'):
            name = path[len('IntRuoyiFronted/src/'):]
            text = read(file)
            if name in needed:
                anchors[name].append(text)
            if '<SignatureCredentialInput' in text and not name.endswith('/ElectronicSignatureDialog.vue'):
                credentials.add(name)
            bound, n = scan_vue(name, text, ui, standard, errors)
            handlers.update(bound)
            if n:
                dialogs.add(name)
                count += n
    for ref in sorted(java | ui):
        check_anchor(ref, anchors[ref.partition('#')[0]], errors, java=ref in java)
    for ref in sorted(refs):
        if ref.startswith('tests/'):
            path = FRONT / ref
            if not path.is_file() or not path.resolve().is_relative_to((FRONT / 'tests').resolve()) or not is_node_test(ref):
                errors.append(f'前端测试无效 {ref}')
        else:
            check_anchor(ref, tests[ref.partition('#')[0]], errors)
    compare('回归测试类', classes, expected_classes, errors)
    compare('签署适配器', adapters, set(ADAPTERS), errors)
    compare('单独凭据输入', credentials, set(standard['credentialOnly']), errors)
    check_common(src, errors)
    registered = registered_actions(src)
    for label, actual, declared, excluded in (
        ('动作', registered, {a['module'] + ':' + a['action'] for a in rows}, set(standard['definitionsWithoutWriter'])),
        ('签名写入位置', writers, {a['writer'] for a in rows}, set(standard['writersWithoutEntry']))):
        compare(label, actual, declared | excluded, errors)
        if declared & excluded:
            errors.append(f'{label} 已登记，需删除例外 {declared & excluded}')
    check_entries(rows, handlers, anchors, errors)
    axios = read(FRONT / 'src/config/axios/index.ts')
    if not all(token in axios for token in ('signatureBusinessOccurredAt', 'X-Signature-Business-Time')):
        errors.append('Axios 缺少统一实际完成时间映射')
    gaps = sum(bool(a.get('gap')) for a in rows)
    print(f'{len(rows)} 个业务分支，{gaps} 个入口待确认，{len(registered)} 个动作定义，'
          f'{len(dialogs)} 个组件，{count} 个弹框，{len(writers)} 处服务调用方法')
    return errors


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--evidence', type=Path, help='本轮测试证据目录')
    parser.add_argument('--report', type=Path, help='生成可筛选 HTML 证据矩阵')
    parser.add_argument('--strict', action='store_true', help='缺入口、缺专项证据或未完成实测时失败')
    args = parser.parse_args()
    standard, rows = inventory()
    errors = check(standard, rows)
    if not errors and (args.report or args.strict or args.evidence):
        errors.extend(report(standard, rows, args))
    for error in errors:
        print('ERROR', error, file=sys.stderr)
    if errors:
        return 1
    print('结构检查通过。运行验证范围见证据矩阵。')
    return 0


if __name__ == '__main__':
    sys.exit(main())
