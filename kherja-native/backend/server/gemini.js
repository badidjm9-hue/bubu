// Gemini access for BUBU AI. Server-side ONLY: the key lives in env GEMINI_API_KEY and never leaves this process (never logged, never returned).
// An injectable interface: client.generate({ system, contents, tools }) -> { text, calls:[{name,args}] }.
//   1. real client  — HTTPS function-calling over the Gemini REST API (generativelanguage.googleapis.com, v1beta generateContent,
//      key in the x-goog-api-key header). Endpoint, request/response shape and the default model id were written from the public docs and
//      are NOT VERIFIED against the live API (no key was available when this was built).
//   2. test double  — deterministic, driven by a JSON script file (AI_DOUBLE_SCRIPT); refused when NODE_ENV=production.
// Zero dependencies (global fetch).
'use strict';
const fs = require('node:fs');

const DEFAULT_MODEL = 'gemini-2.5-flash'; // NOT VERIFIED — override with GEMINI_MODEL
const ENDPOINT = 'https://generativelanguage.googleapis.com/v1beta/models/';

function aiConfig() {
  const provider = process.env.AI_PROVIDER === 'double' && process.env.NODE_ENV !== 'production' ? 'double'
    : (process.env.GEMINI_API_KEY ? 'gemini' : null);
  return { provider, configured: !!provider, model: process.env.GEMINI_MODEL || DEFAULT_MODEL };
}

class UpstreamError extends Error { constructor(m) { super(m); this.name = 'UpstreamError'; } }

// Real client. fetchImpl is injectable for tests; timeout 20 s; the key only goes into a header.
function createGeminiClient(opts) {
  const fetchImpl = (opts && opts.fetchImpl) || fetch;
  return {
    provider: 'gemini',
    async generate({ system, contents, tools }) {
      const key = process.env.GEMINI_API_KEY;
      if (!key) throw new UpstreamError('not configured');
      const body = { systemInstruction: { parts: [{ text: system }] }, contents,
        generationConfig: { temperature: 0.2, maxOutputTokens: 1024 } };
      if (tools && tools.length) {
        body.tools = [{ functionDeclarations: tools }];
        body.toolConfig = { functionCallingConfig: { mode: 'AUTO' } };
      }
      const ac = new AbortController(); const timer = setTimeout(() => ac.abort(), 20000);
      let res;
      try {
        res = await fetchImpl(ENDPOINT + encodeURIComponent(aiConfig().model) + ':generateContent', {
          method: 'POST', headers: { 'Content-Type': 'application/json', 'x-goog-api-key': key }, body: JSON.stringify(body), signal: ac.signal });
      } catch (e) { throw new UpstreamError(e && e.name === 'AbortError' ? 'timeout' : 'network'); } finally { clearTimeout(timer); }
      if (!res.ok) { // body deliberately not echoed; only Google's short error enum (e.g. RESOURCE_EXHAUSTED) is kept, for the server log
        let st = ''; try { const ej = await res.json(); st = ' ' + String((ej && ej.error && ej.error.status) || '').replace(/[^A-Z_]/g, '').slice(0, 40); } catch (_) { /* no body */ }
        throw new UpstreamError('http ' + res.status + st);
      }
      let j; try { j = await res.json(); } catch (_) { throw new UpstreamError('bad json'); }
      const parts = (j && j.candidates && j.candidates[0] && j.candidates[0].content && j.candidates[0].content.parts) || [];
      let text = ''; const calls = [];
      for (const p of parts) {
        if (p && typeof p.text === 'string') text += p.text;
        else if (p && p.functionCall && typeof p.functionCall.name === 'string') calls.push({ name: p.functionCall.name, args: p.functionCall.args && typeof p.functionCall.args === 'object' ? p.functionCall.args : {}, id: p.functionCall.id, ...(typeof p.thoughtSignature === 'string' ? { thoughtSignature: p.thoughtSignature } : {}) });
      }
      return { text, calls };
    },
  };
}

// Deterministic double. Script file (re-read on every call so a test can change it between steps):
//   { "rules": [ { "when": { "text": "regex on the latest user text", "tool": "name of the function whose result just came back" },
//                  "reply": { "text": "…{{json}}…", "calls": [ {"name","args"} ] } } ], "default": { "text": "…" }, "fail": 500? }
// Every request it receives is appended (JSONL) to AI_DOUBLE_LOG so tests can assert what would have been sent to Gemini.
function createDoubleClient() {
  return {
    provider: 'double',
    async generate({ system, contents, tools }) {
      const script = JSON.parse(fs.readFileSync(process.env.AI_DOUBLE_SCRIPT, 'utf8'));
      if (process.env.AI_DOUBLE_LOG) fs.appendFileSync(process.env.AI_DOUBLE_LOG, JSON.stringify({ system, contents, tools: (tools || []).map((t) => t.name), tool_required: Object.fromEntries((tools || []).map((t) => [t.name, (t.parameters && t.parameters.required) || []])) }) + '\n');
      if (script.fail) throw new UpstreamError('double failure ' + script.fail);
      const last = contents[contents.length - 1];
      const fr = last && last.parts.filter((p) => p.functionResponse).map((p) => p.functionResponse);
      let userText = '';
      for (let i = contents.length - 1; i >= 0; i--) { const t = contents[i].role === 'user' && contents[i].parts.find((p) => typeof p.text === 'string'); if (t) { userText = t.text; break; } }
      for (const rule of script.rules || []) {
        const w = rule.when || {};
        if (fr && fr.length) { if (w.tool !== fr[0].name) continue; } else if (w.tool) continue;
        if (w.text && !new RegExp(w.text, 'i').test(userText)) continue;
        const r = JSON.parse(JSON.stringify(rule.reply || {}));
        if (typeof r.text === 'string' && fr && fr.length) r.text = r.text.replace('{{json}}', JSON.stringify(fr[0].response));
        return { text: r.text || '', calls: r.calls || [] };
      }
      return { text: (script.default && script.default.text) || '', calls: (script.default && script.default.calls) || [] };
    },
  };
}

// One client per call: the env decides (so tests / ops can flip it without a restart of the module).
let override = null; // tests inside one process may inject a client
function getClient() {
  if (override) return override;
  const c = aiConfig();
  return c.provider === 'double' ? createDoubleClient() : c.provider === 'gemini' ? createGeminiClient() : null;
}
function setClientForTests(c) { override = c; }

module.exports = { aiConfig, createGeminiClient, createDoubleClient, getClient, setClientForTests, UpstreamError, DEFAULT_MODEL };
