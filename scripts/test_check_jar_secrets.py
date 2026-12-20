"""Pruebas del verificador de secretos en el JAR (GTM-SEC-001)."""
import io
import os
import tempfile
import unittest
import zipfile
from contextlib import redirect_stdout

import check_jar_secrets

FAKE = "no-es-un-secreto-real-0123456789"


def build_jar(entries):
    handle, path = tempfile.mkstemp(suffix=".jar")
    os.close(handle)
    with zipfile.ZipFile(path, "w") as jar:
        for name, content in entries.items():
            jar.writestr(name, content)
    return path


class CheckJarSecretsTest(unittest.TestCase):
    def findings(self, entries):
        path = build_jar(entries)
        self.addCleanup(os.remove, path)
        return check_jar_secrets.find_problems(path)

    def properties(self, line):
        return self.findings({"BOOT-INF/classes/application.properties": line + "\n"})

    def test_accepts_variables_without_default(self):
        self.assertEqual([], self.properties("jwt.secret=${JWT_SECRET}"))

    def test_accepts_empty_default_and_empty_value(self):
        self.assertEqual([], self.properties("oauth.github.client-secret=${GITHUB_CLIENT_SECRET:}"))
        self.assertEqual([], self.properties("oauth.github.client-secret="))

    def test_ignores_settings_that_only_mention_password_or_token(self):
        self.assertEqual([], self.properties("app.password-reset.expiration-minutes=${MINUTES:30}"))
        self.assertEqual([], self.properties("oauth.github.token-uri=https://example.org/token"))

    def test_rejects_literal_secret(self):
        self.assertEqual(1, len(self.properties("oauth.google.client-secret=" + FAKE)))

    def test_rejects_default_value_of_a_secret(self):
        self.assertEqual(1, len(self.properties("jwt.secret=${JWT_SECRET:" + FAKE + "}")))
        self.assertEqual(1, len(self.properties("spring.datasource.password=${DB_PASSWORD:" + FAKE + "}")))

    def test_rejects_literal_secret_in_yaml(self):
        yaml = "spring:\n  mail:\n    password: " + FAKE + "\n"
        self.assertEqual(1, len(self.findings({"BOOT-INF/classes/application-prod.yml": yaml})))

    def yaml(self, content):
        return self.findings({"BOOT-INF/classes/application.yml": content})

    def test_rejects_other_properties_separators(self):
        for line in ("spring.datasource.password " + FAKE,
                     "spring.datasource.password\t" + FAKE,
                     "spring.datasource.password : " + FAKE,
                     "spring.datasource.password=\\\n    " + FAKE,
                     "spring.datasource.\\u0070assword=" + FAKE):
            with self.subTest(line=line):
                self.assertEqual(1, len(self.properties(line)))

    def test_rejects_quoted_and_list_yaml_keys(self):
        for content in ('"password": ' + FAKE, "'jwt.secret': " + FAKE,
                        "users:\n  - password: " + FAKE):
            with self.subTest(content=content):
                self.assertEqual(1, len(self.yaml(content)))

    def test_fails_closed_on_yaml_it_cannot_interpret(self):
        for content in ("spring: {mail: {password: " + FAKE + "}}",
                        "password: |\n  " + FAKE,
                        "password:\n  " + FAKE,
                        "? password\n: " + FAKE):
            with self.subTest(content=content):
                self.assertTrue(self.yaml(content))

    def test_accepts_yaml_placeholders_and_comments(self):
        content = ('# password: ejemplo\nspring:\n  datasource:\n'
                   '    password: "${DB_PASSWORD}"  # inyectado\n'
                   'jwt:\n  secret: ${JWT_SECRET:}\n')
        self.assertEqual([], self.yaml(content))

    def test_rejects_env_and_key_files_but_not_dependencies(self):
        self.assertEqual(2, len(self.findings({
            "BOOT-INF/classes/.env": "A=1",
            "BOOT-INF/classes/server.p12": "x",
            "BOOT-INF/lib/dependency.jar": "x",
        })))

    def test_exit_code_and_output_never_include_the_value(self):
        path = build_jar({"BOOT-INF/classes/application.properties": "jwt.secret=" + FAKE})
        self.addCleanup(os.remove, path)
        output = io.StringIO()
        with redirect_stdout(output):
            code = check_jar_secrets.main([path])
        self.assertEqual(1, code)
        self.assertIn("jwt.secret", output.getvalue())
        self.assertNotIn(FAKE, output.getvalue())

    def test_fails_when_no_jar_is_given(self):
        with redirect_stdout(io.StringIO()):
            self.assertEqual(2, check_jar_secrets.main([]))


if __name__ == "__main__":
    unittest.main()
