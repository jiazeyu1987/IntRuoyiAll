const fs = require('node:fs')
const path = require('node:path')
const ts = require('typescript')
const vm = require('node:vm')

const time = {}
const source = fs.readFileSync(path.resolve(__dirname, '../../src/components/SignatureCredentialInput/signatureTime.ts'), 'utf8')
const code = ts.transpileModule(source, {
  compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 }
}).outputText
vm.runInNewContext(code, { exports: time, Error })

module.exports = fields => {
  const session = time.createSignature()
  session.bind(() => fields)
  return session
}
