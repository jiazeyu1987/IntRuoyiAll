"""Build the embedded GoView from its pinned upstream checkout and local patch."""
import os
from pathlib import Path
import shutil
import subprocess

ROOT = Path(__file__).resolve().parents[2]
SRC = ROOT / ".runtime/goview-src"
PATCH = Path(__file__).with_name("int-qms.patch").resolve()
COMMIT = "45503b034492b5a1be1ea52bd4a6562daff9afa8"
GIT = ["git", "-c", "http.proxy=http://127.0.0.1:7890"]

def git_value(folder, *args):
    return subprocess.check_output([*GIT, *args], cwd=folder, text=True).strip()

if git_value(ROOT, "branch", "--show-current") != "int_qms" or Path(git_value(ROOT, "rev-parse", "--show-toplevel")) != ROOT:
    raise SystemExit("Run only in the int_qms worktree")
if not SRC.exists():
    SRC.mkdir(parents=True)
    subprocess.run([*GIT, "init"], cwd=SRC, check=True)
    subprocess.run([*GIT, "fetch", "--depth=1", "https://github.com/yudaocode/yudao-ui-go-view.git", COMMIT], cwd=SRC, check=True)
    subprocess.run([*GIT, "checkout", "--detach", COMMIT], cwd=SRC, check=True)
if git_value(SRC, "rev-parse", "HEAD") != COMMIT:
    raise SystemExit("GoView source revision mismatch")
if not git_value(SRC, "status", "--short"):
    subprocess.run([*GIT, "apply", PATCH], cwd=SRC, check=True)
else:
    subprocess.run([*GIT, "apply", "--reverse", "--check", PATCH], cwd=SRC, check=True)
env = dict(os.environ, CI="true", HUSKY="0", VITE_PRO_PATH="/", NODE_OPTIONS="--max-old-space-size=8192")
subprocess.run([shutil.which("pnpm"), "dlx", "pnpm@8.15.9", "install", "--frozen-lockfile", "--ignore-scripts"], cwd=SRC, env=env, check=True)
esbuild = SRC / "node_modules/.pnpm/esbuild@0.11.3/node_modules/esbuild"
subprocess.run(["node", "install.js"], cwd=esbuild, env=env, check=True)
subprocess.run(["node", "node_modules/vite/bin/vite.js", "build"], cwd=SRC, env=env, check=True)
shutil.copy2(SRC / "LICENSE", SRC / "dist/LICENSE")
shutil.copytree(SRC / "dist", ROOT / "IntRuoyiFronted/public/goview", dirs_exist_ok=True)
