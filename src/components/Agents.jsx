import { useEffect, useRef, useState } from 'react';

const STATUS = { idle: 'Siap', running: 'Bekerja', waiting: 'Menunggu Anda', done: 'Selesai', error: 'Gagal' };
const SLASH = ['/plan ', '/compact', '/clear', '/help'];

function RichText({ text }) {
  const parts = text.split(/```/);
  return (
    <>
      {parts.map((p, i) =>
        i % 2 ? (
          <pre key={i} className="codeblock">{p.replace(/^[a-zA-Z0-9+#-]*\n/, '')}</pre>
        ) : (
          <span key={i} className="plain">{p}</span>
        )
      )}
    </>
  );
}

const fmtTok = (n) => (n >= 1000 ? (n / 1000).toFixed(1) + 'k' : String(n || 0));

function List({ agents, setCurrent, newAgent, remove, hasKey, goSettings, pending }) {
  return (
    <div className="agents">
      <div className="toolbar">
        <b>Agent Manager</b>
        <div className="spacer" />
        <button className="btn primary" onClick={() => newAgent()}>+ Agen baru</button>
      </div>
      {!hasKey && (
        <div className="banner" onClick={goSettings}>
          API key Gemini belum diisi. Ketuk untuk membuka Setelan.
        </div>
      )}
      <div className="scroll">
        {agents.length === 0 && <p className="muted pad">Belum ada agen. Buat agen baru lalu beri tugas coding.</p>}
        {agents.map((a) => {
          const last = [...a.log].reverse().find((l) => l.type === 'text');
          const done = a.plan.filter((s) => s.done).length;
          return (
            <div key={a.id} className="card" onClick={() => setCurrent(a.id)}>
              <div className="card-top">
                <span className={'dot ' + a.status} />
                <b className="ctitle">{a.title}</b>
                <span className="chip">{pending[a.id] ? 'Butuh persetujuan' : STATUS[a.status]}</span>
              </div>
              {a.plan.length > 0 && <div className="muted small">Rencana {done}/{a.plan.length}</div>}
              {last && <div className="snippet">{last.text.slice(0, 120)}</div>}
              <button
                className="dots"
                onClick={(e) => {
                  e.stopPropagation();
                  confirm('Hapus agen ini?') && remove(a.id);
                }}
              >
                🗑
              </button>
            </div>
          );
        })}
      </div>
    </div>
  );
}

function Interaction({ req, onAnswer, alwaysAllow }) {
  const [text, setText] = useState('');
  if (req.kind === 'approval') {
    const a = req.args || {};
    return (
      <div className="ask">
        <b>🔐 Izinkan {req.tool}?</b>
        <pre className="askargs">{a.command || a.path || JSON.stringify(a)}</pre>
        <div className="row">
          <button className="btn primary" onClick={() => onAnswer({ allow: true })}>Izinkan</button>
          <button className="btn" onClick={() => { alwaysAllow(req.tool); onAnswer({ allow: true }); }}>Selalu izinkan</button>
          <button className="btn danger" onClick={() => onAnswer({ allow: false })}>Tolak</button>
        </div>
      </div>
    );
  }
  if (req.kind === 'question') {
    return (
      <div className="ask">
        <b>❓ {req.question}</b>
        <div className="row wrap">
          {(req.options || []).map((o) => (
            <button key={o} className="btn" onClick={() => onAnswer({ answer: o })}>{o}</button>
          ))}
        </div>
        <div className="row">
          <input value={text} onChange={(e) => setText(e.target.value)} placeholder="Ketik jawaban…" />
          <button className="btn primary" onClick={() => text.trim() && onAnswer({ answer: text.trim() })}>Kirim</button>
        </div>
      </div>
    );
  }
  return (
    <div className="ask">
      <b>📋 Setujui rencana ini?</b>
      <div className="plan">
        {(req.plan || []).map((s, i) => (
          <div key={i} className="step">☐ {s.title}</div>
        ))}
      </div>
      <div className="row">
        <button className="btn primary" onClick={() => onAnswer({ approved: true })}>Setujui</button>
      </div>
      <div className="row">
        <input value={text} onChange={(e) => setText(e.target.value)} placeholder="Catatan revisi…" />
        <button className="btn" onClick={() => onAnswer({ approved: false, note: text.trim() })}>Revisi</button>
      </div>
    </div>
  );
}

function Detail({ agent, send, stop, openFile, back, hasKey, goSettings, draft, clearDraft, pending, answer, alwaysAllow }) {
  const [text, setText] = useState(draft || '');
  const end = useRef(null);
  useEffect(() => {
    if (draft) clearDraft();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);
  const req = pending[agent.id];
  useEffect(() => {
    end.current?.scrollIntoView({ block: 'end' });
  }, [agent.log.length, agent.status, req]);

  const busy = agent.status === 'running' || agent.status === 'waiting';
  const u = agent.usage || {};
  const submit = () => {
    const t = text.trim();
    if (!t || busy) return;
    if (!hasKey && !/^\/(clear|help)/.test(t)) return goSettings();
    setText('');
    send(agent.id, t);
  };

  return (
    <div className="agent-detail">
      <div className="toolbar">
        <button className="btn" onClick={back}>←</button>
        <b className="ctitle">{agent.title}</b>
        <div className="spacer" />
        <span className="chip" title="Token total · panggilan model · panggilan tool">
          {fmtTok(u.totalTokens)} tok · {u.modelCalls || 0}m · {u.toolCalls || 0}t
        </span>
        <span className={'dot ' + agent.status} />
      </div>
      <div className="scroll log">
        {agent.plan.length > 0 && (
          <div className="plan">
            <b>📋 Rencana</b>
            {agent.plan.map((s, i) => (
              <div key={i} className={'step' + (s.done ? ' done' : '')}>
                {s.done ? '☑' : '☐'} {s.title}
              </div>
            ))}
          </div>
        )}
        {agent.log.length === 0 && (
          <p className="muted pad">Beri tugas, misalnya: “Buat kalkulator di index.html”. Ketik /help untuk perintah slash.</p>
        )}
        {agent.log.map((l, i) => {
          const ind = { marginLeft: (l.depth || 0) * 14 };
          if (l.type === 'user') return <div key={i} className="bubble user"><RichText text={l.text} /></div>;
          if (l.type === 'text') return <div key={i} className="bubble bot" style={ind}><RichText text={l.text} /></div>;
          if (l.type === 'error') return <div key={i} className="bubble err">⚠ {l.text}</div>;
          if (l.type === 'info') return <div key={i} className="info" style={ind}>{l.text}</div>;
          return (
            <details key={i} className={'tool' + (l.ok ? '' : ' bad')} style={ind}>
              <summary>
                🔧 {l.name}
                {l.args?.path ? ' · ' + l.args.path : l.args?.command ? ' · ' + l.args.command : l.args?.name ? ' · ' + l.args.name : ''}
                {l.decision && l.decision !== 'allow' && <em className="dec"> [{l.decision}]</em>}
              </summary>
              <pre>{l.result}</pre>
              {['create_file', 'edit_file'].includes(l.name) && l.ok && (
                <button className="btn" onClick={() => openFile(l.args.path)}>Buka di editor</button>
              )}
            </details>
          );
        })}
        {busy && !req && <div className="info">⏳ Agen sedang bekerja…</div>}
        {req && <Interaction key={req.kind + (req.tool || req.question || '')} req={req} onAnswer={(v) => answer(agent.id, v)} alwaysAllow={alwaysAllow} />}
        <div ref={end} />
      </div>
      <div className="slashrow">
        {SLASH.map((s) => (
          <button key={s} className="chipbtn" onClick={() => setText(s)}>{s.trim()}</button>
        ))}
      </div>
      <div className="composer">
        <textarea rows={2} value={text} onChange={(e) => setText(e.target.value)} placeholder="Beri tugas ke agen…" />
        {busy ? (
          <button className="btn danger" onClick={() => stop(agent.id)}>■</button>
        ) : (
          <button className="btn primary" onClick={submit}>Kirim</button>
        )}
      </div>
    </div>
  );
}

export default function Agents(props) {
  const agent = props.agents.find((a) => a.id === props.current);
  if (agent) return <Detail key={agent.id} agent={agent} {...props} back={() => props.setCurrent(null)} />;
  return <List {...props} />;
}
