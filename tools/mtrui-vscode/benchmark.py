#!/usr/bin/env python3
"""Run the headless UI benchmarks against the current sources."""
import argparse
import json
from pathlib import Path
import shutil
import subprocess
import tempfile


ROOT = Path(__file__).resolve().parents[2]
FIXTURES = Path(__file__).resolve().parent / 'test-fixtures'


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--jar', type=Path, required=True)
    parser.add_argument('--ver3000-pack', type=Path, help='Original or migrated ZIP containing VER3000 fonts')
    parser.add_argument('--java', default='java')
    parser.add_argument('--rounds', type=int, default=10)
    args = parser.parse_args()
    snapshot = json.loads((FIXTURES / 'demo.json').read_text())
    with tempfile.TemporaryDirectory(prefix='mtrui-bench-') as temporary:
        directory = Path(temporary)
        assets = directory / 'assets'
        shutil.copytree(ROOT / 'docs/examples/vehicle-lcd/assets', assets)
        shutil.copytree(FIXTURES / 'assets', assets, dirs_exist_ok=True)
        cases = [('sp1900', 'vastsea_lcd:ui/door.mtrui', 1200, 300, 1000),
                 ('dynamic', 'vastsea_p2:ui/animated.mtrui', 2726, 240, 34)]
        fallback = [str(ROOT / 'mtr/fabric/src/main/resources/assets')]
        if args.ver3000_pack:
            shutil.copytree(ROOT / 'docs/examples/ver3000-lcd/ui', assets / 'vastsea_ver3000/ui')
            fallback.append(str(args.ver3000_pack.resolve()))
            cases.insert(0, ('ver3000', 'vastsea_ver3000:ui/screen.mtrui', 2726, 240, 1000))
        results = {}
        for label, entry, width, height, step in cases:
            request = dict(action='benchmark', assets=str(assets), fallbackAssets=fallback,
                           entry=entry, width=width, height=height, snapshot=snapshot,
                           rounds=args.rounds, frames=60, stepMillis=step)
            request_file = directory / 'request.json'
            request_file.write_text(json.dumps(request))
            result = subprocess.run([args.java, '-Djava.awt.headless=true', '-cp', str(args.jar.resolve()),
                                     'org.mtr.mod.ui.UiTool', str(request_file)],
                                    text=True, capture_output=True, check=False)
            if result.returncode:
                raise SystemExit(f'{label}: {result.stdout}\n{result.stderr}')
            results[label] = json.loads(result.stdout)['benchmark']
        print(json.dumps(results, indent=2, ensure_ascii=False))


if __name__ == '__main__':
    main()
