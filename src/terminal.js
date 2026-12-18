// Terminal mini: perintah dasar di atas workspace virtual + menjalankan JavaScript.
import { fs, norm } from './fs.js';

const resolve = (cwd, p) => norm(p && p.startsWith('/') ? p : (cwd ? cwd + '/' : '') + (p || ''));

function tokenize(line) {
  const re = /"([^"]*)"|'([^']*)'|(\S+)/g;
  const out = [];
  let m;
  while ((m = re.exec(line))) out.push(m[1] ?? m[2] ?? m[3]);
  return out;
}

export function childrenOf(dir) {
  const prefix = dir ? dir + '/' : '';
  const names = new Map();
  for (const f of fs.list()) {
    if (!f.startsWith(prefix)) continue;
    const rest = f.slice(prefix.length);
    const i = rest.indexOf('/');
    if (i < 0) names.set(rest, false);
    else names.set(rest.slice(0, i), true);
  }
  for (const d of fs.dirs()) {
    if (!d.startsWith(prefix)) continue;
    const rest = d.slice(prefix.length);
    if (!rest) continue;
    names.set(rest.split('/')[0], true);
  }
  return [...names.entries()].sort((a, b) => (a[1] === b[1] ? a[0].localeCompare(b[0]) : a[1] ? -1 : 1));
}

function tree(dir, indent = '') {
  const lines = [];
  for (const [name, isDir] of childrenOf(dir)) {
    lines.push(indent + name + (isDir ? '/' : ''));
    if (isDir) lines.push(...tree(dir ? dir + '/' + name : name, indent + '  '));
  }
  return lines;
}

const safe = (x) => {
  try {
    return typeof x === 'string' ? x : JSON.stringify(x, null, 2) ?? String(x);
  } catch {
    return String(x);
  }
};

async function runJS(code) {
  const logs = [];
  const fmt = (a) => a.map(safe).join(' ');
  const con = {
    log: (...a) => logs.push(fmt(a)),
    info: (...a) => logs.push(fmt(a)),
    warn: (...a) => logs.push('[warn] ' + fmt(a)),
    error: (...a) => logs.push('[error] ' + fmt(a)),
  };
  try {
    const AsyncFn = Object.getPrototypeOf(async function () {}).constructor;
    const result = await new AsyncFn('console', code)(con);
    if (result !== undefined) logs.push('=> ' + safe(result));
  } catch (e) {
    logs.push('Error: ' + e.message);
  }
  return logs.join('\n') || '(tidak ada output)';
}

export const HELP = `Perintah: help, pwd, ls [dir], cd <dir>, cat <file>, tree, mkdir <dir>, touch <file>,
rm [-r] <path>, mv <a> <b>, cp <a> <b>, echo teks [> file], grep <kata> [path],
node <file.js> (jalankan JavaScript), preview <file.html>, clear`;

// Mengembalikan { out, cwd, clear?, preview? }
export async function runCommand(line, cwd = '') {
  line = line.trim();
  if (!line) return { out: '', cwd };
  const args = tokenize(line);
  const cmd = args.shift();
  try {
    switch (cmd) {
      case 'help':
        return { out: HELP, cwd };
      case 'clear':
        return { out: '', cwd, clear: true };
      case 'pwd':
        return { out: '/' + cwd, cwd };
      case 'ls': {
        const d = resolve(cwd, args[0]);
        if (!fs.isDir(d)) throw new Error(args[0] + ': bukan folder');
        return { out: childrenOf(d).map(([n, dir]) => n + (dir ? '/' : '')).join('\n') || '(kosong)', cwd };
      }
      case 'tree':
        return { out: tree(resolve(cwd, args[0])).join('\n') || '(kosong)', cwd };
      case 'cd': {
        const d = resolve(cwd, args[0] || '/');
        if (!fs.isDir(d)) throw new Error(args[0] + ': folder tidak ada');
        return { out: '', cwd: d };
      }
      case 'cat': {
        if (!args.length) throw new Error('pakai: cat <file>');
        return { out: args.map((a) => {
          const c = fs.read(resolve(cwd, a));
          if (c == null) throw new Error(a + ': file tidak ada');
          return c;
        }).join('\n'), cwd };
      }
      case 'mkdir':
        args.filter((a) => !a.startsWith('-')).forEach((a) => fs.mkdir(resolve(cwd, a)));
        return { out: '', cwd };
      case 'touch':
        args.forEach((a) => {
          const p = resolve(cwd, a);
          if (!fs.isFile(p)) fs.write(p, '');
        });
        return { out: '', cwd };
      case 'rm':
        args.filter((a) => !a.startsWith('-')).forEach((a) => fs.remove(resolve(cwd, a)));
        return { out: '', cwd };
      case 'mv':
        fs.rename(resolve(cwd, args[0]), resolve(cwd, args[1]));
        return { out: '', cwd };
      case 'cp': {
        const c = fs.read(resolve(cwd, args[0]));
        if (c == null) throw new Error(args[0] + ': file tidak ada');
        fs.write(resolve(cwd, args[1]), c);
        return { out: '', cwd };
      }
      case 'echo': {
        const i = args.findIndex((a) => a === '>' || a === '>>');
        if (i < 0) return { out: args.join(' '), cwd };
        const text = args.slice(0, i).join(' ');
        const target = resolve(cwd, args[i + 1]);
        const prev = args[i] === '>>' ? fs.read(target) ?? '' : '';
        fs.write(target, prev + text + '\n');
        return { out: '', cwd };
      }
      case 'grep': {
        const [pat, path] = args;
        if (!pat) throw new Error('pakai: grep <kata> [path]');
        const base = resolve(cwd, path);
        const hits = [];
        for (const f of fs.list()) {
          if (base && f !== base && !f.startsWith(base + '/')) continue;
          fs.read(f).split('\n').forEach((l, n) => l.includes(pat) && hits.push(`${f}:${n + 1}: ${l}`));
        }
        return { out: hits.join('\n') || '(tidak ada hasil)', cwd };
      }
      case 'node':
      case 'run': {
        const p = resolve(cwd, args[0]);
        const code = fs.read(p);
        if (code == null) throw new Error(args[0] + ': file tidak ada');
        return { out: await runJS(code), cwd };
      }
      case 'preview': {
        const p = resolve(cwd, args[0]);
        if (!fs.isFile(p)) throw new Error(args[0] + ': file tidak ada');
        return { out: 'Membuka pratinjau ' + p, cwd, preview: p };
      }
      default:
        return { out: `${cmd}: perintah tidak dikenal. Ketik help.`, cwd };
    }
  } catch (e) {
    return { out: 'Error: ' + e.message, cwd };
  }
}
