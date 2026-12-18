// 在无 Vite 路径别名的 Node 行为测试中使用生产代码的日期解析规则。
const { readFileSync } = require('node:fs')
const { join } = require('node:path')
const ts = require('typescript')
const source = readFileSync(join(__dirname, '../../src/utils/formatTime.ts'), 'utf8')
const { outputText } = ts.transpileModule(source, {
  compilerOptions: { target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.CommonJS, esModuleInterop: true }
})
Function('exports', 'require', outputText)(exports, require)
