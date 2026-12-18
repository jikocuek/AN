import { useState } from 'react';
import { ping, listModels } from '../gemini.js';
import { TOOL_NAMES, DEFAULT_POLICY, DEFAULT_SUBAGENTS } from '../defaults.js';
import { fs } from '../fs.js';

const ACTIONS = [
  ['allow', 'Izinkan'],
  ['ask', 'Tanya'],
  ['deny', 'Tolak'],
];

export default function Settings({ settings, setSettings }) {
  const [msg, setMsg] = useState('');
  const [busy, setBusy] = useState(false);
  const [models, setModels] = useState([]);
  const [subText, setSubText] = useState(() => JSON.stringify(settings.subagents, null, 2));
  const [subErr, setSubErr] = useState('');
  const set = (k, v) => setSettings((s) => ({ ...s, [k]: v }));
  const setBudget = (k, v) => setSettings((s) => ({ ...s, budget: { ...s.budget, [k]: Math.max(0, parseInt(v, 10) || 0) } }));
  const setPolicy = (tool, action) => setSettings((s) => ({ ...s, policy: { ...s.policy, [tool]: action } }));

  const test = async () => {
    setBusy(true);
    setMsg('Menguji…');
    try {
      setMsg('✅ Terhubung. Balasan: ' + (await ping(settings)));
    } catch (e) {
      setMsg('❌ ' + e.message);
    }
    setBusy(false);
  };

  const loadModels = async () => {
    setBusy(true);
    setMsg('Memuat daftar model…');
    try {
      const list = await listModels(settings.apiKey);
      setModels(list);
      setMsg(`✅ ${list.length} model Gemini tersedia. Pilih di bawah.`);
    } catch (e) {
      setMsg('❌ ' + e.message);
    }
    setBusy(false);
  };

  const saveSubs = (text) => {
    setSubText(text);
    try {
      const v = JSON.parse(text);
      if (!Array.isArray(v)) throw new Error('harus berupa array');
      v.forEach((s) => {
        if (!s.name) throw new Error('setiap subagen butuh "name"');
      });
      setSubErr('');
      set('subagents', v);
    } catch (e) {
      setSubErr('JSON tidak valid: ' + e.message);
    }
  };

  return (
    <div className="scroll pad">
      <h3>Gemini API</h3>
      <label>API key</label>
      <input
        type="password"
        value={settings.apiKey}
        onChange={(e) => set('apiKey', e.target.value.trim())}
        placeholder="AIza…"
        autoCapitalize="off"
        autoCorrect="off"
      />
      <p className="muted">Dapatkan key gratis di aistudio.google.com. Key hanya disimpan di perangkat ini dan dikirim langsung ke Google.</p>
      <label>Model</label>
      <input value={settings.model} onChange={(e) => set('model', e.target.value.trim())} autoCapitalize="off" />
      {models.length > 0 && (
        <select value={settings.model} onChange={(e) => set('model', e.target.value)}>
          {!models.includes(settings.model) && <option value={settings.model}>{settings.model}</option>}
          {models.map((m) => (
            <option key={m} value={m}>{m}</option>
          ))}
        </select>
      )}
      <div className="row">
        <button className="btn primary" disabled={busy} onClick={test}>Uji koneksi</button>
        <button className="btn" disabled={busy || !settings.apiKey} onClick={loadModels}>Muat daftar model</button>
      </div>
      {msg && <p className="note">{msg}</p>}

      <h3>Perilaku agen</h3>
      <div className="row">
        {[['interactive', 'Interaktif'], ['autonomous', 'Otonom']].map(([v, l]) => (
          <button key={v} className={'btn' + (settings.behavior === v ? ' primary' : '')} onClick={() => set('behavior', v)}>
            {l}
          </button>
        ))}
      </div>
      <p className="muted">Interaktif: agen boleh bertanya (ask_question). Otonom: agen menyelesaikan tugas sendiri.</p>
      <label>Instruksi sistem tambahan (persona)</label>
      <textarea rows={3} value={settings.systemInstructions} onChange={(e) => set('systemInstructions', e.target.value)} placeholder="Contoh: Selalu tulis kode dengan komentar bahasa Indonesia." />

      <h3>Izin tool</h3>
      <p className="muted">Seperti policy di Antigravity SDK: izinkan, tanya dulu, atau tolak. "Semua tool lain" berlaku untuk tool tanpa aturan khusus.</p>
      {['*', ...TOOL_NAMES].map((t) => (
        <div key={t} className="prow">
          <code>{t === '*' ? 'Semua tool lain' : t}</code>
          <select value={settings.policy[t] || (t === '*' ? 'allow' : '')} onChange={(e) => setPolicy(t, e.target.value)}>
            {t !== '*' && !settings.policy[t] && <option value="">(ikut global)</option>}
            {ACTIONS.map(([v, l]) => (
              <option key={v} value={v}>{l}</option>
            ))}
          </select>
        </div>
      ))}
      <div className="row">
        <button className="btn" onClick={() => set('policy', { ...DEFAULT_POLICY })}>Bawaan</button>
        <button className="btn" onClick={() => set('policy', { '*': 'allow', create_file: 'ask', edit_file: 'ask', run_command: 'ask' })}>Hati-hati</button>
        <button className="btn" onClick={() => set('policy', { '*': 'allow' })}>Izinkan semua</button>
      </div>

      <h3>Anggaran sesi (0 = tanpa batas)</h3>
      <label>Maks. panggilan model</label>
      <input type="number" inputMode="numeric" value={settings.budget.maxModelCalls} onChange={(e) => setBudget('maxModelCalls', e.target.value)} />
      <label>Maks. panggilan tool</label>
      <input type="number" inputMode="numeric" value={settings.budget.maxToolCalls} onChange={(e) => setBudget('maxToolCalls', e.target.value)} />
      <label>Maks. total token</label>
      <input type="number" inputMode="numeric" value={settings.budget.maxTotalTokens} onChange={(e) => setBudget('maxTotalTokens', e.target.value)} />

      <h3>Kompaksi konteks</h3>
      <label>Padatkan saat token prompt melebihi (0 = mati)</label>
      <input type="number" inputMode="numeric" value={settings.compaction} onChange={(e) => set('compaction', Math.max(0, parseInt(e.target.value, 10) || 0))} />

      <h3>Subagen</h3>
      <label>Kedalaman maksimum (0 = nonaktif)</label>
      <input type="number" inputMode="numeric" value={settings.maxDepth} onChange={(e) => set('maxDepth', Math.max(0, parseInt(e.target.value, 10) || 0))} />
      <label>Definisi subagen (JSON: name, description, instructions, tools)</label>
      <textarea rows={8} className="mono" value={subText} onChange={(e) => saveSubs(e.target.value)} spellCheck="false" />
      {subErr && <p className="note">⚠ {subErr}</p>}
      <button className="btn" onClick={() => { setSubText(JSON.stringify(DEFAULT_SUBAGENTS, null, 2)); set('subagents', DEFAULT_SUBAGENTS); setSubErr(''); }}>
        Kembalikan bawaan
      </button>

      <h3>Skills</h3>
      <p className="muted">
        Taruh skill di workspace pada <code>.skills/nama/SKILL.md</code> dengan baris <code>name:</code> dan <code>description:</code>. Agen otomatis tahu dan membacanya saat relevan.
      </p>

      <h3>Workspace</h3>
      <button className="btn danger" onClick={() => confirm('Hapus semua file dan kembalikan contoh awal?') && fs.reset()}>
        Reset workspace
      </button>

      <h3>Batasan</h3>
      <p className="muted">
        Terminal adalah emulasi mini (bukan shell Linux): tidak ada npm, pip, atau git. JavaScript dijalankan di mesin WebView. File tersimpan di penyimpanan lokal aplikasi.
      </p>
    </div>
  );
}
