const crypto = require("crypto");
const db = require("../db");
const { sendJson } = require("../lib/http");
const { withAuth } = require("../lib/auth-helpers");
const { hashPassword } = require("../lib/crypto-utils");

function publicUser(u) {
  return { id: u.id, username: u.username, role: u.role, fio: u.fio || "", phone: u.phone || "", createdAt: u.createdAt };
}

module.exports = function registerUserRoutes(router) {
  router.get(
    "/users",
    withAuth(["admin"], async (req, res) => {
      const data = await db.readAll();
      const { role } = req.query || {};
      let users = data.users || [];
      if (role) users = users.filter((u) => u.role === role);
      sendJson(res, 200, users.map(publicUser));
    })
  );

  router.post(
    "/users",
    withAuth(["admin"], async (req, res) => {
      const { username, password, role, fio, phone } = req.body || {};
      if (!username || !password || !role) {
        throw new Error("Укажите логин, пароль и роль");
      }
      if (!["admin", "trainer", "parent"].includes(role)) {
        throw new Error("Недопустимая роль");
      }
      if (String(password).length < 4) {
        throw new Error("Пароль слишком короткий (минимум 4 символа)");
      }
      const passwordHash = await hashPassword(password);
      const user = await db.transact((data) => {
        data.users = data.users || [];
        const taken = data.users.some(
          (u) => u.username.toLowerCase() === String(username).toLowerCase()
        );
        if (taken) throw new Error("Такой логин уже существует");
        const rec = {
          id: crypto.randomUUID(),
          username: String(username).trim(),
          passwordHash,
          role,
          fio: (fio || "").trim(),
          phone: (phone || "").trim(),
          createdAt: new Date().toISOString(),
        };
        data.users.push(rec);
        return rec;
      });
      sendJson(res, 200, publicUser(user));
    })
  );

  router.patch(
    "/users/:id",
    withAuth(["admin"], async (req, res, params) => {
      const { fio, phone, password } = req.body || {};
      let passwordHash = null;
      if (password) {
        if (String(password).length < 4) throw new Error("Пароль слишком короткий (минимум 4 символа)");
        passwordHash = await hashPassword(password);
      }
      const user = await db.transact((data) => {
        const u = (data.users || []).find((x) => x.id === params.id);
        if (!u) throw new Error("Пользователь не найден");
        if (fio !== undefined) u.fio = fio;
        if (phone !== undefined) u.phone = phone;
        if (passwordHash) u.passwordHash = passwordHash;
        return u;
      });
      sendJson(res, 200, publicUser(user));
    })
  );

  router.delete(
    "/users/:id",
    withAuth(["admin"], async (req, res, params, user) => {
      if (params.id === user.id) {
        throw new Error("Нельзя удалить свою учётную запись, пока вы в неё вошли");
      }
      await db.transact((data) => {
        const target = (data.users || []).find((u) => u.id === params.id);
        if (!target) throw new Error("Пользователь не найден");
        if (target.role === "admin") {
          const adminCount = (data.users || []).filter((u) => u.role === "admin").length;
          if (adminCount <= 1) throw new Error("Нельзя удалить последнего администратора");
        }
        if ((data.groups || []).some((g) => g.trainerId === params.id)) {
          throw new Error("Сначала снимите этого тренера с групп во вкладке «Филиалы и группы»");
        }
        if ((data.children || []).some((c) => c.parentUserId === params.id)) {
          throw new Error("У этого родителя ещё есть привязанные дети — сначала отвяжите их");
        }
        data.users = (data.users || []).filter((u) => u.id !== params.id);
      });
      sendJson(res, 200, { ok: true });
    })
  );
};
