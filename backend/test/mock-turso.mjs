// 本機測試用：以 node:sqlite 模擬 Turso Hrana-over-HTTP /v2/pipeline 端點
import { createServer } from 'node:http';
import { DatabaseSync } from 'node:sqlite';
import { readFileSync } from 'node:fs';

function argValue(a) {
  if (!a || a.type === 'null') return null;
  if (a.type === 'integer') return Number(a.value);
  if (a.type === 'float') return Number(a.value);
  if (a.type === 'text') return a.value;
  if (a.type === 'blob') return Buffer.from(a.base64, 'base64');
  return null;
}

function cell(v) {
  if (v === null || v === undefined) return { type: 'null' };
  if (typeof v === 'bigint') return { type: 'integer', value: v.toString() };
  if (typeof v === 'number') return Number.isInteger(v) ? { type: 'integer', value: String(v) } : { type: 'float', value: v };
  if (v instanceof Uint8Array) return { type: 'blob', base64: Buffer.from(v).toString('base64') };
  return { type: 'text', value: String(v) };
}

export function startMockTurso({ schema = true, seed = true } = {}) {
  const db = new DatabaseSync(':memory:');
  if (schema) db.exec(readFileSync(new URL('../../database/schema.sql', import.meta.url), 'utf8'));
  if (seed) db.exec(readFileSync(new URL('../../database/seed.sql', import.meta.url), 'utf8'));

  function execStmt(stmt) {
    const sql = stmt.sql;
    const args = (stmt.args || []).map(argValue);
    const head = sql.trim().slice(0, 10).toUpperCase();
    if (/^(BEGIN|COMMIT|ROLLBACK)/.test(head)) {
      db.exec(sql);
      return { cols: [], rows: [], affected_row_count: 0, last_insert_rowid: null };
    }
    const st = db.prepare(sql);
    const cols = st.columns();
    if (cols.length > 0) {
      const rows = st.all(...args);
      return {
        cols: cols.map((c) => ({ name: c.name })),
        rows: rows.map((r) => cols.map((c) => cell(r[c.name]))),
        affected_row_count: 0,
        last_insert_rowid: null,
      };
    }
    const info = st.run(...args);
    return { cols: [], rows: [], affected_row_count: Number(info.changes), last_insert_rowid: String(info.lastInsertRowid) };
  }

  function evalCond(cond, results, errors) {
    if (!cond) return true;
    switch (cond.type) {
      case 'ok': return results[cond.step] !== undefined && results[cond.step] !== null && !errors[cond.step];
      case 'error': return !!errors[cond.step];
      case 'not': return !evalCond(cond.cond, results, errors);
      case 'and': return cond.conds.every((c) => evalCond(c, results, errors));
      case 'or': return cond.conds.some((c) => evalCond(c, results, errors));
      default: return false;
    }
  }

  const stats = { requests: 0, statements: 0 };
  const server = createServer((req, res) => {
    let body = '';
    req.on('data', (c) => { body += c; });
    req.on('end', () => {
      if (req.url !== '/v2/pipeline' || req.method !== 'POST') {
        res.writeHead(404); res.end('not found'); return;
      }
      stats.requests++;
      const { requests } = JSON.parse(body);
      const results = requests.map((r) => {
        if (r.type === 'close') return { type: 'ok', response: { type: 'close' } };
        if (r.type === 'execute') {
          stats.statements++;
          try { return { type: 'ok', response: { type: 'execute', result: execStmt(r.stmt) } }; } catch (e) { return { type: 'error', error: { message: e.message } }; }
        }
        if (r.type === 'batch') {
          const step_results = []; const step_errors = [];
          r.batch.steps.forEach((s, i) => {
            if (!evalCond(s.condition, step_results, step_errors)) { step_results[i] = null; step_errors[i] = null; return; }
            stats.statements++;
            try { step_results[i] = execStmt(s.stmt); step_errors[i] = null; } catch (e) { step_results[i] = null; step_errors[i] = { message: e.message }; }
          });
          return { type: 'ok', response: { type: 'batch', result: { step_results, step_errors } } };
        }
        return { type: 'error', error: { message: `unsupported ${r.type}` } };
      });
      res.writeHead(200, { 'content-type': 'application/json' });
      res.end(JSON.stringify({ baton: null, base_url: null, results }));
    });
  });
  return new Promise((resolve) => {
    server.listen(0, '127.0.0.1', () => {
      const { port } = server.address();
      resolve({ url: `http://127.0.0.1:${port}`, db, stats, close: () => new Promise((r) => server.close(r)) });
    });
  });
}
