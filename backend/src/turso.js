// 輕量 Turso (libSQL) HTTP 用戶端：使用 Hrana over HTTP v2 pipeline
// 不依賴任何 npm 套件，可同時跑在 Cloudflare Pages Functions、Workers 與 Node 18+
// 文件：https://docs.turso.tech/sdk/http/reference

export class DbError extends Error {
  constructor(message, cause) {
    super(message);
    this.name = 'DbError';
    this.cause = cause;
  }
}

function toHttpUrl(url) {
  if (!url) throw new DbError('TURSO_DATABASE_URL 未設定');
  let u = url.trim();
  if (u.startsWith('libsql://')) u = 'https://' + u.slice('libsql://'.length);
  if (u.startsWith('wss://')) u = 'https://' + u.slice('wss://'.length);
  if (u.startsWith('ws://')) u = 'http://' + u.slice('ws://'.length);
  return u.replace(/\/+$/, '');
}

function encodeArg(v) {
  if (v === null || v === undefined) return { type: 'null' };
  if (typeof v === 'boolean') return { type: 'integer', value: v ? '1' : '0' };
  if (typeof v === 'bigint') return { type: 'integer', value: v.toString() };
  if (typeof v === 'number') {
    if (Number.isInteger(v)) return { type: 'integer', value: String(v) };
    return { type: 'float', value: v };
  }
  return { type: 'text', value: String(v) };
}

function decodeValue(cell) {
  if (!cell) return null;
  switch (cell.type) {
    case 'null': return null;
    case 'integer': {
      const n = Number(cell.value);
      return Number.isSafeInteger(n) ? n : cell.value;
    }
    case 'float': return Number(cell.value);
    case 'text': return cell.value;
    case 'blob': return cell.base64;
    default: return cell.value ?? null;
  }
}

function toResult(res) {
  const cols = (res.cols || []).map((c) => c.name);
  const rows = (res.rows || []).map((r) => {
    const o = {};
    r.forEach((cell, i) => { o[cols[i]] = decodeValue(cell); });
    return o;
  });
  return {
    rows,
    columns: cols,
    rowsAffected: res.affected_row_count ?? 0,
    lastInsertRowid: res.last_insert_rowid ?? null,
  };
}

/**
 * @param {{TURSO_DATABASE_URL:string, TURSO_AUTH_TOKEN?:string}} env
 */
export function createDb(env, fetchImpl = fetch) {
  const base = toHttpUrl(env.TURSO_DATABASE_URL);
  const token = env.TURSO_AUTH_TOKEN;

  async function send(requests) {
    let resp;
    try {
      resp = await fetchImpl(`${base}/v2/pipeline`, {
        method: 'POST',
        headers: {
          'content-type': 'application/json',
          ...(token ? { authorization: `Bearer ${token}` } : {}),
        },
        body: JSON.stringify({ requests: [...requests, { type: 'close' }] }),
      });
    } catch (e) {
      throw new DbError(`無法連線到 Turso：${e.message}`, e);
    }
    const text = await resp.text();
    if (!resp.ok) throw new DbError(`Turso HTTP ${resp.status}: ${text.slice(0, 300)}`);
    try {
      return JSON.parse(text).results || [];
    } catch (e) {
      throw new DbError('Turso 回應不是 JSON', e);
    }
  }

  const toStmt = (s) => ({ sql: s.sql, args: (s.args || []).map(encodeArg) });

  async function pipeline(stmts) {
    const results = await send(stmts.map((s) => ({ type: 'execute', stmt: toStmt(s) })));
    return stmts.map((s, i) => {
      const r = results[i];
      if (!r) throw new DbError('Turso 回應缺少結果');
      if (r.type === 'error') throw new DbError(`SQL 錯誤：${r.error?.message || 'unknown'} | ${s.sql.slice(0, 120)}`);
      return toResult(r.response.result);
    });
  }

  // 以 Hrana batch + 條件步驟實作交易：任一句失敗就 ROLLBACK
  async function transaction(stmts) {
    const steps = [{ stmt: { sql: 'BEGIN' } }];
    stmts.forEach((s, i) => steps.push({ stmt: toStmt(s), condition: { type: 'ok', step: i } }));
    const last = steps.length - 1;
    steps.push({ stmt: { sql: 'COMMIT' }, condition: { type: 'ok', step: last } });
    steps.push({ stmt: { sql: 'ROLLBACK' }, condition: { type: 'not', cond: { type: 'ok', step: last + 1 } } });
    const [r] = await send([{ type: 'batch', batch: { steps } }]);
    if (!r) throw new DbError('Turso 回應缺少結果');
    if (r.type === 'error') throw new DbError(`SQL 錯誤：${r.error?.message || 'unknown'}`);
    const br = r.response.result;
    for (let i = 1; i <= stmts.length; i++) {
      const err = br.step_errors?.[i];
      if (err) throw new DbError(`SQL 錯誤：${err.message || 'unknown'} | ${stmts[i - 1].sql.slice(0, 120)}`);
    }
    if (br.step_errors?.[last + 1]) throw new DbError(`COMMIT 失敗：${br.step_errors[last + 1].message}`);
    return br.step_results.slice(1, 1 + stmts.length).map((x) => toResult(x || {}));
  }

  return {
    /** 執行單一 SQL */
    async execute(sql, args = []) {
      const [r] = await pipeline([{ sql, args }]);
      return r;
    },
    /** 取第一列 */
    async first(sql, args = []) {
      const r = await this.execute(sql, args);
      return r.rows[0] || null;
    },
    /** 取全部列 */
    async all(sql, args = []) {
      return (await this.execute(sql, args)).rows;
    },
    /** 以交易方式批次執行（全部成功或全部回滾） */
    async batch(stmts) {
      return transaction(stmts);
    },
    /** 非交易的多句執行（例如 migration） */
    async many(stmts) {
      return pipeline(stmts);
    },
  };
}

/** 把多句 SQL 檔案切成單句（處理字串內的分號） */
export function splitSql(sqlText) {
  const out = [];
  let cur = '';
  let inStr = false;
  let lineComment = false;
  for (let i = 0; i < sqlText.length; i++) {
    const ch = sqlText[i];
    const next = sqlText[i + 1];
    if (lineComment) {
      if (ch === '\n') { lineComment = false; cur += ch; }
      continue;
    }
    if (!inStr && ch === '-' && next === '-') { lineComment = true; i++; continue; }
    if (ch === "'") {
      if (inStr && next === "'") { cur += "''"; i++; continue; }
      inStr = !inStr;
    }
    if (ch === ';' && !inStr) {
      if (cur.trim()) out.push(cur.trim());
      cur = '';
      continue;
    }
    cur += ch;
  }
  if (cur.trim()) out.push(cur.trim());
  return out;
}
