// PostToolUse on Edit|Write: block secrets and overclaiming words in edited files. Never crashes.
import { readFileSync, existsSync } from 'node:fs';
let input = '';
process.stdin.on('data', (d) => (input += d));
process.stdin.on('end', () => {
  try {
    const data = JSON.parse(input || '{}');
    const file = data?.tool_input?.file_path || '';
    const norm = file.replace(/\\/g, '/');
    if (!file || /\/(docs|\.claude)\//.test(norm) || !existsSync(file)) process.exit(0);
    const text = readFileSync(file, 'utf8');
    const rules = [
      [/-----BEGIN [A-Z ]*PRIVATE KEY-----/, 'a private key'],
      [/\bgsk_[A-Za-z0-9]{20,}/, 'a Groq API key'],
      [/\bsk-[A-Za-z0-9_-]{20,}/, 'an API key'],
      [/postgres(ql)?:\/\/[^\s:]+:[^\s@]+@/i, 'a database URL with a password'],
      [/\b(unbreakable|military-grade|100% secure|100% accurate|guaranteed accurate)\b/i, 'an overclaiming phrase']
    ];
    for (const [re, what] of rules) {
      if (re.test(text)) {
        process.stderr.write(`guard: ${file} contains ${what}. Move secrets to secrets/.env (or env vars) and use honest wording.`);
        process.exit(2);
      }
    }
  } catch { /* never crash */ }
  process.exit(0);
});
