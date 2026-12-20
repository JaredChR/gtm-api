"""Falla si un JAR empaqueta secretos en su configuracion (GTM-SEC-001).

Uso: python scripts/check_jar_secrets.py <artefacto.jar> [...]
Nunca imprime valores: solo el archivo y la clave afectada.
"""
import re
import sys
import zipfile

CONFIG = re.compile(r"(^|/)application[^/]*\.(properties|ya?ml)$", re.I)
FORBIDDEN = re.compile(r"(^|/)(\.env[^/]*|[^/]+\.(pem|p12|pfx|jks|key))$", re.I)
SECRET_KEY = re.compile(r"(secret|password|secret-key|private-key|api-key)(\[\d+\])?$", re.I)
SECRET_HINT = re.compile(r"secret|password|private-key|api-key", re.I)
PLACEHOLDER = re.compile(r"^\$\{[^}:]+(:\??)?\}$")


def _unescape(text):
    text = re.sub(r"\\u([0-9a-fA-F]{4})", lambda m: chr(int(m.group(1), 16)), text)
    return re.sub(r"\\(.)", r"\1", text)


def _property_entries(text):
    """Sigue las reglas de java.util.Properties: separadores =, : o espacio y continuación con \\."""
    logical = ""
    for raw in text.splitlines():
        line = raw.lstrip()
        if not logical and line.startswith(("#", "!")):
            continue
        if (len(line) - len(line.rstrip("\\"))) % 2:
            logical += line[:-1]
            continue
        line, logical = logical + line, ""
        match = re.match(r"((?:\\.|[^=:\s\\])+)\s*[=:]?\s*(.*)$", line)
        if match:
            yield _unescape(match.group(1)), match.group(2)


def _yaml_entries(text):
    """Lee mapas en bloque. Lo que no sabe interpretar y parece un secreto se devuelve como hallazgo."""
    stack = []
    secret_without_value = None
    for number, line in enumerate(text.splitlines(), 1):
        body = line.strip()
        if not body or body.startswith("#") or body in ("---", "..."):
            continue
        indent = len(line) - len(line.lstrip())
        while body.startswith("- "):
            indent += 2
            body = body[2:].lstrip()
        if secret_without_value and indent > secret_without_value[0]:
            yield secret_without_value[1], "no interpretable"
        secret_without_value = None
        match = re.match(r"""("[^"]*"|'[^']*'|[^"'#][^:]*?)\s*:(?:\s+(.*))?$""", body)
        if not match:
            if SECRET_HINT.search(body):
                yield f"línea {number}", "no interpretable"
            continue
        name = match.group(1).strip("\"'")
        value = (match.group(2) or "").strip()
        quoted = re.match(r"""("[^"]*"|'[^']*')\s*(#.*)?$""", value)
        value = quoted.group(1) if quoted else re.sub(r"(^|\s+)#.*$", "", value)
        stack = [item for item in stack if item[0] < indent] + [(indent, name)]
        key = ".".join(item[1] for item in stack)
        if "\\" in name or (value.startswith(("{", "[")) and SECRET_HINT.search(value)):
            yield f"línea {number}", "no interpretable"
        else:
            yield key, value
            if not value and SECRET_KEY.search(key):
                secret_without_value = (indent, key)


def find_problems(jar_path):
    problems = []
    with zipfile.ZipFile(jar_path) as jar:
        for name in jar.namelist():
            if name.startswith("BOOT-INF/lib/"):
                continue
            if FORBIDDEN.search(name):
                problems.append(f"{name}: archivo sensible empaquetado")
            elif CONFIG.search(name):
                entries = _yaml_entries if name.lower().endswith((".yml", ".yaml")) else _property_entries
                for key, value in entries(jar.read(name).decode("utf-8", "replace")):
                    value = value.strip().strip("\"'")
                    unreadable = value == "no interpretable"
                    if unreadable or (SECRET_KEY.search(key) and value and not PLACEHOLDER.match(value)):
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
