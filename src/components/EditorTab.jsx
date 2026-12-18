import { useState } from 'react';
import { fs } from '../fs.js';
import CodeEditor from './CodeEditor.jsx';

export default function EditorTab({ files, active, setActive, close, preview, askAgent, goFiles }) {
  const [, force] = useState(0);

  if (!active) {
    return (
      <div className="empty">
        <div className="big">📝</div>
        <p>Belum ada file yang dibuka.</p>
        <button className="btn primary" onClick={goFiles}>
          Buka dari File
        </button>
      </div>
    );
  }

  const isHtml = /\.html?$/i.test(active);
  const isJs = /\.(m?js)$/i.test(active);

  return (
    <div className="editor-tab">
      <div className="filetabs">
        {files.map((f) => (
          <div key={f} className={'ftab' + (f === active ? ' on' : '')} onClick={() => setActive(f)}>
            <span>{f.split('/').pop()}</span>
            <b
              onClick={(e) => {
                e.stopPropagation();
                close(f);
              }}
            >
              ×
            </b>
          </div>
        ))}
      </div>
      <div className="toolbar">
        <span className="path">{active}</span>
        <div className="spacer" />
        {isHtml && (
          <button className="btn" onClick={() => preview(active)}>
            ▶ Pratinjau
          </button>
        )}
        {isJs && (
          <button className="btn" onClick={() => preview('__run__:' + active)}>
            ▶ Jalankan
          </button>
        )}
        <button className="btn" onClick={() => askAgent(active)}>
          ✨ Agen
        </button>
      </div>
      <CodeEditor
        key={active}
        path={active}
        value={fs.read(active) ?? ''}
        onChange={(c) => {
          fs.write(active, c, true);
          force((n) => n + 1);
        }}
      />
    </div>
  );
}
