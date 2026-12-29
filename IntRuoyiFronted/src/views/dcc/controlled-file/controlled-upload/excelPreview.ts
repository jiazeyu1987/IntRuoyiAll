import { read, utils, type WorkBook, type WorkSheet } from 'xlsx'
import type { CSSProperties } from 'vue'

interface PreviewCell {
  address: string
  text: string
  style: CSSProperties
  rowspan: number
  colspan: number
}
interface PreviewRow { index: number; height: number; cells: PreviewCell[] }
export interface SheetPreview { rows: PreviewRow[]; widths: number[]; width: number }
export interface ExcelPreview { names: string[]; preview(name: string): SheetPreview }

// SheetJS 的 cell.s 只保留填充色，从同一工作簿的 XML 读取单元格样式索引。
type WorkbookFiles = Record<string, { content: Uint8Array }>
function readXml(files: WorkbookFiles, path: string) {
  const data = files[path]?.content
  if (!data) return
  const xml = new DOMParser().parseFromString(new TextDecoder().decode(data), 'application/xml')
  if (xml.querySelector('parsererror')) throw new Error('Excel 工作表或格式数据损坏')
  return xml
}

function color(element?: Element | null) {
  const rgb = element?.getAttribute('rgb')
  if (rgb && /^(?:[0-9a-f]{2})?[0-9a-f]{6}$/i.test(rgb)) return '#' + rgb.slice(-6)
}

function readStyles(files: WorkbookFiles) {
  const xml = readXml(files, 'xl/styles.xml')
  if (!xml) return []
  const fonts = xml.querySelectorAll('fonts > font')
  const fills = xml.querySelectorAll('fills > fill')
  const borders = xml.querySelectorAll('borders > border')
  return Array.from(xml.querySelectorAll('cellXfs > xf'), xf => {
    const font = fonts[Number(xf.getAttribute('fontId'))]
    const fill = fills[Number(xf.getAttribute('fillId'))]
    const border = borders[Number(xf.getAttribute('borderId'))]
    const align = xf.querySelector('alignment')
    const style: CSSProperties = {}
    const family = font?.querySelector('name')?.getAttribute('val')
    const size = Number(font?.querySelector('sz')?.getAttribute('val'))
    if (family) style.fontFamily = family
    if (size > 0) style.fontSize = size + 'pt'
    if (font?.querySelector('b:not([val="0"])')) style.fontWeight = 'bold'
    if (font?.querySelector('i:not([val="0"])')) style.fontStyle = 'italic'
    if (font?.querySelector('u')) style.textDecoration = 'underline'
    style.color = color(font?.querySelector('color'))
    style.backgroundColor = color(fill?.querySelector('patternFill > fgColor'))
    const horizontal = align?.getAttribute('horizontal')
    const vertical = align?.getAttribute('vertical')
    if (horizontal === 'left' || horizontal === 'center' || horizontal === 'right') style.textAlign = horizontal
    if (vertical === 'center') style.verticalAlign = 'middle'
    if (vertical === 'top') style.verticalAlign = 'top'
    for (const side of ['Left', 'Right', 'Top', 'Bottom'] as const) {
      const edge = border?.querySelector(side.toLowerCase())
      const line = edge?.getAttribute('style')
      if (!line || line === 'none') continue
      const width = /thick|double/i.test(line) ? 3 : /medium/i.test(line) ? 2 : 1
      const kind = /dash/i.test(line) ? 'dashed' : line === 'dotted' || line === 'double' ? line : 'solid'
      style[`border${side}`] = `${width}px ${kind} ${color(edge?.querySelector('color')) || '#000'}`
    }
    return style
  })
}

function sheetStyles(book: WorkBook, files: WorkbookFiles, index: number, styles: CSSProperties[]) {
  const result = new Map<string, CSSProperties>()
  if (!styles.length) return result
  const rels = readXml(files, 'xl/_rels/workbook.xml.rels')
  const id = (book.Workbook?.Sheets?.[index] as { id?: string } | undefined)?.id
  const target = Array.from(rels?.querySelectorAll('Relationship') || [])
    .find(rel => rel.getAttribute('Id') === id)?.getAttribute('Target')
  if (!target) return result
  const xml = readXml(files, target.startsWith('/') ? target.slice(1) : 'xl/' + target)
  xml?.querySelectorAll('sheetData c[r][s]').forEach(cell => {
    result.set(cell.getAttribute('r')!, styles[Number(cell.getAttribute('s'))])
  })
  return result
}

function layout(sheet: WorkSheet, styles: Map<string, CSSProperties>): SheetPreview {
  const rows: PreviewRow[] = []
  if (!sheet['!ref']) return { rows, widths: [], width: 0 }
  const { s, e } = utils.decode_range(sheet['!ref'])
  // 整列格式可能把有效区域扩到百万行，不能为每个空格创建 DOM 节点。
  if ((e.r - s.r + 1) * (e.c - s.c + 1) > 100000) {
    throw new Error('工作表范围超过 10 万个单元格，无法本地预览，请使用 Excel 核对')
  }
  const columns: number[] = []
  for (let c = s.c; c <= e.c; c++) if (!sheet['!cols']?.[c]?.hidden) columns.push(c)
  const widths = columns.map(c => sheet['!cols']?.[c]?.wpx || 80)
  const visibleRows: number[] = []
  for (let r = s.r; r <= e.r; r++) if (!sheet['!rows']?.[r]?.hidden) visibleRows.push(r)
  const covered = new Set<string>()
  const spans = new Map<string, { rowspan: number; colspan: number }>()
  for (const merge of sheet['!merges'] || []) {
    const rr = visibleRows.filter(r => r >= merge.s.r && r <= merge.e.r)
    const cc = columns.filter(c => c >= merge.s.c && c <= merge.e.c)
    if (!rr.length || !cc.length) continue
    for (const r of rr) for (const c of cc) covered.add(utils.encode_cell({ r, c }))
    const start = utils.encode_cell({ r: rr[0], c: cc[0] })
    covered.delete(start)
    spans.set(start, { rowspan: rr.length, colspan: cc.length })
  }
  for (const r of visibleRows) {
    if (!columns.length) break
    const cells: PreviewCell[] = []
    for (const c of columns) {
      const address = utils.encode_cell({ r, c })
      if (covered.has(address)) continue
      const cell = sheet[address]
      const text = cell?.w ?? (cell?.v != null ? utils.format_cell(cell) : cell?.f ? '=' + cell.f : '')
      const style = styles.get(address) || {}
      cells.push({
        address, text, style: cell?.t === 'n' && !style.textAlign ? { ...style, textAlign: 'right' } : style,
        ...(spans.get(address) || { rowspan: 1, colspan: 1 })
      })
    }
    rows.push({ index: r, height: sheet['!rows']?.[r]?.hpx || 20, cells })
  }
  return { rows, widths, width: widths.reduce((a, b) => a + b, 0) }
}

export function openExcel(bytes: ArrayBuffer, filename: string): ExcelPreview {
  const data = new Uint8Array(bytes)
  const xlsx = /\.xlsx$/i.test(filename)
  if (xlsx ? data[0] !== 0x50 || data[1] !== 0x4b : data[0] !== 0xd0 || data[1] !== 0xcf) {
    throw new Error('Excel 文件格式不符或已加密，请使用未加密的 Excel 工作簿')
  }
  const book = read(data, { type: 'array', cellStyles: true, cellHTML: false, bookFiles: xlsx }) as WorkBook & { files: WorkbookFiles }
  const names = book.SheetNames.filter((_, i) => !book.Workbook?.Sheets?.[i]?.Hidden)
  if (!names.length) throw new Error('Excel 中没有可见工作表')
  const styles = xlsx ? readStyles(book.files) : []
  return {
    names,
    preview(name) {
      const sheet = book.Sheets[name]
      if (!sheet) throw new Error('无法读取工作表内容')
      return layout(sheet, sheetStyles(book, book.files, book.SheetNames.indexOf(name), styles))
    }
  }
}
