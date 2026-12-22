"""The app's reader files must equal the local dxocr library (~/dxocr). Skips when the library folder is absent."""
import os, sys, subprocess
L = os.path.expanduser('~/dxocr/tools/sync_app.py'); A = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..', 'app', 'src', 'main', 'assets')
if not os.path.exists(L): print('dxocr_sync_suite SKIPPED'); sys.exit(0)
r = subprocess.run([sys.executable, L, 'check', A], capture_output=True, text=True); print(r.stdout.strip())
print('dxocr_sync_suite', 'FAIL' if r.returncode else 'ALL GREEN'); sys.exit(r.returncode)
