const fs = require('node:fs')
const path = require('node:path')
const ts = require('typescript')

module.exports = () => {
  const load = (file, imports) => {
    const module = { exports: {} }
    const source = fs.readFileSync(path.resolve(__dirname, '../..', file), 'utf8')
    const code = ts.transpileModule(source, {
      compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 }
    }).outputText
    Function('require', 'module', 'exports', code)(name => {
      if (!Object.hasOwn(imports, name)) throw new Error('Unexpected dependency: ' + name)
      return imports[name]
    }, module, module.exports)
    return module.exports
  }
  return load('src/utils/errorMessage.ts', {
    '../config/axios/errorCode': load('src/config/axios/errorCode.ts', {})
  })
}
