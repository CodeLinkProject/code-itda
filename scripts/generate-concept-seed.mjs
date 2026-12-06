import { readFileSync, writeFileSync } from 'node:fs'
import { fileURLToPath } from 'node:url'
const root = new URL('../', import.meta.url)
const concepts = JSON.parse(readFileSync(new URL('database/concepts-db.json', root), 'utf8'))
const expectedUnits = [
  ['DB-01-01', '데이터 모델링의 이해', 5],
  ['DB-01-02', '데이터 모델과 SQL', 5],
  ['DB-02-01', 'SQL 기본', 8],
  ['DB-02-02', 'SQL 활용', 8],
  ['DB-02-03', '관리 구문', 4],
]
const expected = expectedUnits.flatMap(([code, , count]) => Array.from({ length: count }, (_, i) => code + '-' + String(i + 1).padStart(2, '0')))
if (concepts.length !== 30 || expected.some((code, i) => concepts[i]?.code !== code)) throw new Error('Curriculum codes must match the agreed 30 codes')
const quote = value => "'" + String(value).replaceAll("'", "''") + "'"
const sqlText = value => String(value).includes('\n')
  ? 'CONCAT(' + String(value).split('\n').map(quote).join(', CHAR(10), ') + ')'
  : quote(value)
const lines = [
  '-- Generated from concepts-db.json; edit JSON then run node scripts/generate-concept-seed.mjs.',
  '-- Human content review required before release. Re-running inserts missing codes only.',
  "INSERT INTO subjects (subject_code, name, display_order) SELECT 'DB', '데이터베이스', 1 WHERE NOT EXISTS (SELECT 1 FROM subjects WHERE subject_code='DB');",
]
for (const [code, name, order] of [['DB-01', '데이터 모델링의 이해', 1], ['DB-02', 'SQL 기본 및 활용', 2]]) {
  lines.push('INSERT INTO subject_areas (subject_id, area_code, name, display_order) SELECT id, ' + quote(code) + ', ' + quote(name) + ', ' + order + " FROM subjects WHERE subject_code='DB' AND NOT EXISTS (SELECT 1 FROM subject_areas WHERE area_code=" + quote(code) + ');')
}
for (const [i, [code, name]] of expectedUnits.entries()) {
  lines.push('INSERT INTO subject_units (area_id, unit_code, name, display_order) SELECT id, ' + quote(code) + ', ' + quote(name) + ', ' + (i + 1) + ' FROM subject_areas WHERE area_code=' + quote(code.slice(0, 5)) + ' AND NOT EXISTS (SELECT 1 FROM subject_units WHERE unit_code=' + quote(code) + ');')
}
for (const [i, c] of concepts.entries()) {
  for (const field of ['title', 'summary', 'content', 'example', 'dialectNote']) {
    if (typeof c[field] !== 'string' || !c[field].trim()) throw new Error(c.code + ': missing ' + field)
  }
  const values = [c.code, c.title, c.summary, c.content, c.example, c.dialectNote].map(sqlText).join(', ')
  lines.push('INSERT INTO concepts (unit_id, concept_code, title, summary, content, example, dialect_note, display_order) SELECT id, ' + values + ', ' + (i + 1) + ' FROM subject_units WHERE unit_code=' + quote(c.code.slice(0, 8)) + ' AND NOT EXISTS (SELECT 1 FROM concepts WHERE concept_code=' + quote(c.code) + ');')
}
writeFileSync(new URL('database/004_concept_seed.sql', root), lines.join('\n') + '\n', 'utf8')
console.log('Generated ' + concepts.length + ' concepts at ' + fileURLToPath(new URL('database/004_concept_seed.sql', root)))