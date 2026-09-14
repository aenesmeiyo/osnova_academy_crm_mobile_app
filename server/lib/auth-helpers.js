const config = require("../config");
const { verifyToken } = require("./crypto-utils");
const { sendJson } = require("./http");

function getAuthUser(req) {
  const token = req.cookies && req.cookies[config.cookieName];
  if (!token) return null;
  return verifyToken(token, config.sessionSecret);
}

// Оборачивает публичный (не требующий входа) обработчик — просто ловит
// ошибки и превращает их в аккуратный JSON-ответ вместо падения сервера.
function withPublic(handler) {
  return async (req, res, params) => {
    try {
      await handler(req, res, params);
    } catch (e) {
      sendJson(res, 400, { error: e.message || "Ошибка сервера" });
    }
  };
}

// Оборачивает обработчик, требующий входа и (опционально) конкретных ролей.
// roles = [] или не указано — только проверка того, что пользователь вошёл.
function withAuth(roles, handler) {
  return async (req, res, params) => {
    const user = getAuthUser(req);
    if (!user) {
      return sendJson(res, 401, { error: "Требуется вход в систему" });
    }
    if (roles && roles.length && !roles.includes(user.role)) {
      return sendJson(res, 403, { error: "Недостаточно прав для этого действия" });
    }
    try {
      await handler(req, res, params, user);
    } catch (e) {
      sendJson(res, 400, { error: e.message || "Ошибка сервера" });
    }
  };
}

module.exports = { getAuthUser, withPublic, withAuth };
