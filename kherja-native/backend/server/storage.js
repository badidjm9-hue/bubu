// BUBU — object-storage integration (Phase 7, workstream C).
// Zero npm dependencies; uses only Node built-ins (node:http, node:https,
// node:crypto, node:fs, node:path).
//
// Replaces the `local://documents/...` placeholders the server used to store
// in the `documents.file_url` column. All document bytes go through this
// module; callers only ever see storage keys and short-lived presigned URLs.
// Clients NEVER see credentials: keys live only in server-side env vars and
// are never logged, never returned by any function, and never embedded in
// a URL.
//
// Providers (STORAGE_PROVIDER env, default "local"):
//   local — development behaviour: files are written under STORAGE_LOCAL_DIR
//           (default <server-dir>/storage-data). Presigned URLs are HMAC
//           signed local download URLs served by a server route (see the
//           wiring spec in the Phase 7 report); they are NOT raw file paths
//           and never start with "local://".
//   s3    — S3-compatible object storage (AWS S3, MinIO, R2, Wasabi, ...)
//           via SigV4 signing implemented here with node:crypto. Path-style
//           addressing: <endpoint>/<bucket>/<key>. Documents are fetched
//           via short-lived presigned GET URLs (default 15 min, max 7 days).
//           There is no public listing and no public bucket access.
//
// Env (all EMPTY by default — nothing is faked):
//   STORAGE_PROVIDER          "s3" | "local" (default "local")
//   STORAGE_ENDPOINT          S3 endpoint base URL, e.g. https://s3.eu-west-1.amazonaws.com
//                             or http://127.0.0.1:9000 (MinIO). Required for s3.
//   STORAGE_BUCKET            Bucket name. Required for s3.
//   STORAGE_REGION            e.g. eu-west-1. Required for s3 (default "us-east-1"
//                             is NOT silently assumed for signing: if unset the
//                             client reports NOT_CONFIGURED).
//   STORAGE_ACCESS_KEY        S3 access key id. Required for s3.
//   STORAGE_SECRET_KEY        S3 secret access key. Required for s3.
//   STORAGE_PUBLIC_BASE_URL   Optional. If set, getPublicUrl() returns
//                             <base>/<key> for objects the operator has made
//                             public. Documents are private by default: leave
//                             unset and use presignedGetUrl().
//   STORAGE_LOCAL_DIR         Local-provider root dir (default ./storage-data).
//   STORAGE_LOCAL_SIGNING_SECRET
//                             HMAC secret for local presigned URLs. If unset,
//                             a random per-process secret is used (URLs stop
//                             working after a restart — fine for dev).
//   STORAGE_MAX_FILE_BYTES    Max upload size (default 10485760 = 10 MiB).
//
// Missing config is a hard error, never a fake success: createStorageClient()
// throws StorageError { code: 'NOT_CONFIGURED' } and every operation on an
// unconfigured client throws the same. getStorageStatus() is safe for
// /health: it never includes secrets.
//
// File validation (validateUpload):
//   - allowlist of MIME types: image/jpeg, image/png, image/webp,
//     application/pdf. Anything else is rejected.
//   - max size (STORAGE_MAX_FILE_BYTES, default 10 MiB).
//   - magic-byte sniffing: the sniffed type must match the declared
//     Content-Type; a mismatch is rejected (no extension spoofing).
//   - object keys are namespaced per user/document:
//     documents/<userId>/<docType>/<uuid>.<ext-from-sniffed-mime>
//     The extension comes from the sniffed bytes, never the original
//     filename. validateObjectKey() rejects any key containing "..",
//     backslashes, a leading slash, or characters outside the allowlist.
//
// Live cloud verification is BLOCKED pending user credentials: no real S3
// account exists. The test suite (test-storage.js) verifies the client
// against a local in-memory stub S3 endpoint.
'use strict';

const http = require('node:http');
const https = require('node:https');
const crypto = require('node:crypto');
const fs = require('node:fs');
const path = require('node:path');

// ---------------------------------------------------------------- errors
class StorageError extends Error {
  constructor(code, message) {
    super(message);
    this.name = 'StorageError';
    this.code = code; // NOT_CONFIGURED | VALIDATION | NOT_FOUND | UPSTREAM | INVALID_KEY
  }
}
function notConfigured(detail) {
  return new StorageError('NOT_CONFIGURED', 'Object storage is not configured: ' + detail);
}

// ---------------------------------------------------------------- config
const DEFAULT_MAX_BYTES = 10 * 1024 * 1024; // 10 MiB
const DEFAULT_PRESIGN_SECONDS = 900; // 15 min
const MAX_PRESIGN_SECONDS = 7 * 24 * 60 * 60; // 7 days (S3 limit)

function storageConfig() {
  const provider = (process.env.STORAGE_PROVIDER || 'local').trim().toLowerCase();
  return {
    provider: provider === 's3' ? 's3' : provider === 'local' ? 'local' : provider,
    endpoint: (process.env.STORAGE_ENDPOINT || '').trim().replace(/\/+$/, ''),
    bucket: (process.env.STORAGE_BUCKET || '').trim(),
    region: (process.env.STORAGE_REGION || '').trim(),
    accessKey: (process.env.STORAGE_ACCESS_KEY || '').trim(),
    secretKey: (process.env.STORAGE_SECRET_KEY || '').trim(),
    publicBaseUrl: (process.env.STORAGE_PUBLIC_BASE_URL || '').trim().replace(/\/+$/, ''),
    localDir: (process.env.STORAGE_LOCAL_DIR || '').trim() || path.join(__dirname, 'storage-data'),
    localSigningSecret: (process.env.STORAGE_LOCAL_SIGNING_SECRET || '').trim(),
    maxBytes: Math.max(1, parseInt(process.env.STORAGE_MAX_FILE_BYTES || '', 10) || DEFAULT_MAX_BYTES),
  };
}

// Public status for /health and logs. NEVER includes secrets.
function getStorageStatus() {
  const c = storageConfig();
  if (c.provider === 's3') {
    const missing = [];
    if (!c.endpoint) missing.push('STORAGE_ENDPOINT');
    if (!c.bucket) missing.push('STORAGE_BUCKET');
    if (!c.region) missing.push('STORAGE_REGION');
    if (!c.accessKey) missing.push('STORAGE_ACCESS_KEY');
    if (!c.secretKey) missing.push('STORAGE_SECRET_KEY');
    return { provider: 's3', configured: missing.length === 0, missing, bucket: c.bucket || null, region: c.region || null, endpoint: c.endpoint || null };
  }
  if (c.provider === 'local') return { provider: 'local', configured: true, localDir: c.localDir };
  return { provider: c.provider, configured: false, missing: ['STORAGE_PROVIDER must be "s3" or "local"'] };
}

function assertConfigured(c) {
  if (c.provider !== 's3' && c.provider !== 'local') {
    throw notConfigured('STORAGE_PROVIDER must be "s3" or "local" (got "' + c.provider + '")');
  }
  if (c.provider === 's3') {
    const missing = [];
    if (!c.endpoint) missing.push('STORAGE_ENDPOINT');
    if (!c.bucket) missing.push('STORAGE_BUCKET');
    if (!c.region) missing.push('STORAGE_REGION');
    if (!c.accessKey) missing.push('STORAGE_ACCESS_KEY');
    if (!c.secretKey) missing.push('STORAGE_SECRET_KEY');
    if (missing.length) throw notConfigured('missing ' + missing.join(', ') + ' (see backend/server/.env.example)');
  }
}

// ------------------------------------------------------- validation
const ALLOWED_MIME = Object.freeze({
  'image/jpeg': 'jpg',
  'image/png': 'png',
  'image/webp': 'webp',
  'application/pdf': 'pdf',
});

// Magic-byte sniffing. Returns the detected MIME or null.
function sniffMime(buf) {
  if (!Buffer.isBuffer(buf) || buf.length < 4) return null;
  if (buf[0] === 0xff && buf[1] === 0xd8 && buf[2] === 0xff) return 'image/jpeg';
  if (buf.length >= 8 && buf[0] === 0x89 && buf[1] === 0x50 && buf[2] === 0x4e && buf[3] === 0x47
    && buf[4] === 0x0d && buf[5] === 0x0a && buf[6] === 0x1a && buf[7] === 0x0a) return 'image/png';
  if (buf.length >= 12 && buf.toString('latin1', 0, 4) === 'RIFF' && buf.toString('latin1', 8, 12) === 'WEBP') return 'image/webp';
  if (buf.toString('latin1', 0, 4) === '%PDF') return 'application/pdf';
  return null;
}

function validationError(msg) { return new StorageError('VALIDATION', msg); }

// Validates an upload BEFORE any bytes are stored. Returns
// { mime, ext } on success; throws StorageError VALIDATION otherwise.
function validateUpload(buffer, contentType, filename) {
  const maxBytes = storageConfig().maxBytes;
  if (!Buffer.isBuffer(buffer) || buffer.length === 0) throw validationError('uploaded file is empty');
  if (buffer.length > maxBytes) throw validationError('file exceeds maximum size of ' + maxBytes + ' bytes');
  const declared = String(contentType || '').trim().toLowerCase().split(';')[0].trim();
  if (!ALLOWED_MIME[declared]) throw validationError('content type not allowed: ' + (declared || '(missing)') + ' (allowed: ' + Object.keys(ALLOWED_MIME).join(', ') + ')');
  const sniffed = sniffMime(buffer);
  if (!sniffed) throw validationError('file content is not a recognised image or PDF (magic bytes not matched)');
  if (sniffed !== declared) throw validationError('content-type mismatch: declared ' + declared + ' but file content is ' + sniffed);
  if (filename !== undefined && filename !== null && String(filename).length > 255) throw validationError('filename too long');
  return { mime: sniffed, ext: ALLOWED_MIME[sniffed] };
}

// ------------------------------------------------------- object keys
const ID_SEGMENT = /^[A-Za-z0-9][A-Za-z0-9_-]{0,127}$/;
const KEY_RE = /^documents\/[A-Za-z0-9][A-Za-z0-9_-]{0,127}\/[A-Za-z0-9][A-Za-z0-9_-]{0,127}\/[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\.[a-z0-9]{3,4}$/;

function validateObjectKey(key) {
  if (typeof key !== 'string' || !key) throw new StorageError('INVALID_KEY', 'object key must be a non-empty string');
  if (key.includes('..') || key.includes('\\') || key.startsWith('/') || key.includes('//')) {
    throw new StorageError('INVALID_KEY', 'object key contains a forbidden path component: ' + key);
  }
  if (!KEY_RE.test(key)) throw new StorageError('INVALID_KEY', 'object key is not a valid namespaced document key: ' + key);
  return key;
}

// Builds a safe namespaced key. The original filename is NEVER used: the
// extension comes from the sniffed MIME and the basename is a fresh UUID,
// so a hostile filename (e.g. "../../etc/passwd") cannot traverse or
// overwrite anything.
function buildObjectKey(userId, docType, ext) {
  if (!ID_SEGMENT.test(String(userId || ''))) throw new StorageError('INVALID_KEY', 'invalid user id for object key');
  if (!ID_SEGMENT.test(String(docType || ''))) throw new StorageError('INVALID_KEY', 'invalid document type for object key');
  if (!/^[a-z0-9]{3,4}$/.test(String(ext || ''))) throw new StorageError('INVALID_KEY', 'invalid extension for object key');
  return 'documents/' + userId + '/' + docType + '/' + crypto.randomUUID() + '.' + ext;
}

// ------------------------------------------------------- SigV4 (S3)
function hmac(key, data) { return crypto.createHmac('sha256', key).update(data).digest(); }
function sha256Hex(data) { return crypto.createHash('sha256').update(data).digest('hex'); }
function amzDate(d) {
  const p = (n) => String(n).padStart(2, '0');
  return d.getUTCFullYear() + p(d.getUTCMonth() + 1) + p(d.getUTCDate()) + 'T' + p(d.getUTCHours()) + p(d.getUTCMinutes()) + p(d.getUTCSeconds()) + 'Z';
}
function signingKey(secret, dateStamp, region, service) {
  const kDate = hmac('AWS4' + secret, dateStamp);
  const kRegion = hmac(kDate, region);
  const kService = hmac(kRegion, service);
  return hmac(kService, 'aws4_request');
}
function encodeKey(key) {
  // S3 keys: each path segment is URI-encoded, '/' separators preserved.
  return key.split('/').map((s) => encodeURIComponent(s)).join('/');
}

// Builds the SigV4 Authorization header for a request. Exported for tests.
function signV4({ accessKey, secretKey, region, method, url, headers, payloadHash, now }) {
  const u = new URL(url);
  const dateStamp = amzDate(now).slice(0, 8);
  const amzDateStr = amzDate(now);
  const signedHeaders = Object.keys(headers).map((h) => h.toLowerCase()).sort();
  const canonicalHeaders = signedHeaders.map((h) => h + ':' + String(headers[h]).trim().replace(/\s+/g, ' ') + '\n').join('');
  const canonicalRequest = [method, u.pathname, u.search.slice(1), canonicalHeaders, signedHeaders.join(';'), payloadHash].join('\n');
  const scope = dateStamp + '/' + region + '/s3/aws4_request';
  const stringToSign = ['AWS4-HMAC-SHA256', amzDateStr, scope, sha256Hex(canonicalRequest)].join('\n');
  const signature = hmac(signingKey(secretKey, dateStamp, region, 's3'), stringToSign).toString('hex');
  return 'AWS4-HMAC-SHA256 Credential=' + accessKey + '/' + scope
    + ', SignedHeaders=' + signedHeaders.join(';') + ', Signature=' + signature;
}

// Presigned GET URL (query-string auth). Exported for tests so the test can
// independently recompute the signature.
function presignV4({ accessKey, secretKey, region, url, expiresIn, now }) {
  if (!Number.isInteger(expiresIn) || expiresIn < 1 || expiresIn > MAX_PRESIGN_SECONDS) {
    throw validationError('expiresIn must be 1..' + MAX_PRESIGN_SECONDS + ' seconds');
  }
  const u = new URL(url);
  const dateStamp = amzDate(now).slice(0, 8);
  const amzDateStr = amzDate(now);
  const scope = dateStamp + '/' + region + '/s3/aws4_request';
  const credential = accessKey + '/' + scope;
  const params = new URLSearchParams({
    'X-Amz-Algorithm': 'AWS4-HMAC-SHA256',
    'X-Amz-Credential': credential,
    'X-Amz-Date': amzDateStr,
    'X-Amz-Expires': String(expiresIn),
    'X-Amz-SignedHeaders': 'host',
  });
  const canonicalRequest = ['GET', u.pathname, params.toString().replace(/\+/g, '%20'),
    'host:' + u.host + '\n', 'host', 'UNSIGNED-PAYLOAD'].join('\n');
  const stringToSign = ['AWS4-HMAC-SHA256', amzDateStr, scope, sha256Hex(canonicalRequest)].join('\n');
  const signature = hmac(signingKey(secretKey, dateStamp, region, 's3'), stringToSign).toString('hex');
  params.set('X-Amz-Signature', signature);
  u.search = params.toString();
  return u.toString();
}

// ------------------------------------------------------- HTTP helper
function httpRequest(url, { method, headers, body, timeoutMs }) {
  return new Promise((resolve, reject) => {
    const u = new URL(url);
    const lib = u.protocol === 'https:' ? https : http;
    const req = lib.request(u, { method, headers }, (res) => {
      const chunks = [];
      res.on('data', (c) => chunks.push(c));
      res.on('end', () => resolve({ status: res.statusCode, headers: res.headers, body: Buffer.concat(chunks) }));
    });
    req.on('error', reject);
    req.setTimeout(timeoutMs || 15000, () => req.destroy(new Error('storage request timed out')));
    if (body) req.write(body);
    req.end();
  });
}

// ------------------------------------------------------- local provider
// Per-process fallback signing secret (dev only): URLs stop working after
// a restart unless STORAGE_LOCAL_SIGNING_SECRET is set.
const localSigningSecret = storageConfig().localSigningSecret || crypto.randomBytes(32).toString('hex');

function localSign(key, exp) {
  return crypto.createHmac('sha256', localSigningSecret).update('GET\n' + key + '\n' + exp).digest('hex');
}

// Verifies a local presigned download URL (path + query object as parsed
// from the request). Returns { ok: true, key } or throws StorageError.
function verifyLocalPresignedUrl(pathname, query) {
  const prefix = '/api/v1/documents/file/';
  if (!pathname.startsWith(prefix)) throw new StorageError('VALIDATION', 'not a signed document download URL');
  const key = decodeURIComponent(pathname.slice(prefix.length));
  const exp = parseInt(query.exp || '', 10);
  const sig = String(query.sig || '');
  if (!Number.isInteger(exp) || !sig) throw new StorageError('VALIDATION', 'signed URL is missing exp/sig');
  if (exp * 1000 < Date.now()) throw new StorageError('VALIDATION', 'signed URL has expired');
  const expected = localSign(key, exp);
  const a = Buffer.from(sig, 'utf8'), b = Buffer.from(expected, 'utf8');
  if (a.length !== b.length || !crypto.timingSafeEqual(a, b)) throw new StorageError('VALIDATION', 'signed URL signature is invalid');
  return { ok: true, key: validateObjectKey(key) };
}

function localPath(c, key) {
  // Key is validated first, so no traversal is possible here.
  validateObjectKey(key);
  return path.join(c.localDir, ...key.split('/'));
}

// ------------------------------------------------------- client factory
function createStorageClient(envOverride) {
  const c = envOverride ? { ...storageConfig(), ...envOverride } : storageConfig();
  assertConfigured(c);

  if (c.provider === 'local') {
    return {
      provider: 'local',
      async put(key, buffer, contentType) {
        validateObjectKey(key);
        const v = validateUpload(buffer, contentType);
        const p = localPath(c, key);
        await fs.promises.mkdir(path.dirname(p), { recursive: true });
        await fs.promises.writeFile(p, buffer);
        return { key, size: buffer.length, mime: v.mime };
      },
      async get(key) {
        validateObjectKey(key);
        try { return await fs.promises.readFile(localPath(c, key)); }
        catch (e) { if (e.code === 'ENOENT') throw new StorageError('NOT_FOUND', 'object not found: ' + key); throw e; }
      },
      async delete(key) {
        validateObjectKey(key);
        try { await fs.promises.unlink(localPath(c, key)); return true; }
        catch (e) { if (e.code === 'ENOENT') return false; throw e; }
      },
      // Short-lived HMAC-signed download URL. Served by the server route
      // GET /api/v1/documents/file/<key>?exp=&sig= (see wiring spec).
      // Never a raw file path and never "local://".
      presignedGetUrl(key, expiresIn) {
        validateObjectKey(key);
        const secs = expiresIn === undefined ? DEFAULT_PRESIGN_SECONDS : expiresIn;
        if (!Number.isInteger(secs) || secs < 1 || secs > MAX_PRESIGN_SECONDS) throw validationError('expiresIn must be 1..' + MAX_PRESIGN_SECONDS + ' seconds');
        const exp = Math.floor(Date.now() / 1000) + secs;
        return '/api/v1/documents/file/' + encodeKey(key) + '?exp=' + exp + '&sig=' + localSign(key, exp);
      },
      getPublicUrl() { return null; }, // local files are private; use presignedGetUrl()
    };
  }

  // ---- S3 provider ------------------------------------------------------
  const base = c.endpoint + '/' + c.bucket;
  async function s3Request(method, key, { body, contentType, extraHeaders } = {}) {
    const url = base + '/' + encodeKey(key);
    const now = new Date();
    const payloadHash = sha256Hex(body || '');
    const headers = {
      host: new URL(url).host,
      'x-amz-content-sha256': payloadHash,
      'x-amz-date': amzDate(now),
      ...(contentType ? { 'content-type': contentType } : {}),
      ...(extraHeaders || {}),
    };
    headers.authorization = signV4({
      accessKey: c.accessKey, secretKey: c.secretKey, region: c.region,
      method, url, headers, payloadHash, now,
    });
    const res = await httpRequest(url, { method, headers, body });
    if (res.status === 404) throw new StorageError('NOT_FOUND', 'object not found: ' + key);
    if (res.status < 200 || res.status >= 300) {
      throw new StorageError('UPSTREAM', 'storage provider returned HTTP ' + res.status + ' for ' + method + ' ' + key);
    }
    return res;
  }

  return {
    provider: 's3',
    async put(key, buffer, contentType) {
      validateObjectKey(key);
      const v = validateUpload(buffer, contentType);
      await s3Request('PUT', key, { body: buffer, contentType: v.mime });
      return { key, size: buffer.length, mime: v.mime };
    },
    async get(key) {
      validateObjectKey(key);
      const res = await s3Request('GET', key);
      return res.body;
    },
    async delete(key) {
      validateObjectKey(key);
      try { await s3Request('DELETE', key); return true; }
      catch (e) { if (e.code === 'NOT_FOUND') return false; throw e; }
    },
    presignedGetUrl(key, expiresIn) {
      validateObjectKey(key);
      const secs = expiresIn === undefined ? DEFAULT_PRESIGN_SECONDS : expiresIn;
      return presignV4({
        accessKey: c.accessKey, secretKey: c.secretKey, region: c.region,
        url: base + '/' + encodeKey(key), expiresIn: secs, now: new Date(),
      });
    },
    // Only meaningful when the operator made the bucket/object public.
    getPublicUrl(key) {
      validateObjectKey(key);
      return c.publicBaseUrl ? c.publicBaseUrl + '/' + encodeKey(key) : null;
    },
  };
}

module.exports = {
  StorageError,
  storageConfig,
  getStorageStatus,
  sniffMime,
  validateUpload,
  buildObjectKey,
  validateObjectKey,
  signV4,
  presignV4,
  verifyLocalPresignedUrl,
  createStorageClient,
  ALLOWED_MIME,
  DEFAULT_MAX_BYTES,
  DEFAULT_PRESIGN_SECONDS,
  MAX_PRESIGN_SECONDS,
};
