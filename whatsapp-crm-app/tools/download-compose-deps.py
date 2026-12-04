#!/usr/bin/env python3
"""download-compose-deps.py — Baja las dependencias de Jetpack Compose
(desde Google Maven / Maven Central) y deja sus classes.jar listos para
tools/check-compose-compile.sh.

Resuelve los POMs de forma recursiva (padres incluidos, para las
propiedades ${...} de versiones), descarga cada AAR/JAR y extrae el
classes.jar de los AAR. Solo dependencias de scope compile/runtime
(sin test/provided/optional).

Uso: tools/download-compose-deps.py [--out DIR]
Por defecto: ~/.cache/wacrm-deps/compose (WACRM_DEPS o $HOME/.cache/wacrm-deps).

No es Gradle: es solo para verificar en local que el código Compose
compila con el compilador real (kotlin 1.7.20 + compose-compiler 1.3.2).
La APK real sale de GitHub Actions con Gradle (ver NOTAS.md).
"""
import os
import re
import sys
import zipfile
import xml.etree.ElementTree as ET
from urllib.request import urlopen, Request
from urllib.error import HTTPError

GOOGLE = "https://maven.google.com/"
DL_GOOGLE = "https://dl.google.com/dl/android/maven2/"
CENTRAL = "https://repo1.maven.org/maven2/"

ROOTS = [
    # Versiones EXACTAS del BOM 2022.12.00 (leídas de su POM, no supuestas):
    # runtime/ui/animation 1.3.2, foundation 1.3.1, material3 1.0.1.
    ("androidx.compose.compiler", "compiler", "1.3.2", "google"),  # plugin del compilador (jar)
    ("androidx.compose.runtime", "runtime", "1.3.2", "google"),
    ("androidx.compose.ui", "ui", "1.3.2", "google"),
    ("androidx.compose.ui", "ui-graphics", "1.3.2", "google"),
    ("androidx.compose.ui", "ui-text", "1.3.2", "google"),
    ("androidx.compose.ui", "ui-unit", "1.3.2", "google"),
    ("androidx.compose.ui", "ui-util", "1.3.2", "google"),
    ("androidx.compose.foundation", "foundation", "1.3.1", "google"),
    ("androidx.compose.foundation", "foundation-layout", "1.3.1", "google"),
    ("androidx.compose.animation", "animation", "1.3.2", "google"),
    ("androidx.compose.animation", "animation-core", "1.3.2", "google"),
    ("androidx.compose.material3", "material3", "1.0.1", "google"),
    ("androidx.activity", "activity-compose", "1.6.1", "google"),
    # activity-ktx/activity en 1.6.1 (lo que resolvería Gradle): sin esto
    # el primer transitivo que los pide en 1.5.1 gana por orden de cola.
    ("androidx.activity", "activity-ktx", "1.6.1", "google"),
    ("androidx.activity", "activity", "1.6.1", "google"),
    ("org.jetbrains.kotlinx", "kotlinx-coroutines-android", "1.6.4", "central"),
    ("org.jetbrains.kotlinx", "kotlinx-coroutines-core", "1.6.4", "central"),
]

NS = {"m": "http://maven.apache.org/POM/4.0.0"}


def fetch(url):
    req = Request(url, headers={"User-Agent": "wacrm-deps/1.0"})
    with urlopen(req, timeout=60) as r:
        return r.read()


def pom_url(group, artifact, version, repo):
    base = GOOGLE if repo == "google" else CENTRAL
    path = group.replace(".", "/") + "/" + artifact + "/" + version + "/" + artifact + "-" + version + ".pom"
    return base + path


def artifact_url(group, artifact, version, repo, ext):
    # Los AAR de Google Maven viven en dl.google.com (maven.google.com redirige).
    base = DL_GOOGLE if repo == "google" else CENTRAL
    path = group.replace(".", "/") + "/" + artifact + "/" + version + "/" + artifact + "-" + version + "." + ext
    return base + path


def parse_pom(data):
    root = ET.fromstring(data)
    parent = None
    pel = root.find("m:parent", NS)
    if pel is not None:
        parent = (
            pel.findtext("m:groupId", "", NS),
            pel.findtext("m:artifactId", "", NS),
            pel.findtext("m:version", "", NS),
        )
    props = {}
    props_el = root.find("m:properties", NS)
    if props_el is not None:
        for child in props_el:
            tag = child.tag.split("}")[-1]
            props[tag] = (child.text or "").strip()
    packaging = root.findtext("m:packaging", "jar", NS).strip()
    deps = []
    for d in root.findall("m:dependencies/m:dependency", NS):
        g = d.findtext("m:groupId", "", NS).strip()
        a = d.findtext("m:artifactId", "", NS).strip()
        v = d.findtext("m:version", "", NS).strip()
        scope = d.findtext("m:scope", "compile", NS).strip()
        optional = d.findtext("m:optional", "false", NS).strip() == "true"
        deps.append((g, a, v, scope, optional))
    return parent, props, packaging, deps


def resolve_props(value, props):
    def sub(m):
        key = m.group(1)
        if key == "project.version":
            return props.get("__self_version__", "")
        return props.get(key, m.group(0))
    prev = None
    cur = value
    for _ in range(5):
        if cur == prev:
            break
        prev = cur
        cur = re.sub(r"\$\{([^}]+)\}", sub, cur)
    return cur


def resolve_version(v, props):
    """Resuelve ${...} y rangos Maven: [1.5.1] -> 1.5.1, [1.0,2.0) -> 1.0."""
    v2 = resolve_props(v, props)
    if not v2:
        return ""
    m = re.match(r"^\[([^\],]+)(?:,.*)?\]$", v2)
    if m:
        return m.group(1).strip()
    m = re.match(r"^\(([^,]+),.*\)$", v2)
    if m:
        return m.group(1).strip()
    return v2


def collect_pom_props(group, artifact, version, repo, cache, depth=0):
    """Devuelve (props, packaging, deps) con las propiedades de los padres mezcladas."""
    key = (group, artifact, version)
    if key in cache:
        return cache[key]
    if depth > 6:
        raise RuntimeError("POM padre demasiado profundo: %s" % (key,))
    try:
        data = fetch(pom_url(group, artifact, version, repo))
    except HTTPError as e:
        raise RuntimeError("No se pudo bajar el POM %s:%s:%s (%s)" % (group, artifact, version, e))
    parent, props, packaging, deps = parse_pom(data)
    props = dict(props)
    props["__self_version__"] = version
    props.setdefault("project.groupId", group)
    props.setdefault("project.artifactId", artifact)
    if parent and parent[0] and parent[1] and parent[2]:
        pprops, _, _ = collect_pom_props(parent[0], parent[1], parent[2], repo, cache, depth + 1)
        merged = dict(pprops)
        merged.update(props)
        props = merged
    out = (props, packaging, deps)
    cache[key] = out
    return out


def version_key(v):
    parts = []
    for chunk in re.split(r"[.\-]", v):
        parts.append((0, int(chunk), "") if chunk.isdigit() else (1, 0, chunk))
    return parts


def main():
    out_dir = None
    for i, a in enumerate(sys.argv):
        if a == "--out" and i + 1 < len(sys.argv):
            out_dir = sys.argv[i + 1]
    if not out_dir:
        base = os.environ.get("WACRM_DEPS") or os.path.join(os.environ["HOME"], ".cache", "wacrm-deps")
        out_dir = os.path.join(base, "compose")
    os.makedirs(out_dir, exist_ok=True)

    pom_cache = {}
    resolved = {}  # (group, artifact) -> (version, repo, ext)
    queue = list(ROOTS)
    seen = set()
    while queue:
        group, artifact, version, repo = queue.pop(0)
        key = (group, artifact)
        if key in seen:
            old_version = resolved[key][0]
            if old_version == version:
                continue
            # Conflicto: Gradle se queda con la más alta; aquí igual.
            if version_key(version) > version_key(old_version):
                print("AVISO: %s:%s sube de %s a %s" % (group, artifact, old_version, version))
                resolved[key] = (version, repo, None)
                # Re-cola sus dependencias (las de la versión nueva).
                props, packaging, deps = collect_pom_props(group, artifact, version, repo, pom_cache)
                resolved[key] = (version, repo, "aar" if packaging == "aar" else "jar")
                for (g, a, v, scope, optional) in deps:
                    if scope not in ("compile", "runtime") or optional:
                        continue
                    v2 = resolve_version(v, props)
                    if not v2 or v2.startswith("${"):
                        continue
                    repo2 = "google" if (g.startswith("androidx.") or g.startswith("com.google.android.") or g.startswith("com.google.firebase")) else "central"
                    queue.append((g, a, v2, repo2))
            else:
                print("AVISO: %s:%s pedido en %s y %s; queda %s" % (group, artifact, old_version, version, old_version))
            continue
        seen.add(key)
        props, packaging, deps = collect_pom_props(group, artifact, version, repo, pom_cache)
        ext = "aar" if packaging == "aar" else "jar"
        resolved[key] = (version, repo, ext)
        for (g, a, v, scope, optional) in deps:
            if scope not in ("compile", "runtime"):
                continue
            if optional:
                continue
            v2 = resolve_version(v, props)
            if not v2 or v2.startswith("${"):
                print("AVISO: versión sin resolver para %s:%s: %r (se salta)" % (g, a, v2))
                continue
            # El repo de una dependencia transitiva: google si es androidx/com.google, si no central.
            repo2 = "google" if (g.startswith("androidx.") or g.startswith("com.google.android.") or g.startswith("com.google.firebase")) else "central"
            queue.append((g, a, v2, repo2))

    manifest = []
    for (group, artifact), (version, repo, ext) in sorted(resolved.items()):
        dest_jar = os.path.join(out_dir, "%s-%s.jar" % (artifact, version))
        if os.path.exists(dest_jar) and os.path.getsize(dest_jar) > 0:
            print("ok (caché) %s:%s:%s" % (group, artifact, version))
        else:
            url = artifact_url(group, artifact, version, repo, ext)
            print("bajando %s:%s:%s (%s)" % (group, artifact, version, ext))
            try:
                data = fetch(url)
            except HTTPError as e:
                print("ERROR bajando %s: %s" % (url, e))
                sys.exit(1)
            tmp = dest_jar + ".tmp"
            with open(tmp, "wb") as f:
                f.write(data)
            if ext == "aar":
                with zipfile.ZipFile(tmp) as z:
                    try:
                        classes = z.read("classes.jar")
                    except KeyError:
                        print("ERROR: el AAR %s no trae classes.jar" % artifact)
                        sys.exit(1)
                with open(dest_jar, "wb") as f:
                    f.write(classes)
                os.remove(tmp)
            else:
                os.replace(tmp, dest_jar)
        manifest.append("%s:%s:%s -> %s" % (group, artifact, version, os.path.basename(dest_jar)))
    with open(os.path.join(out_dir, "MANIFEST.txt"), "w") as f:
        f.write("\n".join(manifest) + "\n")
    # Borrar jars viejos de versiones que ya no resolvieron (si no,
    # quedan en el classpath y chocan con la versión buena).
    wanted = {m.split(" -> ")[1] for m in manifest}
    for name in os.listdir(out_dir):
        if name.endswith(".jar") and name not in wanted:
            print("limpiando jar viejo: %s" % name)
            os.remove(os.path.join(out_dir, name))
    print("OK: %d artefactos en %s" % (len(manifest), out_dir))


if __name__ == "__main__":
    main()
