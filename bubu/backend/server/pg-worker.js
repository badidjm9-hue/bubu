// BUBU backend — Postgres worker thread (Phase 8).
//
// The main thread cannot do async socket I/O synchronously, and the whole
// backend (server.js, bubu.js, push.js — ~380 call sites) uses the
// node:sqlite SYNCHRONOUS API (db.prepare(...).get/.all/.run, db.exec).
// Converting every call site to async/await was rejected: it would touch
// every handler and risk a missed await silently changing behaviour.
//
// Instead this worker owns the single async PgClient (pgwire.js) and the
// main thread talks to it through SharedArrayBuffers + Atomics.wait — the
// standard way to make async I/O look synchronous in Node. The main
// thread blocks in Atomics.wait while the worker does socket I/O, exactly
// as it already blocked on synchronous SQLite calls. One connection,
// strictly serialised, so transactions and the claim race behave as they
// did on SQLite (see pgwire.js header).
//
// Channel layout (all buffers are SharedArrayBuffers from workerData):
//   ctl Int32Array(4): [0] state (0 idle, 1 request ready, 2 response
//                      ready, 3 shutdown), [1] request byte length,
//                      [2] response byte length.
//   req: request JSON bytes. res: response JSON bytes.
// The worker connects at startup and reports the result as its first
// response, so openDb() fails synchronously (loudly) when Postgres is
// unreachable — there is no fallback path.
'use strict';
const { workerData } = require('node:worker_threads');
const { PgClient } = require('./pgwire');

const ctl = new Int32Array(workerData.ctlSab);
const reqBuf = Buffer.from(workerData.reqSab);
const resBuf = Buffer.from(workerData.resSab);

function writeResponse(obj) {
  const bytes = Buffer.from(JSON.stringify(obj), 'utf8');
  if (bytes.length > resBuf.length) {
    const err = Buffer.from(JSON.stringify({
      ok: false,
      error: {
        message: 'Postgres driver: response too large (' + bytes.length + ' bytes, limit is ' + resBuf.length + ') — narrow the query',
        code: 'ERR_PG_RESPONSE_TOO_LARGE',
      },
    }), 'utf8');
    err.copy(resBuf);
    Atomics.store(ctl, 2, err.length);
    return;
  }
  bytes.copy(resBuf);
  Atomics.store(ctl, 2, bytes.length);
}

function respond(obj) {
  writeResponse(obj);
  Atomics.store(ctl, 0, 2);
  Atomics.notify(ctl, 0);
}

(async () => {
  const client = new PgClient(workerData.config);
  try {
    await client.connect(30000);
  } catch (e) {
    // Report the connect failure as the handshake response, then end the
    // thread. The main thread reads this from shared memory and throws.
    respond({ ok: false, type: 'connect', error: { message: e.message, code: e.code || '' } });
    return;
  }
  respond({ ok: true, type: 'connect' });

  for (;;) {
    let s = Atomics.load(ctl, 0);
    while (s === 0 || s === 2) {
      Atomics.wait(ctl, 0, s, 1000);
      s = Atomics.load(ctl, 0);
    }
    if (s === 3) {
      try { await client.close(); } catch (_) { /* already gone */ }
      return;
    }
    if (s !== 1) continue; // unknown state: ignore and keep waiting
    const len = Atomics.load(ctl, 1);
    let req;
    try {
      req = JSON.parse(reqBuf.subarray(0, len).toString('utf8'));
    } catch (e) {
      respond({ ok: false, error: { message: 'Postgres driver: malformed request: ' + e.message, code: '' } });
      continue;
    }
    try {
      let data;
      if (req.type === 'query') data = await client.query(req.sql, req.params);
      else if (req.type === 'exec') data = await client.exec(req.sql);
      else if (req.type === 'ping') data = { pong: true };
      else throw new Error('Postgres driver: unknown request type ' + JSON.stringify(req.type));
      respond({ ok: true, data });
    } catch (e) {
      respond({ ok: false, error: { message: e.message, code: e.code || '', sqlState: e.sqlState || '' } });
    }
  }
})().catch((e) => {
  // Last resort: the worker itself crashed outside request handling.
  try {
    respond({ ok: false, error: { message: 'Postgres worker crashed: ' + (e && e.message ? e.message : String(e)), code: '' } });
  } catch (_) { /* channel is gone; main thread times out and reports */ }
});
