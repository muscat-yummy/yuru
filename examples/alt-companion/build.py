"""python build.py path/to/Yuru-0.6.3-1.20.4.jar"""
import json
from pathlib import Path
import subprocess
import sys
import tempfile
import zipfile

root = Path(__file__).resolve().parent
host = Path(sys.argv[1]).resolve()
meta = json.loads((root / "fabric.mod.json").read_text(encoding="utf-8"))
out = root / (meta["id"] + "-" + meta["version"] + ".jar")
with tempfile.TemporaryDirectory() as tmp:
    subprocess.run(["javac", "--release", "17", "-encoding", "UTF-8", "-proc:none",
                    "-cp", str(host), "-d", tmp, *map(str, root.glob("*.java"))], check=True)
    with zipfile.ZipFile(out, "w", zipfile.ZIP_DEFLATED) as jar:
        jar.write(root / "fabric.mod.json", "fabric.mod.json")
        for file in Path(tmp).rglob("*.class"):
            jar.write(file, file.relative_to(tmp))
print(out)
