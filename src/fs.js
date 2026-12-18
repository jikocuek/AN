// Workspace virtual: file disimpan di localStorage perangkat.
import { useSyncExternalStore } from 'react';

const KEY = 'orbit.fs.v1';
const listeners = new Set();
let version = 0;
let timer = null;

function seed() {
  return {
    files: {
      'README.md':
        '# Selamat datang di Orbit Code\n\nIni workspace Anda. Buka tab **Agen**, lalu minta agen membuat sesuatu, misalnya:\n\n> Buat halaman todo list di index.html dengan style.css dan app.js\n\nSemua file tersimpan di perangkat ini.\n',
      'index.html':
        '<!doctype html>\n<html>\n<head>\n  <meta name="viewport" content="width=device-width, initial-scale=1">\n  <link rel="stylesheet" href="style.css">\n</head>\n<body>\n  <h1>Halo Orbit</h1>\n  <button id="btn">Klik saya</button>\n  <script src="app.js"></script>\n</body>\n</html>\n',
      'style.css': 'body { font-family: sans-serif; padding: 24px; }\nbutton { padding: 10px 16px; }\n',
      'app.js': "document.getElementById('btn').onclick = () => alert('Halo dari Orbit Code!');\n",
      '.skills/code-review/SKILL.md':
        '---\nname: code-review\ndescription: Panduan meninjau kode sebelum menyatakan tugas selesai\n---\n\nSaat meninjau kode:\n1. Baca file yang diubah dengan view_file.\n2. Periksa bug, kasus tepi, dan kerapian.\n3. Laporkan temuan dengan nama file dan nomor baris.\n',
    },
    dirs: [],
  };
}

function load() {
  try {
    const s = JSON.parse(localStorage.getItem(KEY));
    if (s && s.files) return { files: s.files, dirs: s.dirs || [] };
  } catch {}
  return seed();
}

let state = load();

function persist() {
  clearTimeout(timer);
  timer = setTimeout(() => {
    try {
      localStorage.setItem(KEY, JSON.stringify(state));
    } catch {}
  }, 400);
}

function emit() {
  version++;
  listeners.forEach((l) => l());
}

export function norm(p) {
  const out = [];
  for (const s of String(p || '').split('/')) {
    if (!s || s === '.') continue;
    if (s === '..') {
      out.pop();
      continue;
    }
    out.push(s);
  }
  return out.join('/');
}

const isFile = (p) => norm(p) in state.files;
const isDir = (p) => {
  p = norm(p);
  if (p === '') return true;
  return state.dirs.includes(p) || Object.keys(state.files).some((f) => f.startsWith(p + '/'));
};

export const fs = {
  read: (p) => state.files[norm(p)],
  isFile,
  isDir,
  exists: (p) => isFile(p) || isDir(p),
  list: () => Object.keys(state.files).sort(),
  dirs: () => [...state.dirs],
  write(p, content, silent = false) {
    p = norm(p);
    if (!p) throw new Error('Path kosong');
    if (isDir(p)) throw new Error(p + ' adalah folder');
    state.files[p] = String(content ?? '');
    persist();
    if (!silent) emit();
  },
  mkdir(p) {
    p = norm(p);
    if (!p) return;
    if (isFile(p)) throw new Error(p + ' sudah ada sebagai file');
    if (!state.dirs.includes(p)) state.dirs.push(p);
    persist();
    emit();
  },
  remove(p) {
    p = norm(p);
    if (!p) throw new Error('Tidak bisa menghapus root');
    if (isFile(p)) delete state.files[p];
    else if (isDir(p)) {
      Object.keys(state.files).forEach((f) => f.startsWith(p + '/') && delete state.files[f]);
      state.dirs = state.dirs.filter((d) => d !== p && !d.startsWith(p + '/'));
    } else throw new Error(p + ' tidak ditemukan');
    persist();
    emit();
  },
  rename(a, b) {
    a = norm(a);
    b = norm(b);
    if (!b) throw new Error('Nama tujuan kosong');
    if (!fs.exists(a)) throw new Error(a + ' tidak ditemukan');
    if (fs.exists(b)) throw new Error(b + ' sudah ada');
    if (isFile(a)) {
      state.files[b] = state.files[a];
      delete state.files[a];
    } else {
      Object.keys(state.files).forEach((f) => {
        if (f.startsWith(a + '/')) {
          state.files[b + f.slice(a.length)] = state.files[f];
          delete state.files[f];
        }
      });
      state.dirs = state.dirs.map((d) => (d === a || d.startsWith(a + '/') ? b + d.slice(a.length) : d));
      if (!state.dirs.includes(b)) state.dirs.push(b);
    }
    persist();
    emit();
  },
  reset() {
    state = seed();
    persist();
    emit();
  },
};

const subscribe = (l) => {
  listeners.add(l);
  return () => listeners.delete(l);
};

export function useFS() {
  return useSyncExternalStore(subscribe, () => version);
}
