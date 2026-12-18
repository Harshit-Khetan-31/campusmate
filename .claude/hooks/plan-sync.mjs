// Stop hook: if code changed after plan/PROGRESS.md was last updated, ask Claude to update the plan. Never crashes.
import { statSync, existsSync } from 'node:fs';
import { execSync } from 'node:child_process';
import { join } from 'node:path';
let input = '';
process.stdin.on('data', (d) => (input += d));
process.stdin.on('end', () => {
  try {
    const data = JSON.parse(input || '{}');
    if (data.stop_hook_active) process.exit(0);
    const root = process.env.CLAUDE_PROJECT_DIR || process.cwd();
    const progress = join(root, 'plan/PROGRESS.md');
    if (!existsSync(progress)) process.exit(0);
    const pTime = statSync(progress).mtimeMs;
    const changed = execSync('git status --porcelain', { cwd: root, encoding: 'utf8', stdio: ['ignore', 'pipe', 'ignore'] })
      .split('\n').map((l) => l.slice(3).trim().replace(/^"|"$/g, '')).filter(Boolean)
      .filter((f) => !f.startsWith('plan/') && !f.startsWith('docs/'));
    const newer = changed.some((f) => { try { return statSync(join(root, f)).mtimeMs > pTime; } catch { return false; } });
    if (newer) {
      process.stderr.write('Code changed since plan/PROGRESS.md was updated. Update plan/PROGRESS.md (done, next, problems) and tick plan/TASKS.md before stopping.');
      process.exit(2);
    }
  } catch { /* never crash */ }
  process.exit(0);
});
