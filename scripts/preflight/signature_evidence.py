"""Collect only test identities and outcomes, never raw logs or environment properties."""
from collections import Counter, defaultdict
import json
import os
from pathlib import Path
import re
import subprocess
import sys
from xml.etree import ElementTree
from urllib.parse import quote

ROOT = Path(__file__).resolve().parents[2]
PAGE_RULES = ('R01', 'R02', 'R03', 'R04', 'R10', 'R11')
SIGNING_RULES = frozenset(('R01', 'R02', 'R03', 'R04'))
ENTRY_TEST = 'tests/unit/electronic-signature-entrypoints.test.cjs'


def save(path, data):
    path.write_text(json.dumps(data, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')


def collect_java(directory, classes, since=None):
    # A failed/partial recollection must neither overwrite a complete run nor silently reuse it.
    pending = directory / 'java-collection-pending'
    pending.touch()
    results, seen = [], set()
    backend = ROOT / 'IntRuoyiBackend'
    reports = [*backend.glob('yudao-module-*/target/surefire-reports/TEST-*.xml'),
               *backend.glob('yudao-server/target/surefire-reports/TEST-*.xml')]
    for path in sorted(reports):
        name = path.stem.removeprefix('TEST-').partition('$')[0]
        if name not in classes or (since and path.stat().st_mtime_ns < since.stat().st_mtime_ns):
            continue
        suite = ElementTree.parse(path).getroot()
        cases = suite.findall('testcase')
        if int(suite.attrib['tests']) != len(cases):
            raise ValueError(f'Surefire 用例数量不符 {path.name}')
        for case in cases:
            if case.attrib['classname'].partition('$')[0] != name:
                raise ValueError(f'Surefire 用例归属异常 {path.name}')
            seen.add(name)
            status = 'passed'
            if case.find('skipped') is not None:
                status = 'skipped'
            if case.find('failure') is not None or case.find('error') is not None:
                status = 'failed'
            results.append([case.attrib['classname'], case.attrib['name'], status])
    missing = set(classes) - seen
    if missing:
        raise ValueError(f'缺少 Surefire 报告 {sorted(missing)}')
    temp = directory / 'java.json.tmp'
    save(temp, results)
    temp.replace(directory / 'java.json')
    pending.unlink()
    return all(status == 'passed' for _, _, status in results)


def is_node_test(test):
    return re.fullmatch(
        r'tests/(?:unit/[\w.-]+\.test\.cjs|e2e/[\w.-]+-static\.spec\.c?js|'
        r'approval-center-ac07-frontline-candidate-round2\.test\.mjs|'
        r'frontline-pqc-review-history-view\.test\.mjs|e2e/edhr-deviation-eight-regression\.spec\.cjs)', test) is not None


def run_node(directory, files):
    logs = directory / 'node'
    logs.mkdir(exist_ok=True)
    ok = True
    for test in files:
        if not is_node_test(test):
            raise ValueError(f'只执行本地单测及静态检查 {test}')
        path = logs / (Path(test).name + '.tap')
        with path.open('wb') as stream:
            result = subprocess.run(['node', '--test', '--test-reporter=tap', test],
                                    cwd=ROOT / 'IntRuoyiFronted', stdout=stream, stderr=subprocess.STDOUT)
        if result.returncode:
            print(f'失败 {test}')
            ok = False
    return ok


def read_tap(path):
    data = path.read_text(encoding='utf-8')
    counts = {}
    for key in ('tests', 'pass', 'fail', 'cancelled', 'skipped', 'todo'):
        matches = re.findall(rf'^# {key} (\d+)\s*$', data, re.M)
        if len(matches) != 1:
            raise ValueError(f'{path.name} TAP 报告不完整')
        counts[key] = int(matches[0])
    if not counts['tests'] or sum(v for k, v in counts.items() if k != 'tests') != counts['tests']:
        raise ValueError(f'{path.name} TAP 测试数量不符')
    if not re.search(rf"^1\.\.{counts['tests']}\s*$", data, re.M):
        raise ValueError(f'{path.name} TAP 计划数量不符')
    return counts


def checked_dialogs(data, rows, errors):
    expected = {ref for row in rows for ref in row.get('dialogs', [])}
    found = re.findall(r'^ok \d+ - entry:([^:\r\n]+\.vue):(\w+)\s*$', data, re.M)
    passed = {file + '#' + handler for file, handler in found}
    if len(found) != len(passed):
        errors.append('弹框检查结果重复')
    errors.extend('缺少弹框提交方法检查 ' + ref for ref in sorted(expected - passed))
    errors.extend('弹框检查未匹配当前入口 ' + ref for ref in sorted(passed - expected))
    for row in rows:
        row['checkedDialogs'] = sorted(passed.intersection(row.get('dialogs', [])))


def read_evidence(directory, rows, rules):
    tests, pages, errors = defaultdict(Counter), defaultdict(list), []
    totals = {'Java': Counter(), 'Node': Counter()}
    if not directory:
        return tests, pages, totals, errors
    config = regression()
    if (directory / 'java-collection-pending').exists():
        raise ValueError('Java 报告收集未完成，不能使用原有结果。请重新收集完整的 Surefire 报告。')
    java = directory / 'java.json'
    if java.exists():
        seen, instances = set(), set()
        for cls, name, status in json.loads(java.read_text(encoding='utf-8')):
            if status not in ('passed', 'failed', 'skipped'):
                raise ValueError('Java 结果状态无效')
            if (cls, name) in instances or not name.strip() or cls.partition('$')[0] not in config['java']:
                raise ValueError(f'重复或未登记的测试结果 {cls}#{name}')
            instances.add((cls, name))
            short = cls.split('.')[-1]
            seen.add(cls.partition('$')[0])
            ref = short + '#' + re.split(r'[\[(]', name)[0]
            tests[ref][status] += 1
            totals['Java'][status] += 1
        if set(config['java']) - seen:
            errors.append('缺少 Java 测试类 ' + ', '.join(sorted(set(config['java']) - seen)))
    else:
        errors.append('缺少本轮 java.json')
    for test in config['node']:
        path = directory / 'node' / (Path(test).name + '.tap')
        if not path.is_file():
            errors.append('未运行 ' + test)
            continue
        counts = read_tap(path)
        if test == ENTRY_TEST:
            checked_dialogs(path.read_text(encoding='utf-8'), rows, errors)
        tests[test].update(passed=counts['pass'], failed=counts['fail'] + counts['cancelled'],
                           skipped=counts['skipped'] + counts['todo'])
        totals['Node'].update(tests[test])
    for language, counts in totals.items():
        if counts['failed'] or counts['skipped']:
            errors.append(f'{language} 有失败或跳过 {dict(counts)}')
    path = directory / 'pages.json'
    if path.is_file():
        ids = {a['id'] for a in rows}
        for event in json.loads(path.read_text(encoding='utf-8-sig')):
            if event['id'] not in ids or event['rule'] not in rules or not event['note'].strip():
                raise ValueError('页面证据未对应有效动作、规则及说明')
            if event.get('kind') not in ('signing', 'readback'):
                raise ValueError('页面证据需区分签署操作和回读')
            if event['kind'] == 'readback' and event['rule'] in ('R01', 'R02'):
                raise ValueError('只回读签名不能证明弹框或凭据操作')
            file = directory / event['file']
            if (not file.resolve().is_relative_to((directory / 'pages').resolve())
                    or not file.resolve().is_relative_to(directory.resolve())
                    or not file.is_file() or file.stat().st_size == 0):
                raise ValueError(f'页面证据文件无效 {file}')
            if event['status'] not in ('passed', 'failed'):
                raise ValueError('页面验证状态无效')
            if event['status'] == 'failed':
                errors.append(f"页面验证失败 {event['id']} {event['rule']}")
            pages[event['id'], event['rule']].append(event)
    return tests, pages, totals, errors


def regression():
    path = ROOT / 'config/electronic-signature/regression.json'
    return json.loads(path.read_text(encoding='utf-8'))


def state(counts):
    if counts['failed']:
        return '失败'
    if counts['skipped']:
        return '含跳过'
    if counts['passed']:
        return f"通过 {counts['passed']}"
    return '未执行'


def report(standard, rows, args):
    rules = standard['rules']
    tests, pages, totals, errors = read_evidence(args.evidence, rows, rules)
    shared = {r: [[t, state(tests[t])] for t in rule['tests']] for r, rule in rules.items()}
    common_ok = all(s.startswith('通过') for checks in shared.values() for _, s in checks)
    stats = Counter()
    by_rule = {key: Counter() for key in rules}
    if args.evidence:
        refs = {t for rule in rules.values() for t in rule['tests']}
        refs.update(t for row in rows for group in row['tests'].values() for t in group)
        errors.extend('本轮缺少测试结果 ' + t for t in sorted(refs - set(t for t in tests if tests[t])))
        if args.report:
            for events in pages.values():
                for event in events:
                    relative = os.path.relpath(args.evidence / event['file'], args.report.parent)
                    event['link'] = quote(Path(relative).as_posix())
    for row in rows:
        row['cells'] = {}
        for key in rules:
            refs = row['tests'].get(key, [])
            checks = [[t, state(tests[t])] for t in refs]
            events = pages.get((row['id'], key), [])
            if any(e['status'] == 'failed' for e in events) or any(s == '失败' for _, s in checks):
                status = '失败'
            elif any(not s.startswith('通过') for _, s in checks):
                status = '未完成'
            elif events:
                status = '页面'
            elif checks:
                status = '关联'
            elif key in ('R01', 'R03') and row.get('checkedDialogs') and not row.get('gap'):
                status = '结构'
            else:
                status = '待补'
            stats[status] += 1
            by_rule[key][status] += 1
            row['cells'][key] = [status, checks, events]
        stats['入口待确认'] += bool(row.get('gap'))
        stats['已关联测试的动作'] += bool(row['tests'])
        stats['有页面证据'] += any(c[0] == '页面' for c in row['cells'].values())
        verified_kinds = {e['kind'] for status, _, events in row['cells'].values()
                          if status == '页面' for e in events}
        row['pageScope'] = ('签署操作' if 'signing' in verified_kinds else
                            '仅回读' if 'readback' in verified_kinds else '')
        if row['pageScope']:
            stats['动作' + row['pageScope']] += 1
        # 旧记录能显示两种时间，但不能证明本轮弹框的时间选择或签名时钟行为。
        row['missingPages'] = [
            r for r in PAGE_RULES if row['cells'][r][0] != '页面'
            or (r in SIGNING_RULES and not any(e['kind'] == 'signing' for e in row['cells'][r][2]))
        ]
        stats['页面必验项不全'] += bool(row['missingPages'])
        row['evidenceComplete'] = (common_ok and not errors and not row.get('gap') and not row['missingPages']
                                   and all(cell[0] in ('页面', '关联') for cell in row['cells'].values()))
        stats['证据项齐全'] += row['evidenceComplete']
    print('验证统计', json.dumps({'tests': totals, 'cells': stats, 'rules': by_rule}, ensure_ascii=False))
    pending = []
    if not args.evidence:
        pending.append('尚未加载本轮测试证据')
    if any(stats[key] for key in ('入口待确认', '待补', '未完成', '失败', '结构', '页面必验项不全')):
        pending.append('逐项验收未完成，详见矩阵中的入口、待补、未完成、失败及页面必验项')
    if not common_ok:
        pending.append('公共测试未全部通过')
    if args.report:
        args.report.parent.mkdir(parents=True, exist_ok=True)
        data = json.dumps(dict(rows=rows, rules=rules, common=shared, totals=totals, stats=stats,
                               byRule=by_rule, issues=errors + pending, pageRules=PAGE_RULES),
                          ensure_ascii=False, separators=(',', ':')).replace('<', '\\u003c')
        src = Path(__file__).with_name('signature_matrix.html').read_text(encoding='utf-8')
        if src.count('/*DATA*/') != 1:
            raise ValueError('证据矩阵模板缺少唯一数据位置')
        args.report.write_text(src.replace('/*DATA*/', data), encoding='utf-8')
    return errors + pending if args.strict else errors


if __name__ == '__main__':
    import argparse
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('command', choices=['collect-java', 'run-node'])
    parser.add_argument('directory', type=Path)
    parser.add_argument('--since', type=Path, help='只收集此标记文件创建以来的 Java 报告')
    args = parser.parse_args()
    args.directory.mkdir(exist_ok=True, parents=True)
    config = regression()
    ok = (collect_java(args.directory, config['java'], args.since) if args.command == 'collect-java'
          else run_node(args.directory, config['node']))
    sys.exit(0 if ok else 1)
