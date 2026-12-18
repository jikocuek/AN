import { useEffect, useRef, useState } from 'react';
import { runCommand, HELP } from '../terminal.js';

export default function Terminal({ preview }) {
  const [lines, setLines] = useState([{ t: 'out', s: 'Orbit Terminal. ' + HELP }]);
  const [cwd, setCwd] = useState('');
  const [input, setInput] = useState('');
  const hist = useRef([]);
  const hi = useRef(-1);
  const end = useRef(null);

  useEffect(() => {
    end.current?.scrollIntoView();
  }, [lines]);

  const submit = async (e) => {
    e.preventDefault();
    const line = input;
    setInput('');
    if (!line.trim()) return;
    hist.current.unshift(line);
    hi.current = -1;
    const prompt = '/' + cwd + ' $ ' + line;
    const r = await runCommand(line, cwd);
    setCwd(r.cwd);
    if (r.clear) return setLines([]);
    setLines((l) => [...l, { t: 'in', s: prompt }, ...(r.out ? [{ t: 'out', s: r.out }] : [])]);
    if (r.preview) preview(r.preview);
  };

  const recall = (d) => {
    const n = Math.min(Math.max(hi.current + d, -1), hist.current.length - 1);
    hi.current = n;
    setInput(n < 0 ? '' : hist.current[n]);
  };

  return (
    <div className="terminal">
      <div className="scroll term-out">
        {lines.map((l, i) => (
          <pre key={i} className={l.t}>{l.s}</pre>
        ))}
        <div ref={end} />
      </div>
      <form className="term-in" onSubmit={submit}>
        <span className="ps">/{cwd} $</span>
        <input
          value={input}
          onChange={(e) => setInput(e.target.value)}
          autoCapitalize="off"
          autoCorrect="off"
          spellCheck="false"
          placeholder="ketik perintah…"
        />
        <button type="button" className="btn" onClick={() => recall(1)}>↑</button>
        <button type="button" className="btn" onClick={() => recall(-1)}>↓</button>
      </form>
    </div>
  );
}
