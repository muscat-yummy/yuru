"""Build the separate integrated-server test mod after build.py."""
from pathlib import Path
import json
import os
import shutil
import subprocess
import zipfile

os.chdir(Path(__file__).resolve().parent.parent)
out = Path("build/impact-test")
if out.exists():
    shutil.rmtree(out)
out.mkdir(parents=True)
lock = json.loads(Path("dependencies.json").read_text())
cp = [Path("build/classes"), Path("deps/named.jar")]
cp.extend(Path(f"deps/{name}.jar") for name in lock
          if name not in {"tiny", "yarn", "client", "baritone", "inter", "ecj"})
subprocess.run(["java", "-jar", "deps/ecj.jar", "-17", "-proc:none", "-encoding", "UTF-8",
                "-classpath", os.pathsep.join(map(str, cp)), "-d", out,
                "qa/Driver.java", "qa/Trial.java"], check=True)
with zipfile.ZipFile("build/impact-dev.jar", "w") as z:
    for f in sorted(out.rglob("*.class")):
        z.write(f, f.relative_to(out))
    for name in ["fabric.mod.json", "trial.json"]:
        z.write(Path("qa") / name, name)
target = Path("build/impact-test-only.jar")
target.unlink(missing_ok=True)
subprocess.run(["java", "-jar", "deps/tiny.jar", "build/impact-dev.jar", target,
                "deps/yarn.tiny", "named", "intermediary", "deps/named.jar"], check=True)
print(target)
