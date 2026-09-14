const crypto = require("crypto");
const db = require("../db");
const { sendJson } = require("../lib/http");
const { withAuth, withPublic } = require("../lib/auth-helpers");
const { hashPassword } = require("../lib/crypto-utils");
const { getClientIp, isBlocked, recordFailure } = require("../lib/rate-limit");

const APPLY_LIMIT = { maxAttempts: 8, windowMs: 30 * 60 * 1000, blockMs: 30 * 60 * 1000 };

module.exports = function registerApplicationRoutes(router) {
  // Публичная подача заявки — с домашней страницы, без входа в систему.
  router.post(
    "/applications",
    withPublic(async (req, res) => {
      const ip = getClientIp(req);
      const limitKey = `apply:${ip}`;
      const blockStatus = isBlocked(limitKey);
      if (blockStatus.blocked) {
        res.setHeader("Retry-After", String(blockStatus.retryAfterSec));
        return sendJson(res, 429, { error: "Слишком много заявок подряд с вашего адреса. Попробуйте позже." });
      }

      const { parentFio, childFio, gender, dob, phone, email, branchId, consent } = req.body || {};
      if (!parentFio || !childFio || !gender || !dob || !phone || !branchId) {
        recordFailure(limitKey, APPLY_LIMIT);
        return sendJson(res, 400, { error: "Заполните обязательные поля" });
      }
      if (consent !== true) {
        recordFailure(limitKey, APPLY_LIMIT);
        return sendJson(res, 400, { error: "Нужно согласие на обработку персональных данных" });
      }
      recordFailure(limitKey, APPLY_LIMIT);
      const app = await db.transact((data) => {
        data.applications = data.applications || [];
        const maxNum = data.applications.reduce((m, a) => Math.max(m, a.num || 0), 0);
        const record = {
          id: crypto.randomUUID(),
          num: maxNum + 1,
          createdAt: new Date().toISOString(),
          parentFio: String(parentFio).trim(),
          childFio: String(childFio).trim(),
          gender,
          dob,
          phone: String(phone).trim(),
          email: (email || "").trim(),
          branchId,
          status: "Новый",
          comment: "",
          enrolledGroupId: "",
          enrolledChildId: "",
          consentGiven: true,
          consentAt: new Date().toISOString(),
        };
        data.applications.push(record);
        return record;
      });
      sendJson(res, 200, { ok: true, num: app.num });
    })
  );

  router.get(
    "/applications",
    withAuth(["admin"], async (req, res) => {
      const data = await db.readAll();
      const list = (data.applications || []).slice().sort((a, b) => b.num - a.num);
      sendJson(res, 200, list);
    })
  );

  router.patch(
    "/applications/:id",
    withAuth(["admin"], async (req, res, params) => {
      const { status, comment } = req.body || {};
      const app = await db.transact((data) => {
        const a = (data.applications || []).find((x) => x.id === params.id);
        if (!a) throw new Error("Заявка не найдена");
        if (status !== undefined) a.status = status;
        if (comment !== undefined) a.comment = comment;
        return a;
      });
      sendJson(res, 200, app);
    })
  );

  // Принять заявку: создать ребёнка в выбранной группе, при необходимости —
  // создать аккаунт родителя (или привязать к уже существующему по телефону).
  router.post(
    "/applications/:id/accept",
    withAuth(["admin"], async (req, res, params) => {
      const { groupId, createParentAccount, parentUsername, parentPassword } = req.body || {};
      if (!groupId) throw new Error("Укажите группу для зачисления");

      let newAccountPasswordHash = null;
      if (createParentAccount) {
        if (!parentUsername || !parentPassword) {
          throw new Error("Укажите логин и пароль для аккаунта родителя");
        }
        if (String(parentPassword).length < 4) {
          throw new Error("Пароль слишком короткий (минимум 4 символа)");
        }
        newAccountPasswordHash = await hashPassword(parentPassword);
      }

      const result = await db.transact((data) => {
        const app = (data.applications || []).find((a) => a.id === params.id);
        if (!app) throw new Error("Заявка не найдена");
        const group = (data.groups || []).find((g) => g.id === groupId);
        if (!group) throw new Error("Группа не найдена");

        let parentUserId = "";
        const existingParent = (data.users || []).find(
          (u) => u.role === "parent" && u.phone && u.phone === app.phone
        );
        if (existingParent) parentUserId = existingParent.id;

        let createdAccount = null;
        if (!parentUserId && createParentAccount) {
          const taken = (data.users || []).some(
            (u) => u.username.toLowerCase() === String(parentUsername).toLowerCase()
          );
          if (taken) throw new Error("Такой логин уже занят — выберите другой");
          const parentUser = {
            id: crypto.randomUUID(),
            username: parentUsername,
            passwordHash: newAccountPasswordHash,
            role: "parent",
            fio: app.parentFio,
            phone: app.phone,
            createdAt: new Date().toISOString(),
          };
          data.users = data.users || [];
          data.users.push(parentUser);
          parentUserId = parentUser.id;
          createdAccount = { username: parentUsername, password: parentPassword };
        }

        const child = {
          id: crypto.randomUUID(),
          fio: app.childFio,
          dob: app.dob,
          gender: app.gender,
          phone: app.phone,
          parentFio: app.parentFio,
          email: app.email,
          groupId,
          parentUserId,
          applicationId: app.id,
        };
        data.children = data.children || [];
        data.children.push(child);

        app.status = "Принят";
        app.enrolledGroupId = groupId;
        app.enrolledChildId = child.id;

        return { child, application: app, createdAccount, linkedExistingParent: !!existingParent };
      });

      sendJson(res, 200, { ok: true, ...result });
    })
  );
};
