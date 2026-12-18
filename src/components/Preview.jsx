import { useEffect, useState } from 'react';
import { buildPreview } from '../preview.js';
import { runCommand } from '../terminal.js';

export default function Preview({ path, onClose }) {
  const isRun = path.startsWith('__run__:');
  const file = isRun ? path.slice(8) : path;
  const [out, setOut] = useState('Menjalankan…');

  useEffect(() => {
    if (isRun) runCommand('node ' + JSON.stringify(file), '').then((r) => setOut(r.out));
  }, [isRun, file]);

  return (
    <div className="modal">
      <div className="modal-head">
        <b>{isRun ? 'Output · ' : 'Pratinjau · '}{file}</b>
        <button className="btn" onClick={onClose}>
          Tutup
        </button>
      </div>
      {isRun ? (
        <pre className="runout">{out}</pre>
      ) : (
        <iframe title="preview" sandbox="allow-scripts allow-modals" srcDoc={buildPreview(file)} />
      )}
    </div>
  );
}
