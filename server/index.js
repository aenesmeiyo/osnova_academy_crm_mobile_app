// Точка входа. Простой http-сервер без Express: отдаёт статику из /public
// и обрабатывает /api/* через собственный маленький роутер. Никаких
// сторонних npm-пакетов не требуется — только встроенные модули Node.js.

const http = require("http");
const path = require("path");
const url = require("url");

const config = require("./config");
const Router = require("./lib/router");
const { readJsonBody, sendJson, parseCookies } = require("./lib/http");
const { serveStatic } = require("./lib/static");
const ensureSeed = require("./seed");

const router = new Router();
require("./routes/auth")(router);
require("./routes/applications")(router);
require("./routes/branches")(router);
require("./routes/groups")(router);
require("./routes/children")(router);
require("./routes/attendance")(router);
require("./routes/payments")(router);
require("./routes/users")(router);
require("./routes/programs")(router);

const PUBLIC_DIR = path.join(__dirname, "..", "public");
const BODY_METHODS = ["POST", "PATCH", "PUT", "DELETE"];

const server = http.createServer(async (req, res) => {
  try {
    // Базовые заголовки безопасности — на все ответы сайта.
    res.setHeader("X-Content-Type-Options", "nosniff");
    res.setHeader("X-Frame-Options", "DENY");
    res.setHeader("Referrer-Policy", "strict-origin-when-cross-origin");
    if (config.isProd) {
      // Работает только если сайт открыт по HTTPS (как и должно быть в проде).
      res.setHeader("Strict-Transport-Security", "max-age=15552000; includeSubDomains");
    }

    const parsed = url.parse(req.url, true);
    const pathname = decodeURIComponent(parsed.pathname || "/");

    if (pathname.startsWith("/api/")) {
      req.query = parsed.query || {};
      req.cookies = parseCookies(req.headers.cookie || "");

      if (BODY_METHODS.includes(req.method)) {
        try {
          req.body = await readJsonBody(req);
        } catch (e) {
          return sendJson(res, e.status || 400, { error: e.message || "Некорректный запрос" });
        }
      } else {
        req.body = {};
      }

      const apiPath = pathname.slice(4) || "/"; // отрезаем префикс "/api"
      const match = router.match(req.method, apiPath);
      if (!match) return sendJson(res, 404, { error: "Маршрут не найден" });
      return match.handler(req, res, match.params);
    }

    serveStatic(req, res, PUBLIC_DIR, pathname);
  } catch (e) {
    console.error("Необработанная ошибка запроса:", e);
    res.writeHead(500, { "Content-Type": "text/plain; charset=utf-8" });
    res.end("Внутренняя ошибка сервера");
  }
});

ensureSeed()
  .then((created) => {
    if (created) {
      console.log("База данных не найдена — создана заново с demo-доступом:");
      console.log("  Администратор: admin / admin123");
      console.log("  Тренер:        trener1 / trener123");
    }
    server.listen(config.port, () => {
      console.log("========================================================");
      console.log(" Футбольная академия «ОСНОВА» — сервер запущен");
      console.log(` Откройте в браузере: http://localhost:${config.port}`);
      console.log("========================================================");
    });
  })
  .catch((e) => {
    console.error("Не удалось подготовить базу данных:", e);
    process.exit(1);
  });
