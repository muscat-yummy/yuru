"""Verify the actual release in an isolated Fabric client before opening a window."""
from pathlib import Path
import hashlib
import json
import os
import shutil
import subprocess
import tempfile
import urllib.request
import zipfile

deps = Path("deps").resolve()
lock = json.loads(Path("dependencies.json").read_text())
version = json.loads(Path("res/fabric.mod.json").read_text())["version"]
with tempfile.TemporaryDirectory() as tmp:
    root = Path(tmp)
    mods = root / "mods"
    mods.mkdir()
    shutil.copy(f"Yuru-{version}-1.20.4.jar", mods)
    loader = root / "fabric-loader.jar"
    url = "https://maven.fabricmc.net/net/fabricmc/fabric-loader/0.20.1/fabric-loader-0.20.1.jar"
    try:
        loader.write_bytes(urllib.request.urlopen(url, timeout=30).read())
    except OSError:
        loader = deps / "loader.jar"
    with zipfile.ZipFile(loader) as jar:
        libs = json.loads(jar.read("fabric-installer.json"))["libraries"]["common"]
    cp = [loader]
    for lib in libs:
        group, name, ver = lib["name"].split(":")
        path = root / f"{name}-{ver}.jar"
        suffix = f"{group.replace('.', '/')}/{name}/{ver}/{path.name}"
        data = urllib.request.urlopen("https://maven.fabricmc.net/" + suffix, timeout=40).read()
        for algo in ("sha256", "sha512", "sha1"):
            if algo in lib:
                assert hashlib.new(algo, data).hexdigest() == lib[algo]
        path.write_bytes(data)
        cp.append(path)
    exclude = {"loader", "mixin", "tiny", "yarn", "baritone", "ecj"}
    cp.extend(deps / (name + ".jar") for name in lock if name not in exclude)
    subprocess.run(["javac", "--release", "17", "-proc:none", "-cp", str(loader),
                    "-d", str(root), "ci/VerifyMine.java"], check=True)
    with zipfile.ZipFile(mods / "check.jar", "w") as jar:
        jar.writestr("fabric.mod.json", json.dumps({
            "schemaVersion": 1, "id": "yuru_check", "version": "1.0.0",
            "environment": "client", "entrypoints": {"preLaunch": ["check.VerifyMine"]}}))
        jar.write(root / "check/VerifyMine.class", "check/VerifyMine.class")
    run = subprocess.run(["java", "-Xverify:all", "-Djava.awt.headless=true",
        "-Dfabric.gameJarPath=" + str(deps / "client.jar"), "-cp", os.pathsep.join(map(str, cp)),
        "net.fabricmc.loader.impl.launch.knot.KnotClient", "--gameDir", tmp, "--version", "1.20.4"],
        cwd=tmp, stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True, timeout=120)
    print(run.stdout)
    run.check_returncode()
    assert "Verified transformed MineProcess on Java 17" in run.stdout
