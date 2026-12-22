"""Render only synthetic Compose configuration. Never start containers in CI."""
import json
import os
from pathlib import Path
import subprocess
import unittest


ROOT = Path(__file__).resolve().parents[1]


class ManagedMysqlTest(unittest.TestCase):
    def render(self, host, variant="managed"):
        template = "docs/operations/production.env.example"
        keys = {line.split("=", 1)[0] for line in (ROOT / template).read_text(encoding="utf8").splitlines()
                if "=" in line and not line.startswith("#")}
        env = {k: v for k, v in os.environ.items() if k not in keys and not k.startswith("COMPOSE_")}
        env["GTM_MYSQL_HOST"] = host
        if variant == "managed":
            env["DB_ROOT_PASSWORD"] = ""
        result = subprocess.run(
            ["docker", "compose", "-p", "gtm-validation", "--env-file",
             template, "-f", f"docker-compose.{variant}.yml",
             "config", "--format", "json"],
            cwd=ROOT, env=env, capture_output=True, text=True, check=False,
        )
        return result

    def test_external_database(self):
        result = self.render("example.mysql.database.azure.com")
        self.assertEqual(result.returncode, 0, result.stderr)
        model = json.loads(result.stdout)
        services = model["services"]
        self.assertEqual(set(services), {"api", "frontend"})
        api = services["api"]
        self.assertFalse(api.get("depends_on"))
        self.assertEqual(set(model["volumes"]), {"uploads"})
        self.assertEqual(api["volumes"][0]["target"], "/app/uploads")
        self.assertIn("api", services["frontend"]["depends_on"])
        env = api["environment"]
        self.assertTrue(env["DB_URL"].startswith(
            "jdbc:mysql://example.mysql.database.azure.com:3306/gtm?sslMode=VERIFY_IDENTITY&"))
        self.assertEqual(env["COOKIE_SECURE"], "true")
        self.assertEqual(env["TURNSTILE_ENABLED"], "true")
        self.assertNotIn("DB_ROOT_PASSWORD", env)
        for name, mib in [("api", 512), ("frontend", 160)]:
            service = services[name]
            self.assertEqual(service["ports"][0]["host_ip"], "127.0.0.1")
            self.assertEqual(int(service["deploy"]["resources"]["limits"]["memory"]), mib * 1024**2)

    def test_host_required(self):
        result = self.render("")
        self.assertNotEqual(result.returncode, 0)
        self.assertIn("GTM_MYSQL_HOST", result.stderr)

    def test_local_mysql_remains_private(self):
        result = self.render("", "prod")
        self.assertEqual(result.returncode, 0, result.stderr)
        services = json.loads(result.stdout)["services"]
        self.assertFalse(services["mysql"].get("ports"))
        self.assertIn("mysql", services["api"]["depends_on"])
        self.assertIn("jdbc:mysql://mysql:3306/gtm?", services["api"]["environment"]["DB_URL"])
