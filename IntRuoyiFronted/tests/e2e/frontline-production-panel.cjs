const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const { parse } = require('vue/compiler-sfc')

const directory = path.resolve(__dirname, '../../src/views/mes/pro/feedback')
const read = (name) => fs.readFileSync(path.join(directory, name), 'utf8').replace(/\r\n/g, '\n')
const panel = read('FrontlineFixedTemplatePanel.vue')
const { descriptor, errors } = parse(panel)
assert.deepEqual(errors, [])

// Use the Vue tree: nested sections (device picker, self-check) have their own closing tags.
function element(className) {
  const matches = []
  function visit(node) {
    const classes = node.props?.find((prop) => prop.name === 'class')
    if (classes?.value.content.split(/\s+/).includes(className)) matches.push(node)
    node.children?.forEach(visit)
  }
  visit(descriptor.template.ast)
  assert.equal(matches.length, 1, `Expected one .${className} in the panel`)
  return matches[0].loc.source
}

// Match complete selectors, keeping media rules separate and later declarations for the same selector.
let stylesheet
function assertStyle(selector, expected, media) {
  if (!stylesheet) {
    const style = descriptor.styles.find((block) => block.scoped && block.lang === 'scss')
    assert.ok(style, 'Missing scoped SCSS in the production panel')
    assert.match(style.content, /@use\s+['"]\.\/frontlineFixedTemplate\.scss['"];/)
    const { css } = require('sass').compileString(style.content, { loadPaths: [directory] })
    stylesheet = require('postcss').parse(css)
  }
  const rules = media
    ? stylesheet.nodes
        .filter((n) => n.type === 'atrule' && n.name === 'media' && n.params === media)
        .flatMap((n) => n.nodes)
    : stylesheet.nodes
  const values = {}
  for (const rule of rules) {
    if (rule.type !== 'rule' || !rule.selectors.includes(selector)) continue
    for (const node of rule.nodes) {
      if (node.type !== 'decl') continue
      // Sass emits grid lines as 1/-1 rather than 1 / -1.
      values[node.prop] = ['grid-row', 'grid-column'].includes(node.prop)
        ? node.value.replace(/\s*\/\s*/g, ' / ')
        : node.value.replace(/\s+/g, ' ')
    }
  }
  for (const [key, value] of Object.entries(expected)) {
    assert.equal(values[key], value, `${media || 'base'} ${selector} ${key}`)
  }
}

let declarations
function declaration(name) {
  if (!declarations) {
    const ts = require('typescript')
    const ast = ts.createSourceFile(
      'panel.ts',
      descriptor.scriptSetup.content,
      ts.ScriptTarget.Latest,
      true
    )
    declarations = new Map()
    for (const stmt of ast.statements) {
      if (ts.isVariableStatement(stmt)) {
        for (const decl of stmt.declarationList.declarations)
          declarations.set(decl.name.getText(), stmt.getText())
      } else if (ts.isFunctionDeclaration(stmt)) declarations.set(stmt.name.text, stmt.getText())
    }
  }
  assert.ok(declarations.has(name), `Missing panel declaration: ${name}`)
  return declarations.get(name)
}

function loadPanelFunctions(names, context) {
  const ts = require('typescript')
  const source = names.map(declaration).join('\n') + `\n;({ ${names.join(', ')} })`
  const { outputText } = ts.transpileModule(source, {
    compilerOptions: { target: ts.ScriptTarget.ES2022 }
  })
  return vm.runInNewContext(outputText, context)
}

module.exports = { panel, element, assertStyle, declaration, loadPanelFunctions }
