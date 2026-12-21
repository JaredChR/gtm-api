import test from "node:test";
import assert from "node:assert/strict";
import net from "node:net";
import path from "node:path";
import { fileURLToPath } from "node:url";
import {
  buildDemoEnv,
  findAvailablePort,
  findOwnedFrontendPort,
  isPortAvailable,
  parseEnvFile,
  parsePreferredPort,
  parsePublishedHostPort,
} from "./demo-up.mjs";

test("parseEnvFile lee valores simples, comillas y comentarios", () => {
  const env = parseEnvFile(
    [
      "# comentario",
      "DB_NAME=gtm",
      'export QUOTED="a=b"',
      "SINGLE='hola mundo'",
      "INLINE=valor # nota",
      "VACIO=",
      "linea sin igual",
    ].join("\n"),
  );
  assert.deepEqual(env, {
    DB_NAME: "gtm",
    QUOTED: "a=b",
    SINGLE: "hola mundo",
    INLINE: "valor",
    VACIO: "",
  });
});

test("parsePreferredPort usa 3000 por defecto y rechaza valores inválidos", () => {
  assert.equal(parsePreferredPort(undefined), 3000);
  assert.equal(parsePreferredPort(""), 3000);
  assert.equal(parsePreferredPort("3001"), 3001);
  assert.throws(() => parsePreferredPort("abc"), /FRONTEND_PORT inválido/);
  assert.throws(() => parsePreferredPort("70000"), /FRONTEND_PORT inválido/);
});

test("findAvailablePort usa el siguiente puerto libre", async () => {
  const occupied = new Set([3000, 3001]);
  const port = await findAvailablePort(3000, {
    isAvailable: async (candidate) => !occupied.has(candidate),
  });
  assert.equal(port, 3002);
});

test("findAvailablePort excluye los puertos reservados aunque la demo esté parada", async () => {
  const port = await findAvailablePort(3000, {
    env: { APP_PORT: "3001", MYSQL_PORT: "3002", MAILPIT_UI_PORT: "3003" },
    isAvailable: async (candidate) => candidate !== 3000,
  });
  assert.equal(port, 3004);
  for (const reserved of [2828, 3307, 8025]) {
    assert.equal(await findAvailablePort(reserved, { isAvailable: async () => true }), reserved + 1);
  }
});

test("findAvailablePort mantiene el puerto preferido si está libre", async () => {
  const port = await findAvailablePort(3000, {
    isAvailable: async () => true,
  });
  assert.equal(port, 3000);
});

test("findAvailablePort falla con un mensaje claro si no hay puerto", async () => {
  await assert.rejects(
    () =>
      findAvailablePort(3000, {
        maxAttempts: 2,
        isAvailable: async () => false,
      }),
    /No se encontró un puerto libre entre 3000 y 3001/,
  );
});

test("isPortAvailable detecta un puerto ocupado en loopback", async () => {
  const server = net.createServer();
  await new Promise((resolve, reject) => {
    server.once("error", reject);
    server.listen(0, "127.0.0.1", resolve);
  });
  const { port } = server.address();
  try {
    assert.equal(await isPortAvailable(port), false);
  } finally {
    await new Promise((resolve) => server.close(resolve));
  }
});

test("buildDemoEnv deriva URLs coherentes y conserva orígenes externos", () => {
  const env = buildDemoEnv(
    {
      CORS_ALLOWED_ORIGINS:
        "http://localhost:3000,https://app.example.com,http://127.0.0.1:3000",
      NEXT_PUBLIC_APP_URL: "http://localhost:3000",
      APP_WEB_URL: "http://localhost:3000",
      GOOGLE_CLIENT_SECRET: "no-tocar",
    },
    3001,
  );
  assert.deepEqual(env, {
    FRONTEND_PORT: "3001",
    NEXT_PUBLIC_APP_URL: "http://localhost:3001",
    NEXT_PUBLIC_API_BASE_URL: "http://localhost:2828/api/v2",
    APP_WEB_URL: "http://localhost:3001",
    CORS_ALLOWED_ORIGINS: "https://app.example.com,http://localhost:3001",
    GOOGLE_REDIRECT_URI: "http://localhost:3001/auth/callback/google",
    GITHUB_REDIRECT_URI: "http://localhost:3001/auth/callback/github",
  });
  assert.equal("GOOGLE_CLIENT_SECRET" in env, false);
});

test("parsePublishedHostPort extrae el puerto del contenedor 3000", () => {
  assert.equal(parsePublishedHostPort("127.0.0.1:3001->3000/tcp"), 3001);
  assert.equal(
    parsePublishedHostPort("0.0.0.0:8080->8080/tcp, 127.0.0.1:3002->3000/tcp"),
    3002,
  );
  assert.equal(parsePublishedHostPort("127.0.0.1:3001->8080/tcp"), null);
  assert.equal(parsePublishedHostPort(""), null);
});

test("findOwnedFrontendPort reutiliza el puerto del frontend de este repositorio", () => {
  const cwd = repoRootForTest();
  const output = [
    "C:\\otro\\gtm-api|127.0.0.1:3001->3000/tcp",
    `${cwd}|127.0.0.1:3003->3000/tcp`,
  ].join("\r\n");
  const port = findOwnedFrontendPort({
    cwd,
    spawn: () => ({ status: 0, stdout: output }),
  });
  assert.equal(port, 3003);
});

test("findOwnedFrontendPort ignora directorios ajenos y errores de Docker", () => {
  const cwd = repoRootForTest();
  assert.equal(
    findOwnedFrontendPort({
      cwd,
      spawn: () => ({ status: 0, stdout: "C:\\otro\\gtm-api|127.0.0.1:3001->3000/tcp" }),
    }),
    null,
  );
  assert.equal(
    findOwnedFrontendPort({
      cwd,
      spawn: () => ({ error: new Error("docker no disponible") }),
    }),
    null,
  );
});

function repoRootForTest() {
  return path.resolve(path.dirname(fileURLToPath(import.meta.url)), "..");
}

test("buildDemoEnv apunta el frontend al puerto publicado de la API", () => {
  const env = buildDemoEnv(
    { APP_PORT: "2851", NEXT_PUBLIC_API_BASE_URL: "http://localhost:2828/api/v2" },
    3000,
  );
  assert.equal(env.NEXT_PUBLIC_API_BASE_URL, "http://localhost:2851/api/v2");
});

test("buildDemoEnv conserva una URL de API externa", () => {
  const env = buildDemoEnv(
    { APP_PORT: "2851", NEXT_PUBLIC_API_BASE_URL: "https://api.example.com/api/v2" },
    3000,
  );
  assert.equal("NEXT_PUBLIC_API_BASE_URL" in env, false);
});

test("buildDemoEnv agrega la URL local si no hay CORS configurado", () => {
  const env = buildDemoEnv({}, 3000);
  assert.equal(env.CORS_ALLOWED_ORIGINS, "http://localhost:3000");
  assert.equal(env.NEXT_PUBLIC_APP_URL, "http://localhost:3000");
});
