"""Build Yuru Client with Python 3.10+ and Java 17+."""
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path
import hashlib
import json
import os
import shutil
import subprocess
import time
import urllib.request
import zipfile

os.chdir(Path(__file__).resolve().parent)
deps = Path("deps")
deps.mkdir(exist_ok=True)
lock = json.loads(Path("dependencies.json").read_text())
meta = json.loads(Path("res/fabric.mod.json").read_text())
bundle = Path("res") / meta["jars"][0]["file"]


def download(pair):
    name, spec = pair
    path = bundle if name == "baritone" else deps / (name + ".jar")
    path.parent.mkdir(exist_ok=True, parents=True)
    if path.exists() and hashlib.sha256(path.read_bytes()).hexdigest() == spec["sha256"]:
        return
    for attempt in range(3):
        try:
            with urllib.request.urlopen(spec["url"], timeout=120) as response:
                data = response.read()
            if hashlib.sha256(data).hexdigest() != spec["sha256"]:
                raise ValueError("SHA-256 mismatch: " + name)
            path.write_bytes(data)
            return
        except OSError:
            if attempt == 2:
                raise
            time.sleep(2 ** attempt)


def java(tool, *args):
    subprocess.run(["java", "-Xmx1500m", "-jar", deps / (tool + ".jar"), *args], check=True)


def remap(src, dst, mapping, before, after, *cp):
    dst.unlink(missing_ok=True)
    java("tiny", src, dst, deps / (mapping + ".tiny"), before, after, *cp)


wire = Path("bedrock/target/wire.jar")
subprocess.run(["mvn", "-B", "-q", "-f", "bedrock/pom.xml", "clean", "package"], check=True)
auth = Path("auth/target/auth-libs.jar")
subprocess.run([shutil.which("mvn") or "mvn", "-B", "-q", "-f", "auth/pom.xml", "clean", "package"], check=True)
with ThreadPoolExecutor(6) as pool:
    list(pool.map(download, lock.items()))
for name in ("inter", "yarn"):
    with zipfile.ZipFile(deps / (name + ".jar")) as z:
        (deps / (name + ".tiny")).write_bytes(z.read("mappings/mappings.tiny"))

remap(deps / "client.jar", deps / "mid.jar", "inter", "official", "intermediary")
remap(deps / "mid.jar", deps / "named.jar", "yarn", "intermediary", "named")
classes = Path("build/classes")
if classes.exists():
    shutil.rmtree(classes)
classes.mkdir(parents=True)
exclude = {"client", "inter", "yarn", "ecj", "tiny", "baritone"}
# Compile typed schematic calls against Yarn names. Package the untouched Fabric jar.
api = deps / "baritone-named.jar"
remap(bundle, api, "yarn", "intermediary", "named", deps / "mid.jar")
cp = [auth, api, deps / "named.jar"] + [deps / (n + ".jar") for n in lock if n not in exclude]
java("ecj", "-17", "-proc:none", "-warn:-resource", "-encoding", "UTF-8",
     "-classpath", os.pathsep.join(map(str, cp)), "-d", classes, *sorted(Path("src").glob("*.java")))
def loot_items(node):
    if isinstance(node, list):
        for child in node:
            yield from loot_items(child)
    elif isinstance(node, dict):
        if node.get("type") == "minecraft:item":
            yield node["name"]
        for child in node.values():
            yield from loot_items(child)

prefix = "data/minecraft/loot_tables/blocks/"
with zipfile.ZipFile(deps / "client.jar") as client:
    drops = {p[len(prefix):-5]: sorted(set(loot_items(json.loads(client.read(p)))))
             for p in client.namelist() if p.startswith(prefix) and p.endswith(".json")}
assert "minecraft:diamond" in drops["diamond_ore"] and "minecraft:oak_log" in drops["oak_log"]
with zipfile.ZipFile("build/dev.jar", "w") as z:
    z.writestr("assets/yuru/drops.json", json.dumps(drops), compress_type=zipfile.ZIP_DEFLATED)
    z.write(wire, "assets/yuru/bedrock.bin")
    with zipfile.ZipFile(auth) as libs:
        for member in libs.namelist():
            if member.endswith("/") or member == "META-INF/MANIFEST.MF":
                continue
            if member.startswith("META-INF/") or member.startswith("yuru/internal/"):
                z.writestr(member, libs.read(member), compress_type=zipfile.ZIP_DEFLATED)
    for root in (classes, Path("res")):
        for file in sorted(root.rglob("*")):
            if file.is_file() and (file.suffix != ".jar" or file == bundle):
                z.write(file, file.relative_to(root))

release = Path(f"Yuru-{meta['version']}-{meta['depends']['minecraft']}.jar")
remap("build/dev.jar", release, "yarn", "named", "intermediary", deps / "named.jar")
print(release)

subprocess.run(["java", "-cp", release, "auth/Check.java"], check=True)
