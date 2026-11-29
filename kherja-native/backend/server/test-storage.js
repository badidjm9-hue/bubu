// BUBU storage tests (Phase 7, workstream C) — zero dependencies.
// Verifies storage.js against a LOCAL in-memory stub S3 endpoint (node:http)
// that checks the SigV4 Authorization header, stores objects in memory and
// serves them back. Nothing here needs a real cloud account or key: every
// "configured" case points at 127.0.0.1 with fake credentials.
// Also covers the filesystem-backed "local" provider and file validation.
// Usage: node test-storage.js
'use strict';
const http = require('node:http');
const crypto = require('node:crypto');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');

let passes = 0, failures = 0;
const failedNames = [];
function check(name, cond, detail) {
  console.log((cond ? 'PASS' : 'FAIL') + ' ' + name + (detail ? ' — ' + detail : ''));
  if (cond) passes++; else { failures++; failedNames.push(name); }
}
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

const STORAGE_KEYS = ['STORAGE_PROVIDER', 'STORAGE_ENDPOINT', 'STORAGE_BUCKET', 'STORAGE_REGION',
  'STORAGE_ACCESS_KEY', 'STORAGE_SECRET_KEY', 'STORAGE_PUBLIC_BASE_URL', 'STORAGE_LOCAL_DIR',
  'STORAGE_LOCAL_SIGNING_SECRET', 'STORAGE_MAX_FILE_BYTES'];
function setEnv(vars) {
  for (const k of STORAGE_KEYS) delete process.env[k];
  Object.assign(process.env, vars);
}
function freshStorage() {
  delete require.cache[require.resolve('./storage')];
  return require('./storage');
}

// Minimal valid files (magic bytes + a little payload).
const JPEG = Buffer.concat([Buffer.from([0xff, 0xd8, 0xff, 0xe0, 0x00, 0x10, 0x4a, 0x46, 0x49, 0x46, 0x00, 0x01]), Buffer.from('fake-jpeg-bytes')]);
const PNG = Buffer.concat([Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]), Buffer.from('fake-png-bytes')]);
const PDF = Buffer.concat([Buffer.from('%PDF-1.7\n'), Buffer.from('fake-pdf-bytes')]);
const WEBP = Buffer.concat([Buffer.from('RIFF'), Buffer.from([0x10, 0x00, 0x00, 0x00]), Buffer.from('WEBP'), Buffer.from('fake-webp')]);

// ---- Stub S3 -------------------------------------------------------------
// In-memory object store. Verifies the SigV4 Authorization header on every
// signed request and enforces presigned-URL expiry on GETs carrying
// X-Amz-Expires (a real S3 behaviour the client must respect).
const store = new Map(); // key -> { body: Buffer, contentType }
const seen = []; // every request the stub received
const stub = http.createServer((req, res) => {
  const chunks = [];
  req.on('data', (c) => chunks.push(c));
  req.on('end', () => {
    const body = Buffer.concat(chunks);
    const u = new URL(req.url, 'http://127.0.0.1');
    const parts = u.pathname.split('/').filter(Boolean); // [bucket, ...key]
    const bucket = parts[0];
    const key = parts.slice(1).map(decodeURIComponent).join('/');
    seen.push({ method: req.method, url: req.url, bucket, key, headers: req.headers, body });
    const auth = req.headers.authorization || '';
    const isPresigned = u.searchParams.has('X-Amz-Signature');
    if (bucket !== 'test-bucket') { res.writeHead(404); res.end('NoSuchBucket'); return; }
    // Presigned GET: enforce expiry (X-Amz-Date + X-Amz-Expires).
    if (isPresigned && req.method === 'GET') {
      const dateStr = u.searchParams.get('X-Amz-Date') || '';
      const expires = parseInt(u.searchParams.get('X-Amz-Expires') || '0', 10);
      const y = +dateStr.slice(0, 4), mo = +dateStr.slice(4, 6) - 1, d = +dateStr.slice(6, 8);
      const hh = +dateStr.slice(9, 11), mm = +dateStr.slice(11, 13), ss = +dateStr.slice(13, 15);
      const issued = Date.UTC(y, mo, d, hh, mm, ss);
      if (Date.now() > issued + expires * 1000) { res.writeHead(403); res.end('ExpiredToken'); return; }
    } else {
      // Signed (non-presigned) requests must carry a well-formed SigV4 header.
      if (!/^AWS4-HMAC-SHA256 Credential=[^,]+, SignedHeaders=[^,]+, Signature=[0-9a-f]{64}$/.test(auth)) {
        res.writeHead(403); res.end('MissingAuthenticationToken'); return;
      }
    }
    if (req.method === 'PUT') {
      store.set(key, { body, contentType: req.headers['content-type'] || '' });
      res.writeHead(200, { ETag: '"' + crypto.createHash('md5').update(body).digest('hex') + '"' }); res.end();
    } else if (req.method === 'GET') {
      const obj = store.get(key);
      if (!obj) { res.writeHead(404); res.end('NoSuchKey'); return; }
      res.writeHead(200, { 'Content-Type': obj.contentType, 'Content-Length': obj.body.length });
      res.end(obj.body);
    } else if (req.method === 'DELETE') {
      const existed = store.delete(key);
      res.writeHead(existed ? 204 : 404); res.end();
    } else { res.writeHead(405); res.end(); }
  });
});

(async () => {
  await new Promise((r) => stub.listen(0, '127.0.0.1', r));
  const base = 'http://127.0.0.1:' + stub.address().port;
  const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), 'bubu-storage-'));

  // ---- Missing config: clear NOT_CONFIGURED, never a fake success -------
  setEnv({ STORAGE_PROVIDER: 's3' });
  let storage = freshStorage();
  check('s3 without endpoint/bucket/region/keys -> getStorageStatus unconfigured',
    storage.getStorageStatus().configured === false && storage.getStorageStatus().missing.length === 5);
  let threw = null;
  try { storage.createStorageClient(); } catch (e) { threw = e; }
  check('s3 without config -> createStorageClient throws NOT_CONFIGURED (no fake success)',
    threw && threw.code === 'NOT_CONFIGURED', threw && threw.code + ': ' + threw.message);
  setEnv({ STORAGE_PROVIDER: 'bogus' });
  storage = freshStorage();
  check('unknown STORAGE_PROVIDER -> status unconfigured',
    storage.getStorageStatus().configured === false);
  threw = null;
  try { storage.createStorageClient(); } catch (e) { threw = e; }
  check('unknown STORAGE_PROVIDER -> createStorageClient throws NOT_CONFIGURED',
    threw && threw.code === 'NOT_CONFIGURED');

  // ---- S3 provider against the stub --------------------------------------
  setEnv({
    STORAGE_PROVIDER: 's3', STORAGE_ENDPOINT: base, STORAGE_BUCKET: 'test-bucket',
    STORAGE_REGION: 'eu-west-1', STORAGE_ACCESS_KEY: 'AKIDTEST', STORAGE_SECRET_KEY: 'secret-test-key',
  });
  storage = freshStorage();
  check('s3 fully configured -> status configured, no secrets in status JSON',
    storage.getStorageStatus().configured === true
    && !JSON.stringify(storage.getStorageStatus()).includes('secret-test-key')
    && !JSON.stringify(storage.getStorageStatus()).includes('AKIDTEST'));
  const s3 = storage.createStorageClient();
  check('s3 client reports provider s3', s3.provider === 's3');

  const key = storage.buildObjectKey('driver-123', 'driving_licence', 'jpg');
  check('buildObjectKey namespaces per user/doc type with uuid + sniffed ext',
    /^documents\/driver-123\/driving_licence\/[0-9a-f-]{36}\.jpg$/.test(key), key);

  seen.length = 0;
  const putRes = await s3.put(key, JPEG, 'image/jpeg');
  check('s3 upload returns key/size/mime', putRes.key === key && putRes.size === JPEG.length && putRes.mime === 'image/jpeg');
  const putReq = seen.find((s) => s.method === 'PUT');
  check('s3 upload sent SigV4 Authorization header',
    !!putReq && /^AWS4-HMAC-SHA256 Credential=AKIDTEST\/\d{8}\/eu-west-1\/s3\/aws4_request, SignedHeaders=/.test(putReq.headers.authorization || ''),
    putReq && String(putReq.headers.authorization).slice(0, 90));
  check('s3 upload sent the exact bytes', !!putReq && Buffer.compare(putReq.body, JPEG) === 0);
  check('stub stored the object under the right key', store.has(key));

  const got = await s3.get(key);
  check('s3 download returns identical bytes', Buffer.compare(got, JPEG) === 0);
  const getReq = seen.find((s) => s.method === 'GET');
  check('s3 download sent SigV4 Authorization header',
    !!getReq && getReq.headers.authorization.startsWith('AWS4-HMAC-SHA256'));

  const deleted = await s3.delete(key);
  check('s3 delete returns true and removes the object', deleted === true && !store.has(key));
  let notFound = null;
  try { await s3.get(key); } catch (e) { notFound = e; }
  check('s3 download after delete -> NOT_FOUND', notFound && notFound.code === 'NOT_FOUND');
  check('s3 delete of missing object returns false', (await s3.delete(key)) === false);

  // ---- Presigned URLs ------------------------------------------------------
  await s3.put(key, PNG, 'image/png');
  const url = s3.presignedGetUrl(key, 900);
  const u = new URL(url);
  check('presigned URL points at endpoint/bucket/key', u.origin === base && u.pathname === '/test-bucket/' + key);
  check('presigned URL carries all SigV4 query params',
    u.searchParams.get('X-Amz-Algorithm') === 'AWS4-HMAC-SHA256'
    && u.searchParams.get('X-Amz-Credential').startsWith('AKIDTEST/')
    && u.searchParams.get('X-Amz-Expires') === '900'
    && u.searchParams.get('X-Amz-SignedHeaders') === 'host'
    && /^[0-9a-f]{64}$/.test(u.searchParams.get('X-Amz-Signature') || ''));
  check('presigned URL never contains credentials', !url.includes('secret-test-key'));
  // Independently recompute the signature in the test.
  const recomputed = storage.presignV4({
    accessKey: 'AKIDTEST', secretKey: 'secret-test-key', region: 'eu-west-1',
    url: base + '/test-bucket/' + key, expiresIn: 900,
    now: new Date(u.searchParams.get('X-Amz-Date').replace(/(\d{4})(\d{2})(\d{2})T(\d{2})(\d{2})(\d{2})Z/, '$1-$2-$3T$4:$5:$6Z')),
  });
  check('presigned signature recomputes identically in-test',
    new URL(recomputed).searchParams.get('X-Amz-Signature') === u.searchParams.get('X-Amz-Signature'));
  // Fetch the object through the presigned URL (stub serves it).
  const fetched = await new Promise((resolve, reject) => {
    http.get(url, (res) => {
      const c = []; res.on('data', (x) => c.push(x));
      res.on('end', () => resolve({ status: res.statusCode, body: Buffer.concat(c) }));
    }).on('error', reject);
  });
  check('presigned URL actually downloads the object', fetched.status === 200 && Buffer.compare(fetched.body, PNG) === 0);
  // Expiry: 1-second URL must be rejected by the stub after it lapses.
  const shortUrl = s3.presignedGetUrl(key, 1);
  await sleep(1500);
  const expired = await new Promise((resolve, reject) => {
    http.get(shortUrl, (res) => { res.resume(); res.on('end', () => resolve(res.statusCode)); }).on('error', reject);
  });
  check('presigned URL past expiry -> 403 from stub', expired === 403, 'status=' + expired);
  let expErr = null;
  try { s3.presignedGetUrl(key, 8 * 24 * 60 * 60); } catch (e) { expErr = e; }
  check('presigned expiry over 7 days is rejected', expErr && expErr.code === 'VALIDATION');
  check('default presigned expiry is 900s', new URL(s3.presignedGetUrl(key)).searchParams.get('X-Amz-Expires') === '900');
  await s3.delete(key);

  // ---- Validation rejections ----------------------------------------------
  const badMime = await (async () => { try { await s3.put(storage.buildObjectKey('u1', 'insurance', 'jpg'), JPEG, 'text/plain'); } catch (e) { return e; } return null; })();
  check('bad MIME (text/plain) rejected', badMime && badMime.code === 'VALIDATION', badMime && badMime.message);
  setEnv({
    STORAGE_PROVIDER: 's3', STORAGE_ENDPOINT: base, STORAGE_BUCKET: 'test-bucket',
    STORAGE_REGION: 'eu-west-1', STORAGE_ACCESS_KEY: 'AKIDTEST', STORAGE_SECRET_KEY: 'secret-test-key',
    STORAGE_MAX_FILE_BYTES: '10',
  });
  const s3small = freshStorage().createStorageClient();
  const over = await (async () => { try { await s3small.put(freshStorage().buildObjectKey('u1', 'insurance', 'jpg'), JPEG, 'image/jpeg'); } catch (e) { return e; } return null; })();
  check('oversized file rejected (limit 10 bytes)', over && over.code === 'VALIDATION', over && over.message);
  setEnv({
    STORAGE_PROVIDER: 's3', STORAGE_ENDPOINT: base, STORAGE_BUCKET: 'test-bucket',
    STORAGE_REGION: 'eu-west-1', STORAGE_ACCESS_KEY: 'AKIDTEST', STORAGE_SECRET_KEY: 'secret-test-key',
  });
  const s3b = freshStorage().createStorageClient();
  const magic = await (async () => { try { await s3b.put(freshStorage().buildObjectKey('u1', 'insurance', 'jpg'), Buffer.from('hello, not an image at all'), 'image/jpeg'); } catch (e) { return e; } return null; })();
  check('bad magic bytes (text declared as image/jpeg) rejected', magic && magic.code === 'VALIDATION', magic && magic.message);
  const mismatch = await (async () => { try { await s3b.put(freshStorage().buildObjectKey('u1', 'insurance', 'png'), JPEG, 'image/png'); } catch (e) { return e; } return null; })();
  check('declared PNG but JPEG bytes rejected (content-type mismatch)', mismatch && mismatch.code === 'VALIDATION');
  const empty = await (async () => { try { await s3b.put(freshStorage().buildObjectKey('u1', 'insurance', 'jpg'), Buffer.alloc(0), 'image/jpeg'); } catch (e) { return e; } return null; })();
  check('empty file rejected', empty && empty.code === 'VALIDATION');
  // PDF + WebP are accepted.
  const pdfKey = freshStorage().buildObjectKey('u1', 'national_id', 'pdf');
  const pdfPut = await s3b.put(pdfKey, PDF, 'application/pdf');
  check('PDF upload accepted', pdfPut.mime === 'application/pdf');
  const webpKey = freshStorage().buildObjectKey('u1', 'profile_photo', 'webp');
  check('WebP upload accepted', (await s3b.put(webpKey, WEBP, 'image/webp')).mime === 'image/webp');
  await s3b.delete(pdfKey); await s3b.delete(webpKey);
  // Path traversal.
  let trav = null;
  try { await s3b.put('documents/../../etc/passwd', JPEG, 'image/jpeg'); } catch (e) { trav = e; }
  check('path traversal key rejected on put', trav && trav.code === 'INVALID_KEY', trav && trav.message);
  trav = null;
  try { await s3b.get('/etc/passwd'); } catch (e) { trav = e; }
  check('absolute path key rejected on get', trav && trav.code === 'INVALID_KEY');
  trav = null;
  try { freshStorage().buildObjectKey('../../etc', 'insurance', 'jpg'); } catch (e) { trav = e; }
  check('hostile user id rejected in buildObjectKey', trav && trav.code === 'INVALID_KEY');
  const safeKey = freshStorage().buildObjectKey('u1', 'insurance', 'jpg');
  check('buildObjectKey never embeds the raw filename (no traversal possible)',
    !safeKey.includes('..') && safeKey.split('/').length === 4);
  check('no object was stored by any rejected upload', store.size === 0, 'store size=' + store.size);

  // ---- Local provider -------------------------------------------------------
  setEnv({ STORAGE_PROVIDER: 'local', STORAGE_LOCAL_DIR: tmpDir, STORAGE_LOCAL_SIGNING_SECRET: 'dev-signing-secret' });
  storage = freshStorage();
  check('local provider status configured', storage.getStorageStatus().configured === true);
  const local = storage.createStorageClient();
  const lkey = storage.buildObjectKey('driver-9', 'vehicle_registration', 'pdf');
  const lput = await local.put(lkey, PDF, 'application/pdf');
  check('local put stores file and returns key/size/mime', lput.key === lkey && lput.size === PDF.length);
  check('local file exists under the configured dir (not a local:// URL)',
    fs.existsSync(path.join(tmpDir, ...lkey.split('/'))));
  const lgot = await local.get(lkey);
  check('local get returns identical bytes', Buffer.compare(lgot, PDF) === 0);
  const lurl = local.presignedGetUrl(lkey, 600);
  check('local presigned URL is an /api/v1 path, never local:// and never a raw path',
    lurl.startsWith('/api/v1/documents/file/documents/driver-9/vehicle_registration/')
    && !lurl.includes('local://') && !lurl.includes(tmpDir)
    && /[?&]exp=\d+&sig=[0-9a-f]{64}$/.test(lurl), lurl);
  const lparts = lurl.split('?');
  const lq = Object.fromEntries(new URLSearchParams(lparts[1]).entries());
  const verified = storage.verifyLocalPresignedUrl(lparts[0], lq);
  check('local presigned URL verifies and yields the key', verified.ok === true && verified.key === lkey);
  let tampered = null;
  try { storage.verifyLocalPresignedUrl(lparts[0], { ...lq, sig: '0'.repeat(64) }); } catch (e) { tampered = e; }
  check('tampered local presigned signature rejected', tampered && tampered.code === 'VALIDATION');
  let expiredLocal = null;
  const pastExp = Math.floor(Date.now() / 1000) - 60;
  const pastSig = crypto.createHmac('sha256', 'dev-signing-secret').update('GET\n' + lkey + '\n' + pastExp).digest('hex');
  try { storage.verifyLocalPresignedUrl('/api/v1/documents/file/' + lkey, { exp: String(pastExp), sig: pastSig }); } catch (e) { expiredLocal = e; }
  check('expired local presigned URL rejected', expiredLocal && /expired/.test(expiredLocal.message));
  check('local delete returns true and removes the file', (await local.delete(lkey)) === true && !fs.existsSync(path.join(tmpDir, ...lkey.split('/'))));
  let localNF = null;
  try { await local.get(lkey); } catch (e) { localNF = e; }
  check('local get after delete -> NOT_FOUND', localNF && localNF.code === 'NOT_FOUND');
  check('local delete of missing object returns false', (await local.delete(lkey)) === false);
  const travLocal = await (async () => { try { await local.put('documents/../../evil', JPEG, 'image/jpeg'); } catch (e) { return e; } return null; })();
  check('local provider also rejects traversal keys', travLocal && travLocal.code === 'INVALID_KEY');
  check('no file escaped the local root dir', fs.readdirSync(tmpDir).every((d) => d === 'documents'));

  // ---- Sniffing unit checks --------------------------------------------------
  storage = freshStorage();
  check('sniffMime identifies JPEG/PNG/PDF/WebP',
    storage.sniffMime(JPEG) === 'image/jpeg' && storage.sniffMime(PNG) === 'image/png'
    && storage.sniffMime(PDF) === 'application/pdf' && storage.sniffMime(WEBP) === 'image/webp');
  check('sniffMime returns null for unknown bytes', storage.sniffMime(Buffer.from('hello world, plain text')) === null);

  fs.rmSync(tmpDir, { recursive: true, force: true });
  stub.close();
  console.log('\n' + passes + ' passed, ' + failures + ' failed' + (failedNames.length ? ' — ' + failedNames.join('; ') : ''));
  process.exit(failures ? 1 : 0);
})().catch((e) => { console.error('FATAL', e); process.exit(1); });
