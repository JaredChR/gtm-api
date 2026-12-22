"""Validate the profile in the packaged application, including container builds."""
import tempfile
import unittest
import zipfile
from pathlib import Path

from check_production_profile import validate


class ProductionProfileImageTest(unittest.TestCase):
    def test_requires_production_profile(self):
        with tempfile.TemporaryDirectory() as directory:
            jar = Path(directory) / "app.jar"
            with zipfile.ZipFile(jar, "w") as archive:
                archive.writestr("BOOT-INF/classes/application.properties", "")
            self.assertFalse(validate(jar))
            with zipfile.ZipFile(jar, "a") as archive:
                archive.writestr("BOOT-INF/classes/application-prod.properties", "test=true")
            self.assertTrue(validate(jar))

    def test_docker_context_includes_sanitized_production_profile(self):
        rules = (Path(__file__).resolve().parents[1] / ".dockerignore").read_text().splitlines()
        excluded = rules.index("src/main/resources/application-*.properties")
        self.assertIn("!src/main/resources/application-prod.properties", rules[excluded + 1:])
