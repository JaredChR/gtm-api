"""Run the backup script with fake Docker, MySQL and Azure. No network."""
import hashlib
import json
import os
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile
import unittest

BACKUP = Path(__file__).resolve().parent / "backup"
PASSWORD = 'clave "rara" \\ ñ'

FAKES = {
    "docker": 'cat "$FAKE/inspect.json"',
    "mysql": 'cp "${1#--defaults-extra-file=}" "$FAKE/options"; echo 12',
    "mysqldump": 'echo "-- volcado"; exit "${DUMP_EXIT:-0}"',
    "curl": r'''
printf '%s\n' "$*" >> "$FAKE/argv"
file=; cfg=; url=
while [ $# -gt 0 ]; do
  case "$1" in -T) file=$2; shift ;; -K) cfg=$2; shift ;; http*) url=$1 ;; esac
  shift
done
case "$url" in
  http://169.254.169.254/*) echo '{"access_token":"token-secreto"}' ;;
  https://*) grep -q 'Bearer token-secreto' "$cfg"; cp "$file" "$FAKE/blobs/$(basename "$url")"; echo "$url" >> "$FAKE/urls" ;;
  *) cat > "$FAKE/mail"; cp "$cfg" "$FAKE/smtp" ;;
esac
''',
}


class BackupTemplateTest(unittest.TestCase):
    def setUp(self):
        self.resources = json.loads((BACKUP / "azure-backup-storage.json").read_text(encoding="utf-8"))["resources"]

    def find(self, kind):
        return next(r["properties"] for r in self.resources if r["type"].endswith(kind))

    def test_vm_can_only_add(self):
        role = self.find("roleDefinitions")["permissions"][0]
        self.assertEqual(role["actions"], [])
        self.assertEqual([a.rsplit("/", 2)[-2:] for a in role["dataActions"]], [["add", "action"]])

    def test_private_and_expires_within_policy(self):
        account = self.find("storageAccounts")
        self.assertFalse(account["allowBlobPublicAccess"])
        self.assertFalse(account["allowSharedKeyAccess"])
        rule = self.find("managementPolicies")["policy"]["rules"][0]
        self.assertTrue(rule["enabled"])
        # ADR-0012: 30 días como máximo; el borrado de Azure puede tardar uno o dos.
        self.assertLessEqual(rule["definition"]["actions"]["baseBlob"]["delete"]["daysAfterCreationGreaterThan"], 28)


@unittest.skipUnless(sys.platform == "linux" and shutil.which("openssl"), "requires Linux and openssl")
class BackupScriptTest(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.root = Path(temp.name)
        for name in ("bin", "blobs", "uploads", "run"):
            (self.root / name).mkdir()
        for name, body in FAKES.items():
            path = self.root / "bin" / name
            path.write_text("#!/usr/bin/env bash\nset -e\n" + body + "\n", encoding="utf-8")
            path.chmod(0o755)
        (self.root / "uploads" / "apuntes.txt").write_text("álgebra", encoding="utf-8")
        (self.root / "inspect.json").write_text(json.dumps([{"Config": {"Env": [
            "DB_URL=jdbc:mysql://db.example.com:3306/gtm?sslMode=VERIFY_IDENTITY",
            "DB_USERNAME=gtm", "DB_PASSWORD=" + PASSWORD, "MAIL_HOST=smtp.example.com",
            "MAIL_PORT=587", "MAIL_USERNAME=user", "MAIL_PASSWORD=" + PASSWORD,
            "MAIL_FROM=no-reply@example.com"]}}]), encoding="utf-8")
        subprocess.run(["openssl", "req", "-x509", "-newkey", "rsa:2048", "-nodes", "-days", "60", "-subj",
                        "/CN=test", "-keyout", self.root / "key.pem", "-out", self.root / "cert.pem"],
                       check=True, capture_output=True)

    def execute(self, mode, **extra):
        env = {**os.environ, "PATH": f"{self.root / 'bin'}:{os.environ['PATH']}", "FAKE": str(self.root),
               "BACKUP_ACCOUNT": "acct", "BACKUP_CONTAINER": "gtm-backups",
               "BACKUP_CERT": str(self.root / "cert.pem"), "BACKUP_UPLOADS_DIR": str(self.root / "uploads"),
               "BACKUP_ALERT_TO": "owner@example.com", "RUNTIME_DIRECTORY": str(self.root / "run"), **extra}
        return subprocess.run(["bash", BACKUP / "gtm-backup.sh", mode], env=env, capture_output=True, text=True)

    def decrypt(self, name):
        return subprocess.run(["openssl", "cms", "-decrypt", "-binary", "-inform", "DER", "-inkey",
                               self.root / "key.pem", "-in", self.root / "blobs" / name],
                              check=True, capture_output=True).stdout

    def test_uploads_encrypted_copy_and_manifest_last(self):
        result = self.execute("run")
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertEqual(self.decrypt("gtm.sql.cms"), b"-- volcado\n")
        manifest = (self.root / "blobs" / "manifest.txt").read_text()
        for name in ("gtm.sql", "uploads.tgz"):
            self.assertIn(f"{name} sha256={hashlib.sha256(self.decrypt(name + '.cms')).hexdigest()}", manifest)
        names = subprocess.run(["tar", "-tz"], input=self.decrypt("uploads.tgz.cms"), capture_output=True, check=True)
        self.assertIn(b"apuntes.txt", names.stdout)
        self.assertTrue((self.root / "urls").read_text().splitlines()[-1].endswith("/manifest.txt"))
        self.assertIn('password="clave \\"rara\\" \\\\ ñ"', (self.root / "options").read_text(encoding="utf-8"))
        self.assertNotIn("token-secreto", (self.root / "argv").read_text() + result.stdout + result.stderr)
        self.assertEqual(list((self.root / "run").iterdir()), [])

    def test_failed_dump_uploads_nothing(self):
        result = self.execute("run", DUMP_EXIT="2")
        self.assertNotEqual(result.returncode, 0)
        self.assertEqual(list((self.root / "blobs").iterdir()), [])
        self.assertEqual(list((self.root / "run").iterdir()), [])

    def test_alert_mail(self):
        result = self.execute("alert")
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertIn("To: <owner@example.com>", (self.root / "mail").read_text(encoding="utf-8"))
        self.assertIn("smtp://smtp.example.com:587", (self.root / "smtp").read_text(encoding="utf-8"))
        self.assertNotIn("clave", (self.root / "argv").read_text())


if __name__ == "__main__":
    unittest.main()
