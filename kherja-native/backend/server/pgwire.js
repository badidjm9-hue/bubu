// BUBU backend — zero-dependency PostgreSQL wire-protocol client (Phase 8).
//
// WHY THIS FILE EXISTS
// --------------------
// The backend is zero-npm-dependency by design (node:http + node:sqlite +
// node:crypto only; see backend/server/package.json: "dependencies": {}).
// Adding the `pg` npm package would break that policy and needs a registry
// at install time, so the Postgres driver is implemented here directly on
// the PostgreSQL wire protocol (v3.0) with node:net / node:tls / node:crypto
// only. No `pg` package, no new dependency, no package.json change.
//
// WHAT IT DOES
// ------------
// - TCP connect + StartupMessage, auth: trust (AuthenticationOk), cleartext,
//   MD5, and SCRAM-SHA-256 (the default on PostgreSQL 16; implemented in
//   full with node:crypto PBKDF2-HMAC-SHA256 — see scramSha256()).
// - Optional TLS upgrade for sslmode=require / verify-ca / verify-full
//   (SSLRequest 80877103, then node:tls over the same socket).
// - Extended query protocol (Parse/Bind/Describe/Execute/Sync) for
//   parameterised statements; simple query protocol (Query) for
//   multi-statement DDL / exec().
// - Result normalisation to SQLite semantics, so the ~360 existing call
//   sites in server.js / bubu.js / push.js work unchanged:
//     * NUMERIC / DOUBLE PRECISION / integers -> JS Number
//     * BOOLEAN -> 1 / 0 (SQLite stores flags as INTEGER 0/1)
//     * TIMESTAMPTZ / TIMESTAMP -> ISO-8601 'Z' string (as stored in SQLite)
//     * DATE -> 'YYYY-MM-DD' string; TEXT/JSON stays a string
//     * COUNT(*) (int8) -> JS Number
// - SQL rewriting for the SQLite dialect the codebase speaks:
//     * `?` placeholders -> $1, $2, ... (outside string literals/comments)
//     * bare `rowid` -> `ctid` (one call site orders by rowid)
//     * `LIKE` -> `ILIKE` (SQLite LIKE is case-insensitive for ASCII)
//     * boolean-column literals `is_online = 1` / `is_active = 0` /
//       `notifications_enabled = 1` / `is_available = 1` -> TRUE / FALSE
//       (PG booleans reject `= 1`). Every INTEGER 0/1 flag column in the
//       schema must be listed in BOOL_COLUMNS below — `is_available`
//       (menu_items, Phase 9) was missing and 500'd GET /restaurants/:id
//       on Postgres until the 2026-12-01 live PG test caught it. Bound
//       params need no rewrite: PG accepts '1'/'0' as boolean input.
// - Error normalisation to SQLite-style messages, because server.js matches
//   on them (ratings insert + sync_records insert check
//   `e.message.includes('UNIQUE')` to return 409):
//     * 23505 unique_violation   -> 'UNIQUE constraint failed: ...'
//     * 23503 foreign_key_violation -> 'FOREIGN KEY constraint failed: ...'
//     * 23514 check_violation    -> 'CHECK constraint failed: ...'
//     * 23502 not_null_violation -> 'NOT NULL constraint failed: ...'
//   The original SQLSTATE is kept on err.code / err.sqlState.
// - Transaction state tracking on the single connection: BEGIN inside a
//   transaction (or COMMIT/ROLLBACK outside one) throws the same error
//   SQLite raises, so bubu.js runInTransaction() nesting detection keeps
//   working. While a transaction is open, every parameterised statement is
//   wrapped in a SAVEPOINT: in SQLite a failed statement does NOT abort the
//   transaction, but in Postgres it does — the savepoint restores SQLite's
//   per-statement atomicity, so a caught error mid-transaction (e.g. a
//   UNIQUE violation the caller handles) does not poison the rest of it.
// - Session timezone is forced to UTC after connect: the codebase stores
//   ISO 'Z' timestamps and uses date(created_at) in admin stats; without
//   this, date() would use the cluster timezone and could shift a day.
//
// CONCURRENCY MODEL
// -----------------
// One PgClient = one TCP connection, used strictly sequentially (the
// worker in pg-worker.js serialises all calls). That matches the SQLite
// behaviour (single file, BEGIN IMMEDIATE serialises writers) and is what
// makes withTransaction() + the claim race (UPDATE ... WHERE + changes)
// safe: the atomic UPDATE is the lock, exactly as on SQLite. Isolation is
// Postgres default READ COMMITTED; BEGIN IMMEDIATE maps to plain BEGIN.
// Serializable isolation is deliberately NOT used: it would turn
// concurrent writes into serialization failures the code is not written
// to retry.
//
// LIMITS (documented, not hidden)
// -------------------------------
// - One connection, no pool. Throughput is one query at a time; localhost
//   round trips are sub-millisecond, and the SQLite build had the same
//   serialisation. A pool is a later optimisation, not a correctness fix.
// - Responses travel back to the main thread through a SharedArrayBuffer
//   (see pg-worker.js); a single result set larger than the response
//   buffer is a loud error, not a silent truncation.
// - `$`-quoting (dollar-quoted strings) is not handled by the SQL
//   rewriter: none of the codebase's SQL uses it, and the DDL file does
//   not either. If SQL with dollar-quoted bodies is ever passed, `?`
//   inside the body would be rewritten — add dollar-quote handling then.
'use strict';
const net = require('node:net');
const tls = require('node:tls');
const crypto = require('node:crypto');

// ---------------------------------------------------------------------------
// Config
// ---------------------------------------------------------------------------

function parseDatabaseUrl(url) {
  // postgresql://user:password@host:port/database?sslmode=require
  // Also accepts postgres://. Throws a clear Error on malformed input.
  let u;
  try { u = new URL(url); } catch (_) {
    throw new Error('FATAL: DATABASE_URL is not a valid URL: ' + JSON.stringify(String(url)));
  }
  if (u.protocol !== 'postgres:' && u.protocol !== 'postgresql:') {
    throw new Error('FATAL: DATABASE_URL must start with postgres:// or postgresql:// (got ' + u.protocol + ')');
  }
  const database = decodeURIComponent(u.pathname.replace(/^\//, ''));
  if (!database) throw new Error('FATAL: DATABASE_URL has no database name (expected postgres://user:pass@host:port/dbname)');
  return {
    host: u.hostname || '127.0.0.1',
    port: u.port ? Number(u.port) : 5432,
    user: decodeURIComponent(u.username || ''),
    password: decodeURIComponent(u.password || ''),
    database,
    sslmode: (u.searchParams.get('sslmode') || '').toLowerCase() || undefined,
  };
}

// Resolve Postgres connection config from the environment. Precedence:
// DATABASE_URL first, then the libpq-style PG* variables. Throws a FATAL
// error (never returns a half-config) when nothing usable is configured —
// the caller (db.js) lets that abort startup loudly.
function resolvePgConfig(env) {
  env = env || process.env;
  if (env.DATABASE_URL) {
    const cfg = parseDatabaseUrl(env.DATABASE_URL);
    if (!cfg.user) throw new Error('FATAL: DATABASE_URL has no user (expected postgres://user:pass@host:port/dbname)');
    return { ...cfg, sslmode: cfg.sslmode || env.PGSSLMODE || 'prefer', sslrootcert: env.PGSSLROOTCERT || undefined, redacted: redactUrl(env.DATABASE_URL) };
  }
  const database = env.PGDATABASE;
  if (!database) {
    throw new Error('FATAL: DB_DRIVER=postgres but no Postgres is configured. Set DATABASE_URL '
      + '(e.g. postgres://user:pass@127.0.0.1:5432/bubu) or PGDATABASE + PGHOST/PGPORT/PGUSER/PGPASSWORD.');
  }
  return {
    host: env.PGHOST || '127.0.0.1',
    port: env.PGPORT ? Number(env.PGPORT) : 5432,
    user: env.PGUSER || env.USER || 'postgres',
    password: env.PGPASSWORD || '',
    database,
    sslmode: (env.PGSSLMODE || 'prefer').toLowerCase(),
    sslrootcert: env.PGSSLROOTCERT || undefined,
    redacted: `postgres://${env.PGUSER || env.USER || 'postgres'}@${env.PGHOST || '127.0.0.1'}:${env.PGPORT || 5432}/${database}`,
  };
}

function redactUrl(url) {
  try {
    const u = new URL(url);
    if (u.password) u.password = '***';
    return u.toString();
  } catch (_) { return 'postgres://***'; }
}

// ---------------------------------------------------------------------------
// SQL rewriting (SQLite dialect -> Postgres)
// ---------------------------------------------------------------------------

const BOOL_COLUMNS = ['is_online', 'is_active', 'notifications_enabled', 'is_available'];

// Split SQL into code / non-code (string literal, quoted identifier,
// comment) segments so rewrites never touch text inside quotes.
function splitSqlSegments(sql) {
  const segs = []; // { text, code: bool }
  let cur = '', code = true;
  const push = (text, isCode) => { if (text) segs.push({ text, code: isCode }); };
  let i = 0;
  const flush = (nextCode) => { push(cur, code); cur = ''; code = nextCode; };
  while (i < sql.length) {
    const ch = sql[i], next = sql[i + 1];
    if (code && ch === "'") { // single-quoted string literal
      flush(false);
      cur += ch; i++;
      while (i < sql.length) {
        cur += sql[i];
        if (sql[i] === "'") {
          if (sql[i + 1] === "'") { cur += "'"; i += 2; continue; }
          i++; break;
        }
        i++;
      }
      flush(true);
      continue;
    }
    if (code && ch === '"') { // double-quoted identifier
      flush(false);
      cur += ch; i++;
      while (i < sql.length) {
        cur += sql[i];
        if (sql[i] === '"') {
          if (sql[i + 1] === '"') { cur += '"'; i += 2; continue; }
          i++; break;
        }
        i++;
      }
      flush(true);
      continue;
    }
    if (code && ch === '-' && next === '-') { // line comment
      flush(false);
      while (i < sql.length && sql[i] !== '\n') { cur += sql[i]; i++; }
      flush(true);
      continue;
    }
    if (code && ch === '/' && next === '*') { // block comment
      flush(false);
      cur += '/*'; i += 2;
      while (i < sql.length && !(sql[i] === '*' && sql[i + 1] === '/')) { cur += sql[i]; i++; }
      if (i < sql.length) { cur += '*/'; i += 2; }
      flush(true);
      continue;
    }
    cur += ch; i++;
  }
  push(cur, code);
  return segs;
}

// Rewrite one SQL string for Postgres. Returns { sql, paramCount }.
function rewriteSql(sql) {
  const segs = splitSqlSegments(sql);
  let n = 0;
  const boolAlt = BOOL_COLUMNS.join('|');
  const boolRe = new RegExp(`\\b(${boolAlt})\\s*(=|<>|!=)\\s*([01])\\b`, 'gi');
  for (const s of segs) {
    if (!s.code) continue;
    let t = s.text;
    // rowid -> ctid (Postgres has no rowid; ctid is the physical row id).
    t = t.replace(/\browid\b/gi, 'ctid');
    // SQLite LIKE is ASCII case-insensitive; Postgres LIKE is not. ILIKE is.
    t = t.replace(/\bLIKE\b/gi, 'ILIKE');
    // Boolean-column literal comparisons: `is_online = 1` -> `is_online = TRUE`.
    t = t.replace(boolRe, (_m, col, op, v) => `${col} ${op === '=' ? '=' : '<>'} ${v === '1' ? 'TRUE' : 'FALSE'}`);
    // ? placeholders -> $1, $2, ... in order.
    t = t.replace(/\?/g, () => '$' + (++n));
    s.text = t;
  }
  return { sql: segs.map((s) => s.text).join(''), paramCount: n };
}

// ---------------------------------------------------------------------------
// Value encoding / decoding
// ---------------------------------------------------------------------------

// Postgres type OIDs we care about (pg_type).
const OID = {
  BOOL: 16, BYTEA: 17, CHAR: 18, NAME: 19, INT8: 20, INT2: 21, INT4: 23,
  TEXT: 25, OID_: 26, JSON: 114, FLOAT4: 700, FLOAT8: 701, VARCHAR: 1043,
  DATE: 1082, TIME: 1083, TIMESTAMP: 1114, TIMESTAMPTZ: 1184, NUMERIC: 1700,
  UUID: 2950, JSONB: 3802,
};

function encodeParam(v) {
  if (v === null || v === undefined) return null;
  if (typeof v === 'boolean') return v ? 'true' : 'false';
  if (typeof v === 'number') {
    if (!Number.isFinite(v)) throw new Error('cannot bind non-finite number ' + v + ' as a Postgres parameter');
    return String(v);
  }
  if (typeof v === 'string') return v;
  if (v instanceof Date) return v.toISOString();
  if (Buffer.isBuffer(v)) throw new Error('cannot bind a Buffer as a Postgres parameter (no bytea columns in this schema)');
  return String(v);
}

// Convert one text-format field value to the SQLite-equivalent JS value.
function decodeValue(text, oid) {
  if (text === null) return null;
  switch (oid) {
    case OID.BOOL: return text === 't' ? 1 : 0;
    case OID.INT2: case OID.INT4: case OID.INT8: case OID.OID_: {
      const n = Number(text);
      return Number.isSafeInteger(n) ? n : text; // absurdly large int8: keep text, never lie
    }
    case OID.FLOAT4: case OID.FLOAT8: case OID.NUMERIC: {
      const n = Number(text);
      return Number.isFinite(n) ? n : text;
    }
    case OID.TIMESTAMPTZ: case OID.TIMESTAMP: {
      // '2026-11-29 16:25:17.305+00' -> '2026-11-29T16:25:17.305Z'
      // (TIMESTAMP without tz is treated as UTC: this schema has none,
      // but the conversion must not depend on the server timezone.)
      // NOTE: Postgres prints whole-hour offsets WITHOUT the colon
      // ('+00', '-05'), which V8's Date parser rejects — add ':00'.
      let iso = text.replace(' ', 'T').replace(/([+-]\d{2})$/, '$1:00');
      if (oid === OID.TIMESTAMP) iso += 'Z';
      const d = new Date(iso);
      return Number.isNaN(d.getTime()) ? text : d.toISOString();
    }
    case OID.DATE: return text; // 'YYYY-MM-DD', already the SQLite shape
    case OID.BYTEA: {
      if (text.startsWith('\\x')) return Buffer.from(text.slice(2), 'hex');
      return Buffer.from(text, 'utf8');
    }
    default: return text; // TEXT, VARCHAR, JSON/JSONB (kept as text), UUID, ...
  }
}

function parseCommandTag(tag) {
  // 'INSERT 0 1' | 'UPDATE 3' | 'DELETE 2' | 'SELECT 5' | 'CREATE TABLE' ...
  const m = /^(INSERT|UPDATE|DELETE|SELECT|MERGE)\s+(?:\d+\s+)?(\d+)\s*$/.exec(tag || '');
  return { command: (tag || '').split(' ')[0] || '', changes: m ? Number(m[2]) : 0 };
}

// Map a Postgres error to an Error whose message mirrors SQLite's wording
// (server.js matches on 'UNIQUE'), keeping the SQLSTATE on .code.
function pgError(fields) {
  const code = fields.C || '';
  const msg = fields.M || 'Postgres error';
  let prefix = '';
  if (code === '23505') prefix = 'UNIQUE constraint failed: ';
  else if (code === '23503') prefix = 'FOREIGN KEY constraint failed: ';
  else if (code === '23514') prefix = 'CHECK constraint failed: ';
  else if (code === '23502') prefix = 'NOT NULL constraint failed: ';
  const err = new Error(prefix + msg + (code ? ` (SQLSTATE ${code})` : ''));
  err.code = code || 'ERR_PG_ERROR';
  err.sqlState = code;
  err.pgCode = code;
  err.severity = fields.S || fields.V || '';
  err.detail = fields.D || '';
  err.constraint = fields.n || '';
  err.table = fields.t || '';
  err.column = fields.c || '';
  return err;
}

// ---------------------------------------------------------------------------
// SCRAM-SHA-256 (RFC 5802 / RFC 7677) with node:crypto
// ---------------------------------------------------------------------------

function scramClientFirst() {
  const nonce = crypto.randomBytes(18).toString('base64');
  return { nonce, bare: 'n=,r=' + nonce, message: 'n,,n=,r=' + nonce };
}

function scramClientFinal(password, serverFirst, clientNonce) {
  // server-first: r=<nonce><server-part>,s=<base64 salt>,i=<iterations>
  const attrs = {};
  for (const part of serverFirst.split(',')) {
    const eq = part.indexOf('=');
    if (eq > 0) attrs[part.slice(0, eq)] = part.slice(eq + 1);
  }
  if (!attrs.r || !attrs.r.startsWith(clientNonce)) throw new Error('SCRAM: server nonce does not start with the client nonce');
  if (!attrs.s || !attrs.i) throw new Error('SCRAM: server-first message is missing salt/iterations');
  const salt = Buffer.from(attrs.s, 'base64');
  const iterations = Number(attrs.i);
  if (!Number.isInteger(iterations) || iterations < 1 || iterations > 1000000) throw new Error('SCRAM: unreasonable iteration count ' + attrs.i);
  const salted = crypto.pbkdf2Sync(password, salt, iterations, 32, 'sha256');
  const clientKey = crypto.createHmac('sha256', salted).update('Client Key').digest();
  const storedKey = crypto.createHash('sha256').update(clientKey).digest();
  const clientFinalWithoutProof = 'c=biws,r=' + attrs.r;
  const authMessage = 'n=,r=' + clientNonce + ',' + serverFirst + ',' + clientFinalWithoutProof;
  const signature = crypto.createHmac('sha256', storedKey).update(authMessage).digest();
  const proof = Buffer.alloc(clientKey.length);
  for (let i = 0; i < clientKey.length; i++) proof[i] = clientKey[i] ^ signature[i];
  const serverKey = crypto.createHmac('sha256', salted).update('Server Key').digest();
  const serverSignature = crypto.createHmac('sha256', serverKey).update(authMessage).digest();
  return {
    message: clientFinalWithoutProof + ',p=' + proof.toString('base64'),
    expectedServerSignature: serverSignature.toString('base64'),
  };
}

function scramVerifyServerFinal(serverFinal, expected) {
  const m = /(?:^|,)v=([^,]+)/.exec(serverFinal || '');
  if (!m) throw new Error('SCRAM: server-final message has no verifier');
  const got = Buffer.from(m[1], 'base64');
  const want = Buffer.from(expected, 'base64');
  if (got.length !== want.length || !crypto.timingSafeEqual(got, want)) {
    throw new Error('SCRAM: server signature verification failed (possible MITM or wrong password)');
  }
}

// ---------------------------------------------------------------------------
// Wire protocol helpers
// ---------------------------------------------------------------------------

function buildMessage(type, payload) {
  const body = payload || Buffer.alloc(0);
  const buf = Buffer.alloc(1 + 4 + body.length);
  buf.write(type, 0, 'ascii');
  buf.writeInt32BE(4 + body.length, 1);
  body.copy(buf, 5);
  return buf;
}
function buildCString(str) {
  return Buffer.concat([Buffer.from(str, 'utf8'), Buffer.from([0])]);
}
function buildStartup(params) {
  const parts = [Buffer.alloc(8)];
  parts[0].writeInt32BE(0, 0); // length patched below
  parts[0].writeInt32BE(196608, 4); // protocol 3.0
  for (const [k, v] of Object.entries(params)) {
    parts.push(buildCString(k), buildCString(v));
  }
  parts.push(Buffer.from([0]));
  const total = Buffer.concat(parts);
  total.writeInt32BE(total.length, 0);
  return total;
}

// ---------------------------------------------------------------------------
// PgClient
// ---------------------------------------------------------------------------

class PgClient {
  constructor(config) {
    this.config = config;
    this.socket = null;
    this.buf = Buffer.alloc(0);
    this.waiters = []; // [{ need, resolve, reject }]
    this.inTransaction = false;
    this.txAborted = false;
    this.spSeq = 0;
    this.closed = false;
  }

  // ---- low-level message pump -------------------------------------------
  _onData(chunk) {
    this.buf = this.buf.length ? Buffer.concat([this.buf, chunk]) : chunk;
    this._pump();
  }
  _pump() {
    while (this.waiters.length) {
      const w = this.waiters[0];
      if (w.need === 'byte') {
        if (this.buf.length < 1) return;
        const b = this.buf[0];
        this.buf = this.buf.subarray(1);
        this.waiters.shift();
        w.resolve(b);
        continue;
      }
      if (this.buf.length < 5) return;
      const len = this.buf.readInt32BE(1);
      if (len < 4 || this.buf.length < 1 + len) return;
      const type = String.fromCharCode(this.buf[0]);
      const payload = this.buf.subarray(5, 1 + len);
      this.buf = this.buf.subarray(1 + len);
      this.waiters.shift();
      w.resolve({ type, payload });
    }
  }
  _readMessage() {
    return new Promise((resolve, reject) => {
      this.waiters.push({ need: 'message', resolve, reject });
      this._pump();
    });
  }
  _readByte() {
    return new Promise((resolve, reject) => {
      this.waiters.push({ need: 'byte', resolve, reject });
      this._pump();
    });
  }
  _failWaiters(err) {
    const ws = this.waiters.splice(0);
    for (const w of ws) w.reject(err);
  }
  _write(buf) {
    return new Promise((resolve, reject) => {
      this.socket.write(buf, (err) => (err ? reject(err) : resolve()));
    });
  }

  static _parseErrorFields(payload) {
    const fields = {};
    let i = 0;
    while (i < payload.length && payload[i] !== 0) {
      const code = String.fromCharCode(payload[i]);
      const end = payload.indexOf(0, i + 1);
      if (end < 0) break;
      fields[code] = payload.toString('utf8', i + 1, end);
      i = end + 1;
    }
    return fields;
  }

  // ---- connect + auth -----------------------------------------------------
  async connect(timeoutMs) {
    const cfg = this.config;
    const timeout = timeoutMs || 10000;
    this.socket = net.createConnection({ host: cfg.host, port: cfg.port });
    this.socket.on('data', (c) => this._onData(c));
    this.socket.on('error', (e) => this._failWaiters(e));
    this.socket.on('close', () => {
      if (!this.closed) this._failWaiters(new Error('Postgres connection closed unexpectedly'));
    });
    await new Promise((resolve, reject) => {
      const to = setTimeout(() => reject(new Error(
        `Postgres connection timed out after ${timeout} ms connecting to ${cfg.host}:${cfg.port} (is Postgres running there?)`)), timeout);
      this.socket.once('connect', () => { clearTimeout(to); resolve(); });
      this.socket.once('error', (e) => {
        clearTimeout(to);
        reject(new Error(`cannot connect to Postgres at ${cfg.host}:${cfg.port}: ${e.message} (check host/port and that the cluster is up)`));
      });
    });

    // TLS upgrade when requested (sslmode=require / verify-ca / verify-full).
    const sslmode = (cfg.sslmode || 'prefer').toLowerCase();
    if (sslmode === 'require' || sslmode === 'verify-ca' || sslmode === 'verify-full') {
      const req = Buffer.alloc(8);
      req.writeInt32BE(8, 0);
      req.writeInt32BE(80877103, 4);
      await this._write(req);
      const b = await this._readByte();
      if (b !== 0x53) { // 'S'
        throw new Error(`Postgres at ${cfg.host}:${cfg.port} refused TLS (sslmode=${sslmode} requires it)`);
      }
      const tlsOpts = {
        socket: this.socket,
        servername: cfg.host,
        rejectUnauthorized: sslmode !== 'require',
      };
      // Managed Postgres (e.g. Supabase) signs with its own CA: PGSSLROOTCERT=/path/to/ca.crt (read at connect time, never stored).
      if (cfg.sslrootcert) tlsOpts.ca = require('node:fs').readFileSync(cfg.sslrootcert);
      if (sslmode === 'verify-ca') tlsOpts.checkServerIdentity = () => undefined; // libpq: verify-ca checks the chain only
      const tlsSocket = tls.connect(tlsOpts);
      this.socket.removeAllListeners('data');
      this.socket = tlsSocket;
      this.socket.on('data', (c) => this._onData(c));
      this.socket.on('error', (e) => this._failWaiters(e));
      await new Promise((resolve, reject) => {
        tlsSocket.once('secureConnect', resolve);
        tlsSocket.once('error', reject);
      });
    }

    await this._write(buildStartup({
      user: cfg.user,
      database: cfg.database,
      client_encoding: 'UTF8',
      application_name: 'bubu-api',
    }));

    // Authentication loop.
    const scram = { first: null, expectedServerSignature: null };
    for (;;) {
      const msg = await this._readMessage();
      if (msg.type === 'R') {
        const code = msg.payload.readInt32BE(0);
        if (code === 0) break; // AuthenticationOk
        if (code === 3) { // cleartext
          await this._write(buildMessage('p', buildCString(cfg.password)));
          continue;
        }
        if (code === 5) { // MD5: md5(md5(password + user) + salt)
          const salt = msg.payload.subarray(4, 8);
          const inner = crypto.createHash('md5').update(cfg.password + cfg.user).digest('hex');
          const outer = crypto.createHash('md5').update(Buffer.concat([Buffer.from(inner, 'utf8'), salt])).digest('hex');
          await this._write(buildMessage('p', buildCString('md5' + outer)));
          continue;
        }
        if (code === 10) { // SASL: pick SCRAM-SHA-256
          const mechs = msg.payload.toString('utf8', 4).split('\0').filter(Boolean);
          if (!mechs.includes('SCRAM-SHA-256')) {
            throw new Error('Postgres offered only SASL mechanisms ' + mechs.join(',') + ' (this driver supports SCRAM-SHA-256)');
          }
          scram.first = scramClientFirst();
          const initial = Buffer.concat([
            buildCString('SCRAM-SHA-256'),
            (() => { const b = Buffer.alloc(4); b.writeInt32BE(Buffer.byteLength(scram.first.message), 0); return b; })(),
            Buffer.from(scram.first.message, 'utf8'),
          ]);
          await this._write(buildMessage('p', initial));
          continue;
        }
        if (code === 11) { // SASLContinue
          const serverFirst = msg.payload.toString('utf8', 4);
          const fin = scramClientFinal(cfg.password, serverFirst, scram.first.nonce);
          scram.expectedServerSignature = fin.expectedServerSignature;
          await this._write(buildMessage('p', Buffer.from(fin.message, 'utf8')));
          continue;
        }
        if (code === 12) { // SASLFinal
          scramVerifyServerFinal(msg.payload.toString('utf8', 4), scram.expectedServerSignature);
          continue;
        }
        throw new Error('unsupported Postgres authentication method code ' + code);
      }
      if (msg.type === 'E') throw pgError(PgClient._parseErrorFields(msg.payload));
      if (msg.type === 'S' || msg.type === 'K' || msg.type === 'N') continue; // ParameterStatus / BackendKeyData / Notice
      if (msg.type === 'Z') break; // ReadyForQuery (no auth required)
      // Anything else during startup: ignore and keep reading.
    }
    // Drain until ReadyForQuery (startup ends with Z).
    for (;;) {
      const msg = await this._readMessage();
      if (msg.type === 'Z') break;
      if (msg.type === 'E') throw pgError(PgClient._parseErrorFields(msg.payload));
    }
    // Pin the session timezone to UTC (see header comment).
    await this.exec("SET TIME ZONE 'UTC'");
  }

  // ---- query execution ----------------------------------------------------
  // Extended protocol: one parameterised statement.
  async query(sql, params) {
    const { sql: rewritten, paramCount } = rewriteSql(sql);
    params = params || [];
    if (params.length !== paramCount) {
      throw new Error(`Postgres parameter count mismatch: SQL has ${paramCount} placeholder(s) but ${params.length} value(s) were bound (SQL: ${String(sql).slice(0, 120)})`);
    }
    if (this.txAborted) {
      throw new Error('current transaction is aborted, commands ignored until end of transaction block');
    }
    if (this.inTransaction && !isTxControlSql(rewritten)) {
      // Savepoint wrapper: restores SQLite's per-statement atomicity.
      const sp = 'bubu_sp_' + (++this.spSeq);
      await this._simple(`SAVEPOINT ${sp}`);
      try {
        const out = await this._extended(rewritten, params);
        await this._simple(`RELEASE SAVEPOINT ${sp}`);
        return out;
      } catch (e) {
        try { await this._simple(`ROLLBACK TO SAVEPOINT ${sp}`); } catch (_) { /* tx may be gone */ }
        try { await this._simple(`RELEASE SAVEPOINT ${sp}`); } catch (_) { /* already released */ }
        throw e;
      }
    }
    return this._extended(rewritten, params);
  }

  async _extended(sql, params) {
    const parts = [];
    // Parse (unnamed statement, param types unspecified -> inferred).
    const parsePayload = Buffer.concat([
      buildCString(''),
      buildCString(sql),
      (() => { const b = Buffer.alloc(2); b.writeInt16BE(0, 0); return b; })(),
    ]);
    parts.push(buildMessage('P', parsePayload));
    // Bind (unnamed portal, all params text format, all results text format).
    const bindParts = [buildCString(''), buildCString('')];
    const nFmt = Buffer.alloc(2); nFmt.writeInt16BE(0, 0); bindParts.push(nFmt);
    const nPar = Buffer.alloc(2); nPar.writeInt16BE(params.length, 0); bindParts.push(nPar);
    for (const p of params) {
      const text = encodeParam(p);
      if (text === null) { const b = Buffer.alloc(4); b.writeInt32BE(-1, 0); bindParts.push(b); }
      else {
        const bytes = Buffer.from(text, 'utf8');
        const b = Buffer.alloc(4); b.writeInt32BE(bytes.length, 0);
        bindParts.push(b, bytes);
      }
    }
    const nRes = Buffer.alloc(2); nRes.writeInt16BE(0, 0); bindParts.push(nRes);
    parts.push(buildMessage('B', Buffer.concat(bindParts)));
    parts.push(buildMessage('D', Buffer.concat([Buffer.from('P', 'ascii'), buildCString('')])));
    parts.push(buildMessage('E', Buffer.concat([buildCString(''), (() => { const b = Buffer.alloc(4); b.writeInt32BE(0, 0); return b; })()])));
    parts.push(buildMessage('S', Buffer.alloc(0)));
    await this._write(Buffer.concat(parts));

    let fields = null; // [{ name, oid }]
    let rows = [];
    let command = '';
    let changes = 0;
    let firstError = null;
    for (;;) {
      const msg = await this._readMessage();
      if (msg.type === 'T') { // RowDescription
        fields = parseRowDescription(msg.payload);
      } else if (msg.type === 'D') { // DataRow
        rows.push(parseDataRow(msg.payload, fields));
      } else if (msg.type === 'C') { // CommandComplete
        const tag = msg.payload.toString('utf8', 0, msg.payload.length - 1);
        const parsed = parseCommandTag(tag);
        command = parsed.command;
        changes = parsed.changes;
        this._noteTxControl(sql, tag);
      } else if (msg.type === 'E') { // ErrorResponse
        if (!firstError) firstError = pgError(PgClient._parseErrorFields(msg.payload));
      } else if (msg.type === 'Z') { // ReadyForQuery
        const status = String.fromCharCode(msg.payload[0]);
        this.inTransaction = status === 'T' || status === 'E';
        this.txAborted = status === 'E';
        break;
      }
      // '1' ParseComplete, '2' BindComplete, 'n' NoData, 't' ParameterDescription, 'N' Notice: ignore.
    }
    if (firstError) throw firstError;
    return { rows, fields: fields ? fields.map((f) => f.name) : [], command, changes };
  }

  // Simple protocol: one or more statements, no parameters. Used for
  // exec() (DDL, BEGIN/COMMIT/ROLLBACK, SET) and the savepoint wrapper.
  async exec(sql) {
    if (typeof sql !== 'string') throw new Error('exec() requires a SQL string');
    const trimmed = sql.trim();
    if (/^PRAGMA\b/i.test(trimmed)) return { command: '', changes: 0, rows: [] }; // SQLite-only; no-op on Postgres
    // SQLite transaction modes have no Postgres equivalent: BEGIN IMMEDIATE
    // (used by withTransaction() and bubu.js runInTransaction()) is plain
    // BEGIN here — the single serialised connection provides the same
    // mutual exclusion, and the claim race relies on atomic UPDATEs, not
    // on the lock mode.
    let sqlText = sql;
    if (/^BEGIN\s+(IMMEDIATE|EXCLUSIVE|DEFERRED)\b/i.test(trimmed)) sqlText = 'BEGIN';
    const rewritten = rewriteSql(sqlText).sql;
    const up = rewritten.trim().toUpperCase();
    if (/^(BEGIN|START TRANSACTION)\b/.test(up) && this.inTransaction) {
      throw new Error('cannot start a transaction within a transaction');
    }
    if (/^(COMMIT|END)\b/.test(up) && !this.inTransaction) {
      throw new Error('cannot commit - no transaction is active');
    }
    if (/^ROLLBACK\b/.test(up) && !this.inTransaction) {
      throw new Error('cannot rollback - no transaction is active');
    }
    const out = await this._simple(rewritten);
    // Track transaction state for simple-query control statements.
    if (/^(BEGIN|START TRANSACTION)\b/.test(up)) this.inTransaction = true;
    else if (/^(COMMIT|END|ROLLBACK)\b/.test(up)) { this.inTransaction = false; this.txAborted = false; }
    return out;
  }

  async _simple(sql) {
    await this._write(buildMessage('Q', buildCString(sql)));
    let command = '';
    let changes = 0;
    let firstError = null;
    for (;;) {
      const msg = await this._readMessage();
      if (msg.type === 'C') {
        const tag = msg.payload.toString('utf8', 0, msg.payload.length - 1);
        const parsed = parseCommandTag(tag);
        command = parsed.command;
        changes = parsed.changes;
      } else if (msg.type === 'E') {
        if (!firstError) firstError = pgError(PgClient._parseErrorFields(msg.payload));
      } else if (msg.type === 'Z') {
        const status = String.fromCharCode(msg.payload[0]);
        this.inTransaction = status === 'T' || status === 'E';
        this.txAborted = status === 'E';
        break;
      }
      // T/D/I (rows) are discarded: exec() callers never read rows.
    }
    if (firstError) throw firstError;
    return { command, changes, rows: [] };
  }

  // _extended() sees CommandComplete too; transaction-control statements
  // are only ever sent via exec(), but keep the note here for safety.
  _noteTxControl(_sql, _tag) { /* tx state comes from ReadyForQuery 'Z' */ }

  async close() {
    this.closed = true;
    try { await this._write(buildMessage('X', Buffer.alloc(0))); } catch (_) { /* socket may be gone */ }
    try { this.socket.destroy(); } catch (_) { /* ignore */ }
  }
}

function isTxControlSql(sql) {
  return /^\s*(BEGIN|START\s+TRANSACTION|COMMIT|END|ROLLBACK|SAVEPOINT|RELEASE\s+SAVEPOINT|ROLLBACK\s+TO\s+SAVEPOINT)\b/i.test(sql);
}

function parseRowDescription(payload) {
  const n = payload.readInt16BE(0);
  const fields = [];
  let i = 2;
  for (let k = 0; k < n; k++) {
    const end = payload.indexOf(0, i);
    const name = payload.toString('utf8', i, end);
    i = end + 1;
    // table OID (4), column attr (2), type OID (4), type size (2), modifier (4), format (2)
    const oid = payload.readInt32BE(i + 6);
    i += 18;
    fields.push({ name, oid });
  }
  return fields;
}

function parseDataRow(payload, fields) {
  const n = payload.readInt16BE(0);
  const row = {};
  let i = 2;
  for (let k = 0; k < n; k++) {
    const len = payload.readInt32BE(i);
    i += 4;
    let value = null;
    if (len >= 0) {
      const text = payload.toString('utf8', i, i + len);
      i += len;
      value = fields && fields[k] ? decodeValue(text, fields[k].oid) : text;
    }
    if (fields && fields[k]) row[fields[k].name] = value;
  }
  return row;
}

module.exports = { PgClient, parseDatabaseUrl, resolvePgConfig, rewriteSql, redactUrl, decodeValue };
