const { readFileSync } = require('node:fs')
const { resolve } = require('node:path')
const ts = require('typescript')

const source = readFileSync(resolve(__dirname, '../../src/utils/decimalDisplay.ts'), 'utf8')
const { outputText } = ts.transpileModule(source, {
  compilerOptions: { target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.CommonJS }
})
Function('exports', outputText)(exports)

exports.requireDisplay = (name) => {
  if (name === '@/utils/decimalDisplay') return exports
  if (name === '@/directives/decimalDisplay') {
    const directive = {}
    const { outputText } = ts.transpileModule(readFileSync(resolve(__dirname, '../../src/directives/decimalDisplay.ts'), 'utf8'), {
      compilerOptions: { target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.CommonJS }
    })
    Function('exports', 'require', outputText)(directive, exports.requireDisplay)
    return directive
  }
  return require(name)
}
