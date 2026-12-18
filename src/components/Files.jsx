import { useState } from 'react';
import { fs, useFS } from '../fs.js';

function buildTree(files, dirs) {
  const root = { children: {} };
  const add = (p, isFile) => {
    let n = root;
    const parts = p.split('/');
    parts.forEach((s, i) => {
      n.children[s] ??= { name: s, path: parts.slice(0, i + 1).join('/'), children: {}, file: false };
      n = n.children[s];
      if (i === parts.length - 1) n.file = isFile;
    });
  };
  dirs.forEach((d) => add(d, false));
  files.forEach((f) => add(f, true));
  return root;
}

export default function Files({ openFile }) {
  useFS();
  const [closed, setClosed] = useState(() => new Set());
  const [menu, setMenu] = useState(null);
  const tree = buildTree(fs.list(), fs.dirs());

  const guard = (fn) => {
    try {
      fn();
    } catch (e) {
      alert(e.message);
    }
  };

  const newFile = (dir) => {
    const name = prompt('Nama file baru' + (dir ? ' di ' + dir : ''), 'baru.js');
    if (!name) return;
    guard(() => {
      const p = (dir ? dir + '/' : '') + name;
      if (!fs.isFile(p)) fs.write(p, '');
      openFile(p.replace(/\/+/g, '/'));
    });
  };
  const newFolder = (dir) => {
    const name = prompt('Nama folder baru', 'folder');
    if (name) guard(() => fs.mkdir((dir ? dir + '/' : '') + name));
  };
  const rename = (p) => {
    const to = prompt('Ganti nama / pindahkan ke', p);
    if (to && to !== p) guard(() => fs.rename(p, to));
  };
  const del = (p) => {
    if (confirm('Hapus ' + p + '?')) guard(() => fs.remove(p));
  };

  const rows = [];
  const walk = (node, depth) => {
    const kids = Object.values(node.children).sort((a, b) =>
      a.file === b.file ? a.name.localeCompare(b.name) : a.file ? 1 : -1
    );
    kids.forEach((k) => {
      rows.push(
        <div key={k.path} className="frow" style={{ paddingLeft: 12 + depth * 16 }}>
          <div
            className="fname"
            onClick={() => {
              if (k.file) openFile(k.path);
              else
                setClosed((s) => {
                  const n = new Set(s);
                  n.has(k.path) ? n.delete(k.path) : n.add(k.path);
                  return n;
                });
            }}
          >
            <span>{k.file ? '📄' : closed.has(k.path) ? '📁' : '📂'}</span> {k.name}
          </div>
          <button className="dots" onClick={() => setMenu(menu === k.path ? null : k.path)}>
            ⋯
          </button>
          {menu === k.path && (
            <div className="rowmenu">
              {!k.file && <button onClick={() => { setMenu(null); newFile(k.path); }}>+ File</button>}
              {!k.file && <button onClick={() => { setMenu(null); newFolder(k.path); }}>+ Folder</button>}
              <button onClick={() => { setMenu(null); rename(k.path); }}>Ganti nama</button>
              <button className="danger" onClick={() => { setMenu(null); del(k.path); }}>Hapus</button>
            </div>
          )}
        </div>
      );
      if (!k.file && !closed.has(k.path)) walk(k, depth + 1);
    });
  };
  walk(tree, 0);

  return (
    <div className="files">
      <div className="toolbar">
        <b>Workspace</b>
        <div className="spacer" />
        <button className="btn" onClick={() => newFile('')}>+ File</button>
        <button className="btn" onClick={() => newFolder('')}>+ Folder</button>
      </div>
      <div className="scroll">{rows.length ? rows : <p className="muted pad">Workspace kosong.</p>}</div>
    </div>
  );
}
