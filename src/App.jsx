import { useState, useEffect, useRef } from 'react';
import { useFS, fs } from './fs.js';
import { runAgent, compactAgent } from './gemini.js';
import { mergeSettings, newUsage } from './defaults.js';
import Agents from './components/Agents.jsx';
import Files from './components/Files.jsx';
import EditorTab from './components/EditorTab.jsx';
import Terminal from './components/Terminal.jsx';
import Settings from './components/Settings.jsx';
import Preview from './components/Preview.jsx';

const uid = () => Math.random().toString(36).slice(2, 10);

function load(key, fallback) {
  try {
    const v = JSON.parse(localStorage.getItem(key));
    return v ?? fallback;
  } catch {
    return fallback;
  }
}

const TABS = [
  ['agents', '🤖', 'Agen'],
  ['editor', '📝', 'Editor'],
  ['files', '📁', 'File'],
  ['terminal', '⌨️', 'Terminal'],
  ['settings', '⚙️', 'Setelan'],
];

const HELP = `Perintah slash:
/plan <tugas>  → agen membuat rencana dan menunggu persetujuan Anda
/compact       → padatkan konteks percakapan
/clear         → hapus riwayat agen ini
/help          → tampilkan bantuan ini`;

export default function App() {
  useFS();
  const [tab, setTab] = useState('agents');
  const [settings, setSettings] = useState(() => mergeSettings(load('orbit.settings', {})));
  const [agents, setAgents] = useState(() =>
    load('orbit.agents', []).map((a) => ({
      ...a,
      usage: a.usage || newUsage(),
      status: a.status === 'running' || a.status === 'waiting' ? 'idle' : a.status,
    }))
  );
  const [current, setCurrent] = useState(null);
  const [draft, setDraft] = useState('');
  const [openFiles, setOpenFiles] = useState([]);
  const [active, setActive] = useState(null);
  const [preview, setPreview] = useState(null);
  const [pending, setPending] = useState({});

  const agentsRef = useRef(agents);
  agentsRef.current = agents;
  const settingsRef = useRef(settings);
  settingsRef.current = settings;
  const ctls = useRef({});
  const resolvers = useRef({});

  useEffect(() => {
    localStorage.setItem('orbit.settings', JSON.stringify(settings));
  }, [settings]);

  useEffect(() => {
    const t = setTimeout(() => {
      try {
        localStorage.setItem('orbit.agents', JSON.stringify(agents));
      } catch {}
    }, 500);
    return () => clearTimeout(t);
  }, [agents]);

  const openFile = (p) => {
    setOpenFiles((o) => (o.includes(p) ? o : [...o, p]));
    setActive(p);
    setTab('editor');
  };
  const closeFile = (p) => {
    setOpenFiles((o) => o.filter((x) => x !== p));
    setActive((a) => {
      if (a !== p) return a;
      const rest = openFiles.filter((x) => x !== p);
      return rest[rest.length - 1] ?? null;
    });
  };

  const visibleFiles = openFiles.filter((p) => fs.isFile(p));
  const activeFile = visibleFiles.includes(active) ? active : visibleFiles[visibleFiles.length - 1] ?? null;

  const updateAgent = (id, fn) => setAgents((list) => list.map((a) => (a.id === id ? fn(a) : a)));

  const newAgent = (title = 'Agen baru') => {
    const a = { id: uid(), title, status: 'idle', contents: [], log: [], plan: [], usage: newUsage(), created: Date.now() };
    setAgents((l) => [a, ...l]);
    setCurrent(a.id);
    return a.id;
  };

  const settle = (id, value) => {
    const r = resolvers.current[id];
    delete resolvers.current[id];
    setPending((p) => {
      const n = { ...p };
      delete n[id];
      return n;
    });
    r?.(value);
  };

  const stopAgent = (id) => {
    ctls.current[id]?.abort();
    settle(id, { aborted: true, allow: false });
  };

  const removeAgent = (id) => {
    stopAgent(id);
    setAgents((l) => l.filter((a) => a.id !== id));
    setCurrent((c) => (c === id ? null : c));
  };

  const askUser = (id, req) =>
    new Promise((resolve) => {
      resolvers.current[id] = resolve;
      setPending((p) => ({ ...p, [id]: req }));
    });

  const alwaysAllow = (tool) => setSettings((s) => ({ ...s, policy: { ...s.policy, [tool]: 'allow' } }));

  const sendToAgent = async (id, text) => {
    const base = agentsRef.current.find((a) => a.id === id);
    if (!base || base.status === 'running' || base.status === 'waiting') return;

    // Perintah slash tingkat aplikasi
    const cmd = text.trim().split(/\s+/)[0];
    if (cmd === '/clear') {
      updateAgent(id, (a) => ({ ...a, contents: [], log: [], plan: [], usage: newUsage(), status: 'idle', title: 'Agen baru' }));
      return;
    }
    if (cmd === '/help') {
      updateAgent(id, (a) => ({ ...a, log: [...a.log, { type: 'info', text: HELP }] }));
      return;
    }

    const ctl = new AbortController();
    ctls.current[id] = ctl;
    const work = {
      ...base,
      contents: [...base.contents],
      log: [...base.log],
      plan: [...base.plan],
      usage: { ...(base.usage || newUsage()) },
      status: 'running',
      title: base.log.length ? base.title : text.replace(/^\/plan\s*/, '').slice(0, 40) || base.title,
    };
    const push = () =>
      updateAgent(id, () => ({ ...work, contents: [...work.contents], log: [...work.log], plan: [...work.plan], usage: { ...work.usage } }));
    push();
    try {
      if (cmd === '/compact') {
        const ok = await compactAgent(work, settingsRef.current, ctl.signal);
        work.log.push({ type: 'info', text: ok ? '🗜 Konteks dipadatkan.' : 'Belum cukup panjang untuk dipadatkan.' });
      } else {
        await runAgent(work, text, settingsRef.current, push, ctl.signal, (req) => askUser(id, req));
      }
      work.status = 'done';
    } catch (e) {
      if (e.name === 'AbortError' || ctl.signal.aborted) {
        work.log.push({ type: 'info', text: 'Dihentikan.' });
        work.status = 'idle';
      } else {
        work.log.push({ type: 'error', text: e.message || String(e) });
        work.status = 'error';
      }
    }
    push();
  };

  const askAgentAbout = (path) => {
    newAgent('Tinjau ' + path);
    setDraft(`Tolong tinjau file ${path}, jelaskan apa yang dilakukannya dan sarankan perbaikan.`);
    setTab('agents');
  };

  const busy = agents.filter((a) => a.status === 'running' || a.status === 'waiting').length;
  const waiting = Object.keys(pending).length;

  return (
    <div className="app">
      <header className="topbar">
        <div className="brand">
          <span className="logo">◉</span> Orbit Code
        </div>
        <div className="topinfo">{waiting ? `${waiting} menunggu Anda` : busy ? `${busy} agen bekerja…` : settings.model}</div>
      </header>

      <main className="content">
        {tab === 'agents' && (
          <Agents
            agents={agents}
            current={current}
            setCurrent={setCurrent}
            newAgent={newAgent}
            send={sendToAgent}
            stop={stopAgent}
            remove={removeAgent}
            openFile={openFile}
            hasKey={!!settings.apiKey}
            goSettings={() => setTab('settings')}
            draft={draft}
            clearDraft={() => setDraft('')}
            pending={pending}
            answer={settle}
            alwaysAllow={alwaysAllow}
          />
        )}
        {tab === 'editor' && (
          <EditorTab
            files={visibleFiles}
            active={activeFile}
            setActive={setActive}
            close={closeFile}
            preview={setPreview}
            askAgent={askAgentAbout}
            goFiles={() => setTab('files')}
          />
        )}
        {tab === 'files' && <Files openFile={openFile} />}
        {tab === 'terminal' && <Terminal preview={setPreview} />}
        {tab === 'settings' && <Settings settings={settings} setSettings={setSettings} />}
      </main>

      <nav className="tabbar">
        {TABS.map(([id, icon, label]) => (
          <button key={id} className={tab === id ? 'on' : ''} onClick={() => setTab(id)}>
            <span className="ti">{icon}</span>
            <span className="tl">{label}</span>
            {id === 'agents' && (busy > 0 || waiting > 0) && <i className={'badge' + (waiting ? ' alert' : '')} />}
          </button>
        ))}
      </nav>

      {preview && <Preview path={preview} onClose={() => setPreview(null)} />}
    </div>
  );
}
