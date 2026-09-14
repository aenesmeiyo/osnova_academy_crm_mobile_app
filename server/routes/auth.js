const db = require("../db");
const config = require("../config");
const { sendJson } = require("../lib/http");
const { hashPassword, verifyPassword, signToken } = require("../lib/crypto-utils");
const { getAuthUser, withPublic } = require("../lib/auth-helpers");
const { getClientIp, isBlocked, recordFailure, reset } = require("../lib/rate-limit");

const LOGIN_LIMIT = { maxAttempts: 10, windowMs: 10 * 60 * 1000, blockMs: 15 * 60 * 1000 };

// Фиктивный хеш — нужен, чтобы время ответа при вводе НЕСУЩЕСТВУЮЩЕГО
// логина было таким же, как при неверном пароле у существующего. Без
// этого разница во времени ответа (scrypt считается только когда
// пользователь найден) позволяет угадывать существующие логины по
// задержке ответа сервера. Считаем один раз при старте сервера.
let dummyPasswordHashPromise = hashPassword("this-is-a-dummy-password-for-timing-safety");

function buildCookie(token) {
  const parts = [
    `${config.cookieName}=${token}`,
    "Path=/",
    "HttpOnly",
    "SameSite=Lax",
    `Max-Age=${30 * 24 * 3600}`,
  ];
  if (config.isProd) parts.push("Secure");
  return parts.join("; ");
}

module.exports = function registerAuthRoutes(router) {
  router.post(
    "/auth/login",
    withPublic(async (req, res) => {
      const ip = getClientIp(req);
      const limitKey = `login:${ip}`;

      const blockStatus = isBlocked(limitKey);
      if (blockStatus.blocked) {
        res.setHeader("Retry-After", String(blockStatus.retryAfterSec));
        return sendJson(res, 429, {
          error: `Слишком много неверных попыток входа. Попробуйте снова через ${Math.ceil(blockStatus.retryAfterSec / 60)} мин.`,
        });
      }

      const { username, password } = req.body || {};
      if (!username || !password) {
        return sendJson(res, 400, { error: "Введите логин и пароль" });
      }
      const data = await db.readAll();
      const user = (data.users || []).find(
        (u) => u.username.toLowerCase() === String(username).trim().toLowerCase()
      );

      // Всегда считаем scrypt-хеш, даже если пользователь не найден —
      // иначе по времени ответа можно угадывать существующие логины.
      const hashToCheck = user ? user.passwordHash : await dummyPasswordHashPromise;
      const ok = await verifyPassword(password, hashToCheck);

      if (!user || !ok) {
        recordFailure(limitKey, LOGIN_LIMIT);
        return sendJson(res, 401, { error: "Неверный логин или пароль" });
      }

      reset(limitKey);
      const token = signToken(
        { id: user.id, username: user.username, role: user.role, fio: user.fio || "" },
        config.sessionSecret
      );
      res.setHeader("Set-Cookie", buildCookie(token));
      sendJson(res, 200, { ok: true, role: user.role, fio: user.fio || "" });
    })
  );

  router.post(
    "/auth/logout",
    withPublic(async (req, res) => {
      res.setHeader(
        "Set-Cookie",
        `${config.cookieName}=; Path=/; HttpOnly; SameSite=Lax; Max-Age=0`
      );
      sendJson(res, 200, { ok: true });
    })
  );

  router.get(
    "/auth/me",
    withPublic(async (req, res) => {
      const user = getAuthUser(req);
      if (!user) return sendJson(res, 401, { error: "Не авторизовано" });
      sendJson(res, 200, { user });
    })
  );

  // Пользователь меняет собственный пароль (доступно любой вошедшей роли).
  router.post(
    "/auth/change-password",
    withPublic(async (req, res) => {
      const user = getAuthUser(req);
      if (!user) return sendJson(res, 401, { error: "Не авторизовано" });
      const { currentPassword, newPassword } = req.body || {};
      if (!currentPassword || !newPassword) {
        return sendJson(res, 400, { error: "Заполните оба поля" });
      }
      if (String(newPassword).length < 4) {
        return sendJson(res, 400, { error: "Новый пароль слишком короткий (минимум 4 символа)" });
      }
      try {
        await db.transact(async (data) => {
          const dbUser = (data.users || []).find((u) => u.id === user.id);
          if (!dbUser) throw new Error("Пользователь не найден");
          const ok = await verifyPassword(currentPassword, dbUser.passwordHash);
          if (!ok) throw new Error("Текущий пароль указан неверно");
          dbUser.passwordHash = await hashPassword(newPassword);
        });
        sendJson(res, 200, { ok: true });
      } catch (e) {
        sendJson(res, 400, { error: e.message || "Не удалось сменить пароль" });
      }
    })
  );
};
