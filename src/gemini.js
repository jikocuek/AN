// Agen coding berbasis Gemini API, dengan konsep yang diport dari Google Antigravity SDK:
// tool bawaan, policy izin, human-in-the-loop, subagen, /plan, budget, usage, kompaksi, dan skills.
import { fs } from './fs.js';
import { runCommand, childrenOf } from './terminal.js';
import { decide } from './policy.js';
import { newUsage, READ_ONLY_TOOLS, WRITE_TOOLS } from './defaults.js';

const API = 'https://generativelanguage.googleapis.com/v1beta/';
const MAX_STEPS = 25;

const abortErr = () => Object.assign(new Error('abort'), { name: 'AbortError' });
const str = (t) => ({ type: 'STRING', description: t });

const DECL = {
  list_directory: {
    description: 'Daftar isi sebuah folder di workspace (default: root).',
    parameters: { type: 'OBJECT', properties: { path: str('Path folder, kosong untuk root') } },
  },
  search_directory: {
    description: 'Cari teks di dalam file-file workspace (tanpa membedakan huruf besar/kecil).',
    parameters: {
      type: 'OBJECT',
      properties: { query: str('Teks yang dicari'), path: str('Batasi ke folder/file ini (opsional)') },
      required: ['query'],
    },
  },
  find_file: {
    description: 'Cari file berdasarkan nama. Boleh memakai * sebagai wildcard.',
    parameters: { type: 'OBJECT', properties: { pattern: str('Bagian nama file atau pola glob') }, required: ['pattern'] },
  },
  view_file: {
    description: 'Lihat isi file dengan nomor baris. Bisa dibatasi dengan start_line dan end_line.',
    parameters: {
      type: 'OBJECT',
      properties: {
        path: str('Path file'),
        start_line: { type: 'INTEGER', description: 'Baris awal (mulai 1)' },
        end_line: { type: 'INTEGER', description: 'Baris akhir' },
      },
      required: ['path'],
    },
  },
  create_file: {
    description: 'Buat file baru dengan isi lengkap (folder dibuat otomatis). Gagal bila file sudah ada kecuali overwrite=true.',
    parameters: {
      type: 'OBJECT',
      properties: { path: str('Path file'), content: str('Isi lengkap file'), overwrite: { type: 'BOOLEAN' } },
      required: ['path', 'content'],
    },
  },
  edit_file: {
    description: 'Ubah file yang ada dengan mengganti old_string dengan new_string. old_string harus unik kecuali replace_all=true.',
    parameters: {
      type: 'OBJECT',
      properties: {
        path: str('Path file'),
        old_string: str('Teks yang diganti, persis seperti di file'),
        new_string: str('Teks pengganti'),
        replace_all: { type: 'BOOLEAN' },
      },
      required: ['path', 'old_string', 'new_string'],
    },
  },
  run_command: {
    description:
      'Jalankan perintah terminal mini: ls, cat, tree, mkdir, touch, rm [-r], mv, cp, echo, grep, node <file.js>. Bukan shell Linux sungguhan.',
    parameters: { type: 'OBJECT', properties: { command: str('Perintah') }, required: ['command'] },
  },
  ask_question: {
    description: 'Tanya pengguna saat butuh klarifikasi. Berikan options bila jawabannya pilihan terbatas.',
    parameters: {
      type: 'OBJECT',
      properties: { question: str('Pertanyaan'), options: { type: 'ARRAY', items: { type: 'STRING' } } },
      required: ['question'],
    },
  },
  invoke_subagent: {
    description: 'Delegasikan tugas ke subagen. Gunakan name "self" untuk klon dirimu sendiri, atau nama subagen yang tersedia.',
    parameters: { type: 'OBJECT', properties: { name: str('Nama subagen'), task: str('Tugas lengkap dan mandiri') }, required: ['name', 'task'] },
  },
  search_web: {
    description: 'Cari informasi di web dan kembalikan ringkasan dengan sumber.',
    parameters: { type: 'OBJECT', properties: { query: str('Kueri pencarian') }, required: ['query'] },
  },
  read_url_content: {
    description: 'Ambil dan baca isi teks dari sebuah URL.',
    parameters: { type: 'OBJECT', properties: { url: str('URL lengkap') }, required: ['url'] },
  },
  update_plan: {
    description: 'Tampilkan atau perbarui daftar rencana tugas untuk pengguna.',
    parameters: {
      type: 'OBJECT',
      properties: {
        steps: {
          type: 'ARRAY',
          items: { type: 'OBJECT', properties: { title: { type: 'STRING' }, done: { type: 'BOOLEAN' } }, required: ['title'] },
        },
      },
      required: ['steps'],
    },
  },
  finish: {
    description: 'Akhiri tugas dan kembalikan ringkasan hasil akhir.',
    parameters: { type: 'OBJECT', properties: { summary: str('Ringkasan hasil') }, required: ['summary'] },
  },
};

const BASE = `Kamu adalah agen coding di dalam aplikasi mobile "Orbit Code".
Kamu bekerja di workspace virtual milik pengguna dan memakai tool untuk melihat, membuat, dan mengubah file.
Aturan:
- Baca file sebelum mengubahnya. Pakai edit_file untuk perubahan kecil dan create_file untuk file baru.
- Untuk tugas lebih dari satu langkah, panggil update_plan dulu, lalu perbarui statusnya saat langkah selesai.
- Terminal bukan shell Linux: tidak ada npm, pip, atau git. JavaScript dijalankan dengan "node file.js" tanpa require.
- Web (HTML/CSS/JS) bisa dipratinjau pengguna lewat tombol Pratinjau.
- Jawab singkat dan jelas, dalam bahasa yang dipakai pengguna. Panggil finish bila tugas selesai.`;

const INTERACTIVE = `\nMode interaktif: bila ada ambiguitas penting, tanyakan lewat ask_question (jangan terlalu sering).`;
const AUTONOMOUS = `\nMode otonom: selesaikan tugas dari awal sampai akhir tanpa bertanya, ambil asumsi yang masuk akal dan sebutkan di hasil.`;
const PLAN_MODE = `\n\nMODE RENCANA (/plan): jelajahi dulu dengan tool baca-saja, lalu panggil update_plan berisi rencana implementasi rinci. Pengguna akan menyetujui atau meminta revisi. Jangan memakai create_file, edit_file, atau run_command sebelum rencana disetujui.`;

export function listSkills() {
  const out = [];
  for (const f of fs.list()) {
    const m = f.match(/^\.skills\/([^/]+)\/SKILL\.md$/);
    if (!m) continue;
    const t = fs.read(f) || '';
    out.push({
      name: (t.match(/^name:\s*(.+)$/m) || [])[1] || m[1],
      desc: (t.match(/^description:\s*(.+)$/m) || [])[1] || '',
      path: f,
    });
  }
  return out;
}

function buildSystem(S, agent, def) {
  let s = BASE;
  if (def) s += `\n\nKamu adalah subagen "${def.name}". ${def.instructions || ''}\nSelesaikan tugasmu lalu panggil finish dengan hasil lengkap.`;
  else s += S.behavior === 'interactive' ? INTERACTIVE : AUTONOMOUS;
  const skills = listSkills();
  if (skills.length)
    s += '\n\nSkill tersedia (baca SKILL.md dengan view_file bila relevan):\n' + skills.map((k) => `- ${k.name}: ${k.desc} [${k.path}]`).join('\n');
  if (!def && S.maxDepth >= 1) {
    s += '\n\nSubagen tersedia untuk invoke_subagent:\n- self: klon dirimu untuk tugas berat agar konteks tetap bersih';
    (S.subagents || []).forEach((a) => (s += `\n- ${a.name}: ${a.description}`));
  }
  if (S.systemInstructions) s += '\n\nInstruksi pengguna:\n' + S.systemInstructions;
  if (!def && agent.planMode) s += PLAN_MODE;
  return s;
}

const sleep = (ms, signal) =>
  new Promise((res, rej) => {
    const t = setTimeout(res, ms);
    signal?.addEventListener('abort', () => {
      clearTimeout(t);
      rej(abortErr());
    });
  });

export async function callGemini({ apiKey, model, contents, signal, system, tools }) {
  if (!apiKey) throw new Error('API key belum diisi. Buka tab Setelan.');
  const body = JSON.stringify({
    ...(system ? { systemInstruction: { parts: [{ text: system }] } } : {}),
    contents,
    ...(tools ? { tools } : {}),
  });
  let lastErr;
  for (let attempt = 0; attempt < 3; attempt++) {
    const res = await fetch(`${API}models/${encodeURIComponent(model)}:generateContent`, {
      method: 'POST',
      signal,
      headers: { 'Content-Type': 'application/json', 'x-goog-api-key': apiKey },
      body,
    });
    let data = null;
    try {
      data = typeof res.json === 'function' ? await res.json() : res.data;
    } catch {}
    if (res.ok) return data;
    lastErr = new Error(data?.error?.message || `HTTP ${res.status}`);
    if (![429, 500, 503].includes(res.status)) throw lastErr;
    await sleep(1500 * (attempt + 1), signal);
  }
  throw lastErr;
}

export async function listModels(apiKey) {
  const res = await fetch(`${API}models?pageSize=200`, { headers: { 'x-goog-api-key': apiKey } });
  const data = typeof res.json === 'function' ? await res.json() : res.data;
  if (!res.ok) throw new Error(data?.error?.message || `HTTP ${res.status}`);
  return (data.models || [])
    .filter((m) => (m.supportedGenerationMethods || []).includes('generateContent'))
    .map((m) => m.name.replace(/^models\//, ''))
    .filter((n) => n.startsWith('gemini'));
}

export async function ping(S) {
  const data = await callGemini({
    apiKey: S.apiKey,
    model: S.model,
    contents: [{ role: 'user', parts: [{ text: 'Balas dengan satu kata: siap' }] }],
    system: 'Jawab sangat singkat.',
  });
  return data?.candidates?.[0]?.content?.parts?.map((p) => p.text).join('') || '(kosong)';
}

function addUsage(u, meta) {
  if (!meta) return;
  const p = meta.promptTokenCount || 0;
  const o = (meta.candidatesTokenCount || 0) + (meta.thoughtsTokenCount || 0);
  u.promptTokens += p;
  u.outputTokens += o;
  u.totalTokens += meta.totalTokenCount || p + o;
  u.lastPrompt = p;
}

function budgetStop(u, b = {}) {
  if (b.maxModelCalls && u.modelCalls >= b.maxModelCalls) return 'MAX_MODEL_CALLS_EXCEEDED (batas panggilan model)';
  if (b.maxToolCalls && u.toolCalls >= b.maxToolCalls) return 'MAX_TOOL_CALLS_EXCEEDED (batas panggilan tool)';
  if (b.maxTotalTokens && u.totalTokens >= b.maxTotalTokens) return 'MAX_TOTAL_TOKENS_EXCEEDED (batas total token)';
  return null;
}

const trunc = (s, n) => (s.length > n ? s.slice(0, n) + '…' : s);

function summarize(name, a) {
  switch (name) {
    case 'create_file':
    case 'edit_file':
      return { path: a.path, size: String(a.content ?? a.new_string ?? '').length };
    case 'run_command':
      return { command: a.command };
    case 'view_file':
    case 'list_directory':
      return { path: a.path || '/' };
    case 'invoke_subagent':
      return { name: a.name, task: trunc(String(a.task || ''), 160) };
    case 'ask_question':
      return { question: a.question };
    case 'update_plan':
      return { steps: (a.steps || []).length };
    case 'finish':
      return {};
    default:
      return a;
  }
}

const stripHtml = (h) =>
  h
    .replace(/<script[\s\S]*?<\/script>/gi, ' ')
    .replace(/<style[\s\S]*?<\/style>/gi, ' ')
    .replace(/<[^>]+>/g, ' ')
    .replace(/&nbsp;/g, ' ')
    .replace(/&amp;/g, '&')
    .replace(/\s+/g, ' ')
    .trim();

// ---------- eksekusi tool ----------
async function execTool(ctx, name, a) {
  const { agent, S, signal } = ctx;
  try {
    switch (name) {
      case 'list_directory': {
        const dir = fs.isDir(a.path || '') ? a.path || '' : null;
        if (dir === null) return 'Error: bukan folder: ' + a.path;
        return childrenOf(dir.replace(/^\/+|\/+$/g, '')).map(([n, d]) => n + (d ? '/' : '')).join('\n') || '(kosong)';
      }
      case 'search_directory': {
        const q = String(a.query || '').toLowerCase();
        const base = (a.path || '').replace(/^\/+|\/+$/g, '');
        const hits = [];
        for (const f of fs.list()) {
          if (base && f !== base && !f.startsWith(base + '/')) continue;
          fs.read(f).split('\n').forEach((l, i) => l.toLowerCase().includes(q) && hits.length < 100 && hits.push(`${f}:${i + 1}: ${l.trim()}`));
        }
        return hits.join('\n') || '(tidak ada hasil)';
      }
      case 'find_file': {
        const p = String(a.pattern || '').toLowerCase();
        const re = p.includes('*') ? new RegExp('^' + p.replace(/[.+?^${}()|[\]\\]/g, '\\$&').replace(/\*/g, '.*') + '$') : null;
        const hits = fs.list().filter((f) => (re ? re.test(f.toLowerCase()) || re.test(f.split('/').pop().toLowerCase()) : f.toLowerCase().includes(p)));
        return hits.join('\n') || '(tidak ada hasil)';
      }
      case 'view_file': {
        const c = fs.read(a.path);
        if (c == null) return 'Error: file tidak ditemukan: ' + a.path;
        const lines = c.split('\n');
        const s = Math.max(1, a.start_line || 1);
        const e = Math.min(lines.length, a.end_line || lines.length);
        const out = lines.slice(s - 1, e).map((l, i) => `${s + i}: ${l}`).join('\n');
        return out.length > 30000 ? out.slice(0, 30000) + '\n...[dipotong, pakai start_line/end_line]' : out || '(file kosong)';
      }
      case 'create_file': {
        if (fs.isFile(a.path) && !a.overwrite) return 'Error: file sudah ada. Pakai edit_file atau overwrite=true.';
        fs.write(a.path, a.content);
        return `OK: menulis ${a.path} (${String(a.content ?? '').length} karakter)`;
      }
      case 'edit_file': {
        const c = fs.read(a.path);
        if (c == null) return 'Error: file tidak ditemukan: ' + a.path;
        const old = String(a.old_string ?? '');
        if (!old) return 'Error: old_string kosong';
        const n = c.split(old).length - 1;
        if (n === 0) return 'Error: old_string tidak ditemukan. Lihat file dengan view_file dulu.';
        if (n > 1 && !a.replace_all) return `Error: old_string ditemukan ${n} kali. Beri konteks lebih banyak atau replace_all=true.`;
        fs.write(a.path, c.split(old).join(String(a.new_string ?? '')));
        return `OK: mengedit ${a.path} (${n} penggantian)`;
      }
      case 'run_command': {
        const r = await runCommand(a.command || '', '');
        return r.out || '(tanpa output)';
      }
      case 'ask_question': {
        const r = await ctx.ask({ kind: 'question', question: a.question, options: a.options || [] });
        if (signal.aborted) throw abortErr();
        return r.answer || '(tidak dijawab)';
      }
      case 'update_plan': {
        agent.plan = (a.steps || []).map((s) => ({ title: String(s.title), done: !!s.done }));
        if (agent.planMode && !agent.planApproved) {
          const r = await ctx.ask({ kind: 'plan', plan: agent.plan });
          if (signal.aborted) throw abortErr();
          if (r.approved) {
            agent.planApproved = true;
            return 'Rencana disetujui pengguna. Lanjutkan implementasi.';
          }
          return 'Pengguna meminta revisi rencana: ' + (r.note || '(tanpa catatan)') + '. Perbarui rencana dengan update_plan.';
        }
        return 'OK: rencana diperbarui';
      }
      case 'invoke_subagent':
        return await runSubagent(ctx, a);
      case 'search_web': {
        const data = await callGemini({
          apiKey: S.apiKey,
          model: S.model,
          signal,
          contents: [{ role: 'user', parts: [{ text: a.query }] }],
          system: 'Cari di web dan jawab ringkas dan faktual dalam bahasa Indonesia.',
          tools: [{ google_search: {} }],
        });
        const cand = data?.candidates?.[0];
        const text = (cand?.content?.parts || []).map((p) => p.text || '').join('');
        const src = (cand?.groundingMetadata?.groundingChunks || []).map((g) => g.web && `- ${g.web.title}: ${g.web.uri}`).filter(Boolean);
        return (text || '(tidak ada hasil)') + (src.length ? '\n\nSumber:\n' + src.slice(0, 6).join('\n') : '');
      }
      case 'read_url_content': {
        const res = await fetch(a.url, { signal });
        const body = typeof res.text === 'function' ? await res.text() : String(res.data ?? '');
        if (!res.ok) return `Error: HTTP ${res.status}`;
        const text = /<html|<body|<div|<p[ >]/i.test(body) ? stripHtml(body) : body;
        return text.length > 20000 ? text.slice(0, 20000) + '\n...[dipotong]' : text;
      }
      case 'finish':
        return a.summary || 'Selesai';
      default:
        return 'Error: tool tidak dikenal: ' + name;
    }
  } catch (e) {
    if (e.name === 'AbortError') throw e;
    return 'Error: ' + e.message;
  }
}

async function runTool(ctx, name, args) {
  const { agent, S, signal, emit } = ctx;
  const base = { type: 'tool', name, args: summarize(name, args) };
  let result;
  let decision = 'allow';

  if (agent.planMode && !agent.planApproved && WRITE_TOOLS.includes(name)) {
    result = 'Error: rencana belum disetujui pengguna. Panggil update_plan dulu.';
    decision = 'diblokir';
  } else {
    const act = decide(S.policy, name);
    if (act === 'deny') {
      result = 'Error: ditolak oleh kebijakan izin';
      decision = 'ditolak';
    } else if (act === 'ask') {
      const a = await ctx.ask({ kind: 'approval', tool: name, args: summarize(name, args) });
      if (signal.aborted) throw abortErr();
      if (!a.allow) {
        result = 'Error: pengguna menolak aksi ini' + (a.note ? ': ' + a.note : '');
        decision = 'ditolak';
      } else decision = 'diizinkan';
    }
  }
  if (result === undefined) result = await execTool(ctx, name, args);
  agent.usage.toolCalls++;
  emit({ ...base, result: trunc(String(result), 500), ok: !String(result).startsWith('Error'), decision });
  return String(result);
}

// ---------- subagen ----------
async function runSubagent(ctx, a) {
  const { S, agent } = ctx;
  const depth = ctx.depth + 1;
  const max = S.maxDepth ?? 2;
  if (depth > max) return 'Error: kedalaman subagen maksimum tercapai (' + max + ')';
  const subs = S.subagents || [];
  const def = a.name === 'self' ? { name: 'self', instructions: '' } : subs.find((s) => s.name === a.name);
  if (!def) return 'Error: subagen tidak dikenal. Tersedia: self, ' + subs.map((s) => s.name).join(', ');

  let tools = def.tools && def.tools.length ? [...def.tools] : [...READ_ONLY_TOOLS, ...WRITE_TOOLS, 'finish'];
  tools = tools.filter((t) => t !== 'ask_question' && t !== 'update_plan' && (t !== 'invoke_subagent' || depth < max));
  if (!tools.includes('finish')) tools.push('finish');

  const subAgent = { usage: agent.usage, planMode: false, planApproved: true, plan: [] };
  const sub = {
    ...ctx,
    agent: subAgent,
    depth,
    contents: [{ role: 'user', parts: [{ text: String(a.task || '') }] }],
    system: buildSystem(S, subAgent, def),
    toolNames: tools,
    emit: (e) => ctx.emit({ ...e, depth }),
  };
  ctx.emit({ type: 'info', text: `↳ subagen "${def.name}" mulai`, depth: ctx.depth });
  const r = await loop(sub);
  ctx.emit({ type: 'info', text: `↳ subagen "${def.name}" selesai`, depth: ctx.depth });
  return r.text || '(subagen tidak memberi hasil)';
}

// ---------- kompaksi ----------
const line = (m) =>
  m.role.toUpperCase() +
  ': ' +
  (m.parts || [])
    .map((p) => {
      if (p.text) return p.text;
      if (p.functionCall) return `[panggil ${p.functionCall.name} ${trunc(JSON.stringify(p.functionCall.args || {}), 200)}]`;
      if (p.functionResponse) return `[hasil ${p.functionResponse.name}: ${trunc(String(p.functionResponse.response?.result ?? ''), 300)}]`;
      return '';
    })
    .join(' ');

export async function compactAgent(agent, S, signal) {
  const c = agent.contents;
  const plain = (m) => m.role === 'user' && (m.parts || []).every((p) => p.text !== undefined);
  let cut = -1;
  for (let i = c.length - 4; i > 0; i--) {
    if (plain(c[i])) {
      cut = i;
      break;
    }
  }
  if (cut <= 0) return false;
  const transcript = c.slice(0, cut).map(line).join('\n').slice(-60000);
  const data = await callGemini({
    apiKey: S.apiKey,
    model: S.model,
    signal,
    system: 'Kamu perangkum yang teliti.',
    contents: [
      {
        role: 'user',
        parts: [
          {
            text:
              'Ringkas percakapan agen coding berikut. Pertahankan: tujuan pengguna, keputusan penting, file yang dibuat/diubah, dan hal yang belum selesai.\n\n' +
              transcript,
          },
        ],
      },
    ],
  });
  const summary = (data?.candidates?.[0]?.content?.parts || []).map((p) => p.text || '').join('').trim();
  if (!summary) return false;
  c.splice(
    0,
    cut,
    { role: 'user', parts: [{ text: '[Ringkasan percakapan sebelumnya]\n' + summary }] },
    { role: 'model', parts: [{ text: 'Baik, saya melanjutkan dari ringkasan itu.' }] }
  );
  agent.usage.lastPrompt = 0;
  return true;
}

// ---------- loop agen ----------
async function loop(ctx) {
  const { agent, S, signal, contents, toolNames, system, emit, onChange } = ctx;
  const tools = [{ functionDeclarations: toolNames.map((n) => ({ name: n, ...DECL[n] })) }];
  let lastText = '';

  for (let step = 0; step < MAX_STEPS; step++) {
    if (signal.aborted) throw abortErr();
    const stop = budgetStop(agent.usage, S.budget);
    if (stop) {
      emit({ type: 'info', text: 'Berhenti: ' + stop });
      return { text: lastText };
    }
    const data = await callGemini({ apiKey: S.apiKey, model: S.model, contents, signal, system, tools });
    agent.usage.modelCalls++;
    addUsage(agent.usage, data?.usageMetadata);

    const cand = data?.candidates?.[0];
    if (!cand?.content) {
      const why = data?.promptFeedback?.blockReason || cand?.finishReason || 'respons kosong';
      throw new Error('Model tidak memberi jawaban (' + why + ')');
    }
    const parts = cand.content.parts || [];
    contents.push({ role: 'model', parts });

    const text = parts.filter((p) => p.text && !p.thought).map((p) => p.text).join('');
    if (text.trim()) {
      lastText = text;
      emit({ type: 'text', text });
    }
    const calls = parts.filter((p) => p.functionCall).map((p) => p.functionCall);
    if (!calls.length) {
      onChange();
      return { text: lastText };
    }

    const responses = [];
    let finished = null;
    for (const c of calls) {
      const result = await runTool(ctx, c.name, c.args || {});
      responses.push({ functionResponse: { name: c.name, response: { result } } });
      if (c.name === 'finish') finished = result;
    }
    contents.push({ role: 'user', parts: responses });
    if (finished !== null) {
      if (ctx.depth === 0 && finished !== lastText) emit({ type: 'text', text: finished });
      onChange();
      return { text: finished };
    }
    if (ctx.depth === 0 && S.compaction && agent.usage.lastPrompt > S.compaction) {
      try {
        if (await compactAgent(agent, S, signal)) emit({ type: 'info', text: '🗜 Konteks dipadatkan (kompaksi)' });
      } catch (e) {
        if (e.name === 'AbortError') throw e;
      }
    }
    onChange();
  }
  emit({ type: 'info', text: `Berhenti setelah ${MAX_STEPS} langkah. Kirim pesan lagi untuk melanjutkan.` });
  return { text: lastText };
}

// Menjalankan satu giliran agen. `agent` dimodifikasi langsung; `onChange` dipanggil setiap ada perubahan.
// `ask(req)` meminta masukan pengguna: {kind:'approval'|'question'|'plan', ...} -> Promise.
export async function runAgent(agent, userText, S, onChange, signal, ask) {
  agent.usage = agent.usage || newUsage();
  let text = userText;
  const m = text.match(/^\/plan\b\s*([\s\S]*)$/);
  agent.planMode = !!m;
  if (m) {
    agent.planApproved = false;
    text = m[1].trim() || 'Buat rencana untuk tugas ini.';
  }

  // Buang giliran model yang menggantung (functionCall tanpa jawaban) akibat dihentikan.
  while (agent.contents.length) {
    const last = agent.contents[agent.contents.length - 1];
    if (last.role === 'model' && last.parts?.some((p) => p.functionCall)) agent.contents.pop();
    else break;
  }
  agent.contents.push({ role: 'user', parts: [{ text }] });
  agent.log.push({ type: 'user', text: userText });
  onChange();

  const waitingAsk = async (req) => {
    agent.status = 'waiting';
    onChange();
    try {
      return await ask(req);
    } finally {
      agent.status = 'running';
      onChange();
    }
  };

  const toolNames = ['list_directory', 'search_directory', 'find_file', 'view_file', 'create_file', 'edit_file', 'run_command', 'search_web', 'read_url_content', 'update_plan', 'finish'];
  if (S.behavior === 'interactive') toolNames.push('ask_question');
  if ((S.maxDepth ?? 2) >= 1) toolNames.push('invoke_subagent');

  await loop({
    agent,
    S,
    signal,
    onChange,
    ask: waitingAsk,
    depth: 0,
    contents: agent.contents,
    system: buildSystem(S, agent, null),
    toolNames,
    emit: (e) => agent.log.push(e),
  });
}
