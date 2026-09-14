// Конфигурация сервера. Читает файл .env в корне проекта (если он есть)
// без сторонних библиотек — простой парсер строк KEY=VALUE.

const fs = require("fs");
const path = require("path");

function loadEnvFile() {
  const envPath = path.join(__dirname, "..", ".env");
  if (!fs.existsSync(envPath)) return;
  const content = fs.readFileSync(envPath, "utf-8");
  content.split("\n").forEach((line) => {
    const trimmed = line.trim();
    if (!trimmed || trimmed.startsWith("#")) return;
    const idx = trimmed.indexOf("=");
    if (idx === -1) return;
    const key = trimmed.slice(0, idx).trim();
    let value = trimmed.slice(idx + 1).trim();
    if (
      (value.startsWith('"') && value.endsWith('"')) ||
      (value.startsWith("'") && value.endsWith("'"))
    ) {
      value = value.slice(1, -1);
    }
    if (!(key in process.env)) process.env[key] = value;
  });
}

loadEnvFile();

const nodeEnv = process.env.NODE_ENV || "development";

module.exports = {
  port: parseInt(process.env.PORT || "3000", 10),
  sessionSecret:
    process.env.SESSION_SECRET ||
    "insecure-dev-secret-change-me-in-.env-file",
  cookieName: "osnova_session",
  nodeEnv,
  isProd: nodeEnv === "production",
  // ВАЖНО: включайте только если сайт реально стоит за настроенным
  // реверс-прокси (Nginx и т.п.), который сам подставляет этот заголовок
  // и не даёт посетителю задать его произвольно. Иначе любой человек
  // сможет подделать этот заголовок и обойти защиту от подбора пароля
  // и спама — см. README, раздел «О безопасности».
  trustProxy: process.env.TRUST_PROXY === "true",
};
