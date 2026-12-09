const { test } = require('node:test')
const { cases } = require('../helpers/manual-replan-cases.cjs')
for (const [name, run] of Object.entries(cases)) test(`manual replan: ${name}`, run)
