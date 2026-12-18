// Port sederhana dari sistem policy Antigravity SDK.
// Urutan prioritas (tinggi ke rendah): spesifik deny > ask > allow, lalu prefix "server/*", lalu global "*".
const ORDER = { deny: 0, ask: 1, allow: 2 };

export function decide(policy, toolName) {
  let best = null;
  for (const [pattern, action] of Object.entries(policy || {})) {
    if (!(action in ORDER)) continue;
    let level = -1;
    if (pattern === toolName) level = 0;
    else if (pattern.endsWith('/*') && toolName.startsWith(pattern.slice(0, -1))) level = 1;
    else if (pattern === '*') level = 2;
    if (level < 0) continue;
    const score = level * 3 + ORDER[action];
    if (best === null || score < best.score) best = { score, action };
  }
  return best ? best.action : 'allow';
}
