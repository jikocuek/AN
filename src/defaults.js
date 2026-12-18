// Konfigurasi bawaan, mengikuti konsep Antigravity SDK (BuiltinTools, policy, budget, compaction, subagents).
export const TOOL_NAMES = [
  'list_directory',
  'search_directory',
  'find_file',
  'view_file',
  'create_file',
  'edit_file',
  'run_command',
  'ask_question',
  'invoke_subagent',
  'search_web',
  'read_url_content',
  'update_plan',
  'finish',
];

export const READ_ONLY_TOOLS = ['list_directory', 'search_directory', 'find_file', 'view_file', 'search_web', 'read_url_content'];
export const WRITE_TOOLS = ['create_file', 'edit_file', 'run_command'];

// Seperti SDK: semua tool diizinkan, kecuali run_command yang harus dikonfirmasi.
export const DEFAULT_POLICY = { '*': 'allow', run_command: 'ask' };

export const DEFAULT_SUBAGENTS = [
  {
    name: 'researcher',
    description: 'Menjelajahi workspace dan web lalu melaporkan temuan. Tidak mengubah file.',
    instructions: 'Kamu peneliti. Jangan mengubah file. Kumpulkan fakta, lalu panggil finish dengan laporan ringkas.',
    tools: [...READ_ONLY_TOOLS, 'finish'],
  },
  {
    name: 'code_reviewer',
    description: 'Meninjau kode dan melaporkan bug, risiko, dan saran. Tidak mengubah file.',
    instructions:
      'Kamu reviewer kode yang teliti. Baca file yang relevan dan laporkan masalah dengan nama file dan nomor baris, urut dari yang paling serius. Panggil finish dengan laporan.',
    tools: [...READ_ONLY_TOOLS, 'finish'],
  },
];

export const DEFAULT_SETTINGS = {
  apiKey: '',
  model: 'gemini-flash-latest',
  behavior: 'interactive', // 'interactive' | 'autonomous'
  policy: DEFAULT_POLICY,
  budget: { maxModelCalls: 0, maxToolCalls: 0, maxTotalTokens: 0 }, // 0 = tanpa batas
  compaction: 100000, // ambang token prompt, 0 = mati
  maxDepth: 2,
  systemInstructions: '',
  subagents: DEFAULT_SUBAGENTS,
};

export const newUsage = () => ({ modelCalls: 0, toolCalls: 0, promptTokens: 0, outputTokens: 0, totalTokens: 0, lastPrompt: 0 });

export function mergeSettings(saved) {
  const s = saved || {};
  return {
    ...DEFAULT_SETTINGS,
    ...s,
    policy: { ...DEFAULT_POLICY, ...(s.policy || {}) },
    budget: { ...DEFAULT_SETTINGS.budget, ...(s.budget || {}) },
    subagents: Array.isArray(s.subagents) ? s.subagents : DEFAULT_SUBAGENTS,
  };
}
