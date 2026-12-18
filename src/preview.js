import { fs, norm } from './fs.js';

const dirOf = (p) => {
  const i = norm(p).lastIndexOf('/');
  return i < 0 ? '' : norm(p).slice(0, i);
};
const rel = (base, href) => norm(href.startsWith('/') ? href : (base ? base + '/' : '') + href);

// Menyatukan CSS/JS lokal ke dalam HTML supaya bisa dipratinjau di iframe.
export function buildPreview(path) {
  const html = fs.read(path);
  if (html == null) return '<p>File tidak ditemukan</p>';
  const base = dirOf(path);
  return html
    .replace(/<link[^>]*>/gi, (tag) => {
      const m = tag.match(/href=["']([^"']+)["']/i);
      if (!m || !/stylesheet/i.test(tag)) return tag;
      const css = fs.read(rel(base, m[1]));
      return css != null ? `<style>${css}</style>` : tag;
    })
    .replace(/<script([^>]*?)src=["']([^"']+)["']([^>]*)>\s*<\/script>/gi, (tag, a, src, b) => {
      const js = fs.read(rel(base, src));
      return js != null ? `<script${a}${b}>${js.replace(/<\/script/gi, '<\\/script')}</script>` : tag;
    });
}
