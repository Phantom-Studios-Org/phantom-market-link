#!/usr/bin/env python3
# Minecraft versions of each jar on Modrinth and CurseForge, from the range in its fabric.mod.json.
#
#   stores.py matrix <dist>                          matrix for the publish job
#   stores.py record <dist> <ids> <stores.json>      save where each jar was published
#   stores.py refresh <dist> <stores.json> [--dry-run]   add the Minecraft patches released since
import json
import os
import re
import sys
import urllib.error
import urllib.request
import uuid
import zipfile
from pathlib import Path

MOJANG = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json"
MODRINTH = "https://api.modrinth.com/v2"
CURSEFORGE = "https://minecraft.curseforge.com/api"


def request(url, headers=None, data=None, method="GET"):
    headers = {"User-Agent": "phantom-market-link-release", **(headers or {})}
    req = urllib.request.Request(url, data=data, headers=headers, method=method)
    try:
        with urllib.request.urlopen(req, timeout=30) as resp:
            body = resp.read()
    except urllib.error.HTTPError as e:
        raise OSError(f"{method} {url}: HTTP {e.code} {e.read(300).decode(errors='replace')}")
    return json.loads(body) if body else None


def read_jars(dist):
    jars = {}
    for path in sorted(Path(dist).glob("*.jar")):
        with zipfile.ZipFile(path) as jar:
            jars[path.name] = json.loads(jar.read("fabric.mod.json"))
    if not jars:
        sys.exit(f"no jars in {dist}")
    return jars


def mc_releases():
    versions = request(MOJANG)["versions"]
    return [v["id"] for v in reversed(versions) if v["type"] == "release"]


def parse(version):
    return [int(n) for n in version.split(".")]


def mc_range(meta):
    # always ">=a <b", see build.gradle.kts
    return re.fullmatch(r">=([\d.]+) <([\d.]+)", meta["depends"]["minecraft"]).groups()


def mc_versions(meta, releases):
    low, high = mc_range(meta)
    return [v for v in releases if parse(low) <= parse(v) < parse(high)]


def java_version(meta):
    return meta["depends"]["java"].removeprefix(">=")


class Modrinth:
    def __init__(self, token):
        self.headers = {"Authorization": token}
        self.known = {v["version"] for v in request(f"{MODRINTH}/tag/game_version", self.headers)}

    def update(self, ids, meta, versions):
        headers = {**self.headers, "Content-Type": "application/json"}
        body = json.dumps({"game_versions": versions}).encode()
        request(f"{MODRINTH}/version/{ids['version']}", headers, body, "PATCH")


class CurseForge:
    def __init__(self, token):
        self.headers = {"X-Api-Token": token}
        self.versions = request(f"{CURSEFORGE}/game/versions", self.headers)
        self.types = request(f"{CURSEFORGE}/game/version-types", self.headers)
        self.known = {v["name"] for v in self.of_type("minecraft")}

    # loaders, java and environments are "versions" too
    def of_type(self, slug):
        types = {t["id"] for t in self.types if t["slug"].startswith(slug)}
        return [v for v in self.versions if v["gameVersionTypeID"] in types]

    def ids(self, slug, names):
        return [v["id"] for v in self.of_type(slug) if v["name"].lower() in names]

    def update(self, ids, meta, versions):
        env = meta["environment"]
        # the docs don't say if this adds or replaces, so send everything
        game_versions = (self.ids("minecraft", versions)
                         + self.ids("modloader", ["fabric"])
                         + self.ids("environment", ["client", "server"] if env == "*" else [env])
                         + self.ids("java", [f"java {java_version(meta)}"]))
        metadata = json.dumps({"fileID": int(ids["version"]), "gameVersions": game_versions})
        boundary = uuid.uuid4().hex
        body = (f"--{boundary}\r\n"
                f'Content-Disposition: form-data; name="metadata"\r\n\r\n'
                f"{metadata}\r\n"
                f"--{boundary}--\r\n").encode()
        headers = {**self.headers, "Content-Type": f"multipart/form-data; boundary={boundary}"}
        request(f"{CURSEFORGE}/projects/{ids['id']}/update-file", headers, body, "POST")


def open_stores(errors):
    stores = {}
    for name, store, env in (("modrinth", Modrinth, "MODRINTH_TOKEN"), ("curseforge", CurseForge, "CF_API_TOKEN")):
        if not os.environ.get(env):
            continue
        try:
            stores[name] = store(os.environ[env])
        except OSError as e:
            errors.append(f"{name}: {e}")
    return stores


def matrix(dist):
    releases = mc_releases()
    include = []
    for name, meta in read_jars(dist).items():
        versions = mc_versions(meta, releases)
        if not versions:
            sys.exit(f"{name}: no Minecraft release in its range")
        include.append({"jar": name, "mc": mc_range(meta)[0], "java": java_version(meta), "versions": "\n".join(versions)})
    include.sort(key=lambda e: parse(e["mc"]))
    print(json.dumps({"include": include}))


def record(dist, ids_dir, state_file):
    errors = []
    stores = open_stores(errors)
    releases = mc_releases()
    state = {}
    for name, meta in read_jars(dist).items():
        ids_file = Path(ids_dir) / f"{name}.json"
        if not ids_file.exists():
            errors.append(f"{name}: not published")
            continue
        state[name] = {}
        for store, ids in json.loads(ids_file.read_text()).items():
            if ids["id"] and ids["version"]:
                # versions the store doesn't know yet are left for refresh
                known = stores[store].known if store in stores else []
                listed = [v for v in mc_versions(meta, releases) if v in known]
                state[name][store] = {**ids, "listed": listed}
    Path(state_file).write_text(json.dumps(state, indent=2) + "\n")
    return errors


def refresh(dist, state_file, dry_run):
    errors = []
    stores = open_stores(errors)
    releases = mc_releases()
    state = json.loads(Path(state_file).read_text())
    for name, meta in read_jars(dist).items():
        for store, entry in state.get(name, {}).items():
            if store not in stores:
                continue
            versions = [v for v in mc_versions(meta, releases) if v in stores[store].known]
            if not versions or versions == entry["listed"]:
                continue
            print(f"{store}: {name}: {entry['listed']} -> {versions}", flush=True)
            if dry_run:
                continue
            try:
                stores[store].update(entry, meta, versions)
                entry["listed"] = versions
            except OSError as e:
                errors.append(f"{store}: {name}: {e}")
    if not dry_run:
        Path(state_file).write_text(json.dumps(state, indent=2) + "\n")
    return errors


def main():
    command, *args = sys.argv[1:]
    errors = []
    if command == "matrix":
        matrix(args[0])
    elif command == "record":
        errors = record(*args[:3])
    elif command == "refresh":
        errors = refresh(args[0], args[1], "--dry-run" in args)
    else:
        sys.exit(f"unknown command {command}")
    for error in errors:
        print(f"::error::{error}")
    if errors:
        sys.exit(1)


if __name__ == "__main__":
    main()
