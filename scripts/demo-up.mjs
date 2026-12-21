#! /usr/bin/env node
// Lanza la demo local integrada (docker-compose.yml + docker-compose.demo.yml)
// eligiendo automáticamente un puerto libre para el frontend si el preferido
// está ocupado, y manteniendo coherentes las URLs derivadas.

import { spawnSync } from "node:child_process";
import { existsSync, readFileSync, realpathSync } from "node:fs";
import net from "node:net";
import path from "node:path";
import { fileURLToPath, pathToFileURL } from "node:url";

const scriptDir = path.dirname(fileURLToPath(import.meta.url));
export const repoRoot = path.resolve(scriptDir, "..");

export function parseEnvFile(content) {
  const env = {};
  for (const rawLine of content.split(/\r?\n/)) {
    const trimmed = rawLine.trim();
    if (!trimmed || trimmed.startsWith("#")) continue;
    const line = trimmed.startsWith("export ") ? trimmed.slice(7).trim() : trimmed;
    const separator = line.indexOf("=");
    if (separator <= 0) continue;
    const key = line.slice(0, separator).trim();
    if (!/^[A-Za-z_][A-Za-z0-9_]*$/.test(key)) continue;
    let value = line.slice(separator + 1).trim();
    if (
      value.length >= 2 &&
      ((value.startsWith('"') && value.endsWith('"')) ||
        (value.startsWith("'") && value.endsWith("'")))
    ) {
      value = value.slice(1, -1);
    } else {
      const inlineComment = value.search(/\s#/);
      if (inlineComment !== -1) value = value.slice(0, inlineComment).trim();
    }
    env[key] = value;
  }
  return env;
}

export function parsePreferredPort(value, fallback = 3000) {
  if (value === undefined || value === null || String(value).trim() === "") {
    return fallback;
  }
  const port = Number(String(value).trim());
  if (!Number.isInteger(port) || port < 1 || port > 65535) {
    throw new Error(
      `FRONTEND_PORT inválido: "${value}". Debe ser un entero entre 1 y 65535.`,
    );
  }
  return port;
}

export function isPortAvailable(port, host = "127.0.0.1") {
  return new Promise((resolve) => {
    const server = net.createServer();
    server.unref();
    server.once("error", () => resolve(false));
    server.listen({ port, host, exclusive: true }, () => {
      server.close(() => resolve(true));
    });
  });
}

export async function findAvailablePort(
  preferredPort = 3000,
  { maxAttempts = 50, host = "127.0.0.1", isAvailable, env = {} } = {},
) {
  if (!Number.isInteger(preferredPort) || preferredPort < 1 || preferredPort > 65535) {
    throw new Error(`Puerto preferido inválido: ${preferredPort}.`);
  }
  // Compose publica estos puertos incluso si todavía no hay contenedores.
  const reserved = new Set([
    Number(env.APP_PORT?.trim() || 2828),
    Number(env.MYSQL_PORT?.trim() || 3307),
    Number(env.MAILPIT_UI_PORT?.trim() || 8025),
  ]);
  const check =
    isAvailable ?? ((port) => isPortAvailable(port, host));
  const lastPort = Math.min(65535, preferredPort + maxAttempts - 1);
  for (let port = preferredPort; port <= lastPort; port += 1) {
    if (!reserved.has(port) && (await check(port))) return port;
  }
  throw new Error(
    `No se encontró un puerto libre entre ${preferredPort} y ${lastPort}. ` +
      "Define FRONTEND_PORT con otro puerto.",
  );
}

export function parsePublishedHostPort(portsText, containerPort = 3000) {
  for (const match of String(portsText ?? "").matchAll(/(?::|^)(\d+)->(\d+)\/tcp/g)) {
    if (Number(match[2]) === containerPort) return Number(match[1]);
  }
  return null;
}

function normalizeDir(directory) {
  if (!directory) return "";
  const normalized = path.resolve(directory).replace(/\\/g, "/").replace(/\/+$/, "");
  return process.platform === "win32" ? normalized.toLowerCase() : normalized;
}

// Si el puerto está ocupado por el propio contenedor frontend de esta demo,
// Compose puede recrearlo en el mismo puerto; no hace falta saltar a otro.
export function findOwnedFrontendPort({
  cwd = repoRoot,
  spawn = spawnSync,
} = {}) {
  const result = spawn(
    "docker",
    [
      "ps",
      "--filter",
      "label=com.docker.compose.service=frontend",
      "--format",
      '{{.Label "com.docker.compose.project.working_dir"}}|{{.Ports}}',
    ],
    { cwd, encoding: "utf8" },
  );
  if (result.error || result.status !== 0 || !result.stdout) return null;
  const expectedDir = normalizeDir(cwd);
  for (const line of result.stdout.split(/\r?\n/)) {
    const separator = line.indexOf("|");
    if (separator === -1) continue;
    if (normalizeDir(line.slice(0, separator)) !== expectedDir) continue;
    const port = parsePublishedHostPort(line.slice(separator + 1));
    if (port) return port;
  }
  return null;
}

export function buildDemoEnv(baseEnv, port) {
  const appUrl = `http://localhost:${port}`;
  const configuredCors = (baseEnv.CORS_ALLOWED_ORIGINS ?? "")
    .split(",")
    .map((origin) => origin.trim())
    .filter(Boolean);
  const externalOrigins = configuredCors.filter((origin) => {
    try {
      const { hostname } = new URL(origin);
      return hostname !== "localhost" && hostname !== "127.0.0.1";
    } catch {
      return true;
    }
  });
  const corsOrigins = [...new Set([...externalOrigins, appUrl])].join(",");
  return {
    FRONTEND_PORT: String(port),
    NEXT_PUBLIC_APP_URL: appUrl,
    ...localApiBaseUrl(baseEnv),
    APP_WEB_URL: appUrl,
    CORS_ALLOWED_ORIGINS: corsOrigins,
    GOOGLE_REDIRECT_URI: `${appUrl}/auth/callback/google`,
    GITHUB_REDIRECT_URI: `${appUrl}/auth/callback/github`,
  };
}

// Si la API de la demo es local, el frontend debe usar el puerto publicado por
// Compose (APP_PORT); una URL externa configurada se respeta sin cambios.
function localApiBaseUrl(baseEnv) {
  const configured = baseEnv.NEXT_PUBLIC_API_BASE_URL?.trim();
  if (configured && !isLocalUrl(configured)) return {};
  const apiPort = baseEnv.APP_PORT?.trim() || "2828";
  return { NEXT_PUBLIC_API_BASE_URL: `http://localhost:${apiPort}/api/v2` };
}

function isLocalUrl(value) {
  try {
    const { hostname } = new URL(value);
    return hostname === "localhost" || hostname === "127.0.0.1";
  } catch {
    return false;
  }
}

function loadBaseEnv() {
  const envFile = path.join(repoRoot, ".env");
  const fileEnv = existsSync(envFile)
    ? parseEnvFile(readFileSync(envFile, "utf8"))
    : {};
  return { ...fileEnv, ...process.env };
}

async function main() {
  const baseEnv = loadBaseEnv();
  const preferredPort = parsePreferredPort(baseEnv.FRONTEND_PORT);
  const ownedPort = (await isPortAvailable(preferredPort))
    ? null
    : findOwnedFrontendPort();
  const port = await findAvailablePort(preferredPort, {
    env: baseEnv,
    isAvailable: async (candidate) =>
      candidate === ownedPort || (await isPortAvailable(candidate)),
  });

  if (port !== preferredPort) {
    console.log(
      `El puerto ${preferredPort} está ocupado; se usará ${port} para el frontend.`,
    );
  } else {
    console.log(`Usando el puerto ${port} para el frontend.`);
  }

  const overrides = buildDemoEnv(baseEnv, port);
  const result = spawnSync(
    "docker",
    [
      "compose",
      "-f",
      "docker-compose.yml",
      "-f",
      "docker-compose.demo.yml",
      "up",
      "--build",
      "-d",
      "--wait",
    ],
    {
      cwd: repoRoot,
      stdio: "inherit",
      env: { ...process.env, ...overrides },
    },
  );

  if (result.error) {
    console.error(`No se pudo ejecutar docker compose: ${result.error.message}`);
    process.exitCode = 1;
    return;
  }
  if ((result.status ?? 1) !== 0) {
    process.exitCode = result.status ?? 1;
    return;
  }

  const apiPort = baseEnv.APP_PORT?.trim() || "2828";
  const mailpitPort = baseEnv.MAILPIT_UI_PORT?.trim() || "8025";
  console.log("");
  console.log(`Aplicación web: http://localhost:${port}`);
  console.log(`API: http://localhost:${apiPort}`);
  console.log(`Mailpit: http://localhost:${mailpitPort}`);
  if (port !== preferredPort) {
    console.log(
      "Si usas OAuth, autoriza en el proveedor los redirect URIs con el puerto " +
        `${port}: http://localhost:${port}/auth/callback/google y ` +
        `http://localhost:${port}/auth/callback/github.`,
    );
  }
}

const invokedPath = process.argv[1] ? realpathSync(path.resolve(process.argv[1])) : "";
const modulePath = realpathSync(fileURLToPath(import.meta.url));
if (invokedPath === modulePath) {
  main().catch((error) => {
    console.error(error instanceof Error ? error.message : error);
    process.exitCode = 1;
  });
}
