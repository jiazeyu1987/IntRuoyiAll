const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const ts = require('typescript')

function load(name) {
  const source = fs.readFileSync(
    require.resolve('../../src/views/dcc/controlled-file/dashboard/' + name + '.ts'),
    'utf8'
  )
  const out = {}
  new Function(
    'exports',
    'require',
    ts.transpile(source, {
      module: ts.ModuleKind.CommonJS,
      target: ts.ScriptTarget.ES2022
    })
  )(out, () => model)
  return out
}
const model = load('model')
const { projectLayout } = load('design')
const current = {
  id: '3',
  master: '1',
  folder: 'a',
  qms: true,
  changeKind: 'REVISION',
  uploaded: '2026-01-08'
}
const retired = {
  ...current,
  id: '2',
  folder: 'b',
  archiveKind: '升版替换',
  uploaded: '2025-12-01'
}
const first = { ...retired, id: '1', folder: null, changeKind: 'NEW', uploaded: '2025-02-01' }
const moved = { ...first, master: '2', id: '4', qms: false, archiveKind: '目录迁入' }
const report = {
  month: '2026-01',
  canQms: true,
  canArchive: true,
  folders: [
    { id: 'a', parent: 'other', name: '作废文件', archive: false },
    { id: 'other', parent: '0', name: '一级', archive: false },
    { id: 'b', parent: '0', name: '一级', archive: true }
  ],
  files: [first, retired, current, moved]
}

test('目录按 ID 和归档位置分开，允许重名、空目录、改名和移动', () => {
  const tree = model.hierarchy(report, 'qms')
  assert.deepEqual(tree.rows, [current])
  assert.deepEqual(tree.children[0].children[0].rows, [current])
  const changed = structuredClone(report)
  changed.folders[0].parent = '0'
  changed.folders[0].name = '新版'
  const next = model.hierarchy(changed, 'qms')
  assert.equal(next.children[0].name, '新版')
  assert.equal(next.children[1].rows.length, 0)
  const archive = model.hierarchy(report, 'archive')
  assert.deepEqual(archive.direct, [first, moved])
  assert.equal(archive.rows.length, 3)
  assert.deepEqual(archive.children[0].rows, [retired])
})

test('历史升版次数与文件份数分开，月份跨年且不把其他文件库的归档算进 QMS 活动', () => {
  const data = model.summarize(report)
  assert.deepEqual(
    data.metrics.qms.map((g) => g.rows.length),
    [1, 3, 0, 1, 2]
  )
  assert.deepEqual(
    data.metrics.archive.map((g) => g.rows.length),
    [2, 1, 2, 0, 1]
  )
  assert.deepEqual(data.ranking, [[current, retired]])
  assert.equal(data.months[0].key, '2025-02')
  assert.deepEqual(data.months[0].first, [first])
  assert.deepEqual(data.months[10].revisions, [retired])
  assert.deepEqual(data.months[11].revisions, [current])
})

test('拒绝损坏目录，权限不足不能显示为已统计零份', () => {
  const data = structuredClone(report)
  data.folders[1].parent = 'a'
  assert.throws(() => model.hierarchy(data, 'qms'), /循环/)
  data.folders[1].parent = 'missing'
  assert.throws(() => model.hierarchy(data, 'qms'), /上级/)
  assert.equal(model.summarize({ ...report, canArchive: false }).metrics.qms[1].allowed, false)
})

test('只读取 GoView 文控组件属性，过滤其他组件和隐藏组件', () => {
  const block = model.layout('qms')[0]
  const panel = {
    key: 'DccPanel',
    option: { ...block, title: '编辑后的标题' },
    attr: { x: 20, y: 10, w: 900, h: 100 }
  }
  const project = {
    id: 8,
    content: JSON.stringify({
      componentList: [{ key: 'Other' }, panel, { ...panel, status: { hide: true } }]
    })
  }
  const result = projectLayout(project, 'qms')
  assert.equal(result.blocks.length, 1)
  assert.equal(result.blocks[0].title, '编辑后的标题')
  assert.equal(result.blocks[0].w, 900)
  assert.throws(() => projectLayout(project, 'archive'), /缺少文控组件/)
})

test('主要目录展开后仅计一次，保留本级、兄弟和其他文件', () => {
  const copy = structuredClone(report)
  copy.files.push(...Array.from({ length: 150 }, (_, i) => ({ ...current, id: String(10 + i) })))
  copy.folders.push({ id: 'c', name: '补充', parent: '0', archive: false })
  copy.files.push({ ...current, id: '6', folder: 'other' }, { ...current, id: '7', folder: 'c' })
  const root = model.hierarchy(copy, 'qms')
  assert.equal(model.mainBranch(root).id, 'other')
  const tiles = model.folderTiles(root)
  assert.deepEqual(
    tiles.map((t) => t.node.rows.length),
    [151, 1, 1]
  )
  for (const t of tiles)
    assert.ok(Math.abs((t.w * t.h) / (924 * 374) - t.node.rows.length / 153) < 1e-10)
  assert.equal(new Set(tiles.flatMap((t) => t.node.rows)).size, 153)
  assert.deepEqual(model.folderTiles({ ...root, children: [], direct: [], rows: [] }), [])
})
test('目录按当前文件主键追溯可见版本，不推断历史目录，切换不影响归档', () => {
  const copy = structuredClone(report)
  copy.files.push({ ...current, id: '8', master: '12', folder: 'other' })
  const filtered = model.summarize(copy, 'a')
  assert.deepEqual(
    filtered.trail.map((t) => t.id),
    ['0', 'other', 'a']
  )
  assert.deepEqual(filtered.activity, [current, retired, first])
  assert.deepEqual(filtered.current, [current])
  assert.equal(filtered.archive.length, 3)
  assert.equal(model.summarize(copy, 'direct-other').activity[0].id, '8')
  assert.deepEqual(model.summarize(copy, 'deleted').activity, [])
  assert.equal(model.summarize(copy).activity.length, 4)
})

test('按北京时间统计近30天，跨年并区分首次上传和线下升版', () => {
  const rows = model.summarize(report).activity
  const days = model.dailyActivity(rows, 30, new Date('2026-01-07T16:03:00Z'))
  assert.equal(days[0].key, '2025-12-10')
  assert.equal(days[29].key, '2026-01-08')
  assert.deepEqual(days[29].revisions, [current])
  assert.equal(days.flatMap((d) => d.first.concat(d.revisions)).length, 1)
})
test('本月趋势从北京时间月初开始，包含当天且不混入前月数据', () => {
  const rows = model.summarize(report).activity
  const days = model.dailyActivity(rows, 0, new Date('2026-01-07T16:03:00Z'), '2026-01')
  assert.equal(days.length, 8)
  assert.equal(days[0].key, '2026-01-01')
  assert.deepEqual(days[7].revisions, [current])
  assert.equal(days.flatMap((d) => d.first.concat(d.revisions)).length, 1)
  const previous = model.dailyActivity([], 0, new Date('2024-03-01'), '2024-02')
  assert.equal(previous.length, 29)
  assert.equal(previous[28].key, '2024-02-29')
})
