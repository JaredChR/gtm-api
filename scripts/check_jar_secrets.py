"""Falla si un JAR empaqueta secretos en su configuracion (GTM-SEC-001).

Uso: python scripts/check_jar_secrets.py <artefacto.jar> [...]
Nunca imprime valores: solo el archivo y la clave afectada.
"""
import re
import sys
import zipfile

CONFIG = re.compile(r"(^|/)application[^/]*\.(properties|ya?ml)$", re.I)
FORBIDDEN = re.compile(r"(^|/)(\.env[^/]*|[^/]+\.(pem|p12|pfx|jks|key))$", re.I)
SECRET_KEY = re.compile(r"(secret|password|secret-key|private-key|api-key)$", re.I)
PLACEHOLDER = re.compile(r"^\$\{[^}:]+(:\??)?\}$")


def _entries(name, text):
    """Devuelve pares (clave, valor) de un .properties o .yml sencillo."""
    is_yaml = name.lower().endswith((".yml", ".yaml"))
    stack = []
    for line in text.splitlines():
        if not line.strip() or line.lstrip().startswith(("#", "!")):
            continue
        if not is_yaml:
            match = re.match(r"^\s*([\w.\-\[\]]+)\s*[=:]\s*(.*)$", line)
            if match:
                yield match.group(1), match.group(2)
            continue
        match = re.match(r"^(\s*)([\w.\-]+)\s*:\s*(.*)$", line)
        if not match:
            continue
        indent = len(match.group(1))
        stack = [item for item in stack if item[0] < indent] + [(indent, match.group(2))]
        yield ".".join(item[1] for item in stack), match.group(3)


def find_problems(jar_path):
    problems = []
    with zipfile.ZipFile(jar_path) as jar:
        for name in jar.namelist():
            if name.startswith("BOOT-INF/lib/"):
                continue
            if FORBIDDEN.search(name):
                problems.append(f"{name}: archivo sensible empaquetado")
            elif CONFIG.search(name):
                for key, value in _entries(name, jar.read(name).decode("utf-8", "replace")):
                    value = value.strip().strip("\"'")
                    if SECRET_KEY.search(key) and value and not PLACEHOLDER.match(value):
                        problems.append(f"{name}: {key} tiene un valor o un valor por defecto")
    return problems


def main(paths):
    if not paths:
        print("Uso: check_jar_secrets.py <artefacto.jar> [...]")
        return 2
    failed = False
    for path in paths:
        problems = find_problems(path)
        failed = failed or bool(problems)
        print(f"{path}: {'RECHAZADO' if problems else 'sin secretos empaquetados'}")
        for problem in problems:
            print(f"  {problem}")
    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
