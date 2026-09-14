const crypto = require("crypto");
const db = require("../db");
const { sendJson } = require("../lib/http");
const { withAuth, withPublic } = require("../lib/auth-helpers");

module.exports = function registerBranchRoutes(router) {
  // Публичный список филиалов — нужен для домашней страницы и формы заявки.
  router.get(
    "/branches",
    withPublic(async (req, res) => {
      const data = await db.readAll();
      sendJson(res, 200, data.branches || []);
    })
  );

  router.post(
    "/branches",
    withAuth(["admin"], async (req, res) => {
      const { title, location, schedule } = req.body || {};
      if (!title || !String(title).trim()) {
        throw new Error("Укажите название филиала");
      }
      const branch = await db.transact((data) => {
        const t = String(title).trim();
        const l = (location || "").trim();
        const b = {
          id: crypto.randomUUID(),
          title: t,
          location: l,
          name: l ? `${t}, ${l}` : t,
          schedule: (schedule || "").trim(),
        };
        data.branches = data.branches || [];
        data.branches.push(b);
        return b;
      });
      sendJson(res, 200, branch);
    })
  );

  router.patch(
    "/branches/:id",
    withAuth(["admin"], async (req, res, params) => {
      const { title, location, schedule } = req.body || {};
      const branch = await db.transact((data) => {
        const b = (data.branches || []).find((x) => x.id === params.id);
        if (!b) throw new Error("Филиал не найден");
        if (title !== undefined) b.title = String(title).trim();
        if (location !== undefined) b.location = String(location).trim();
        if (schedule !== undefined) b.schedule = String(schedule).trim();
        b.name = b.location ? `${b.title}, ${b.location}` : b.title;
        return b;
      });
      sendJson(res, 200, branch);
    })
  );

  router.delete(
    "/branches/:id",
    withAuth(["admin"], async (req, res, params) => {
      await db.transact((data) => {
        if ((data.groups || []).some((g) => g.branchId === params.id)) {
          throw new Error("Сначала удалите или перенесите группы этого филиала");
        }
        data.branches = (data.branches || []).filter((b) => b.id !== params.id);
      });
      sendJson(res, 200, { ok: true });
    })
  );
};
