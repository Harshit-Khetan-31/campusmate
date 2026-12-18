// SessionStart: print progress, lessons, branch, recent commits, status (<9000 chars). Never crashes.
import { readFileSync, existsSync } from 'node:fs';
import { execSync } from 'node:child_process';
import { join } from 'node:path';
try {
  const root = process.env.CLAUDE_PROJECT_DIR || process.cwd();
  const read = (p) => { const f = join(root, p); return existsSync(f) ? readFileSync(f, 'utf8') : '(missing)'; };
  const sh = (c) => { try { return execSync(c, { cwd: root, encoding: 'utf8', stdio: ['ignore', 'pipe', 'ignore'] }).trim(); } catch { return '(git unavailable)'; } };
  let out = '## plan/PROGRESS.md\n' + read('plan/PROGRESS.md') +
    '\n\n## plan/LESSONS.md\n' + read('plan/LESSONS.md') +
    '\n\n## git\nbranch: ' + sh('git rev-parse --abbrev-ref HEAD') +
    '\n' + sh('git log --oneline -5') + '\n\nstatus:\n' + sh('git status --short');
  if (out.length > 9000) out = out.slice(0, 8900) + '\n…(truncated)';
  process.stdout.write(out);
} catch { /* never block a session */ }
process.exit(0);
