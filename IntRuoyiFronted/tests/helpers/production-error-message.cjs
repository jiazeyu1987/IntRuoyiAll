const fs = require('node:fs')
const path = require('node:path')
const ts = require('typescript')
const root = path.resolve(__dirname, '../..')
const modules = new Map()
function load(file) {
  if (modules.has(file)) return modules.get(file)
  const module = { exports: {} }
  const source = fs.readFileSync(file, 'utf8')
  const code = ts.transpileModule(source, { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 } }).outputText
  Function('require', 'module', 'exports', code)(id => load(path.resolve(path.dirname(file), id + '.ts')), module, module.exports)
  modules.set(file, module.exports)
  return module.exports
}
module.exports = load(path.join(root, 'src/utils/errorMessage.ts'))
