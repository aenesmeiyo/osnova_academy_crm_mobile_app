const crypto = require("crypto");
const db = require("../db");
const { sendJson } = require("../lib/http");
const { withAuth, withPublic } = require("../lib/auth-helpers");

module.exports = function registerProgramRoutes(router) {
  // Публичный список программ — для страницы «Цены».
  router.get(
    "/programs",
    withPublic(async (req, res) => {
      const data = await db.readAll();
      const list = (data.programs || []).slice().sort((a, b) => (a.order || 0) - (b.order || 0));
      sendJson(res, 200, list);
    })
  );

  router.post(
    "/programs",
    withAuth(["admin"], async (req, res) => {
      const { title, ageRange, price, period, description, features } = req.body || {};
      if (!title || !String(title).trim()) throw new Error("Укажите название программы");
      const program = await db.transact((data) => {
        data.programs = data.programs || [];
        const maxOrder = data.programs.reduce((m, p) => Math.max(m, p.order || 0), 0);
        const rec = {
          id: crypto.randomUUID(),
          title: String(title).trim(),
          ageRange: (ageRange || "").trim(),
          price: Number(price) || 0,
          period: (period || "в месяц").trim(),
          description: (description || "").trim(),
          features: Array.isArray(features) ? features.filter(Boolean) : [],
          order: maxOrder + 1,
        };
        data.programs.push(rec);
        return rec;
      });
      sendJson(res, 200, program);
    })
  );

  router.patch(
    "/programs/:id",
    withAuth(["admin"], async (req, res, params) => {
      const { title, ageRange, price, period, description, features, order } = req.body || {};
      const program = await db.transact((data) => {
        const p = (data.programs || []).find((x) => x.id === params.id);
        if (!p) throw new Error("Программа не найдена");
        if (title !== undefined) p.title = String(title).trim();
        if (ageRange !== undefined) p.ageRange = String(ageRange).trim();
        if (price !== undefined) p.price = Number(price) || 0;
        if (period !== undefined) p.period = String(period).trim();
        if (description !== undefined) p.description = String(description).trim();
        if (features !== undefined) p.features = Array.isArray(features) ? features.filter(Boolean) : [];
        if (order !== undefined) p.order = Number(order) || 0;
        return p;
      });
      sendJson(res, 200, program);
    })
  );

  router.delete(
    "/programs/:id",
    withAuth(["admin"], async (req, res, params) => {
      await db.transact((data) => {
        data.programs = (data.programs || []).filter((p) => p.id !== params.id);
      });
      sendJson(res, 200, { ok: true });
    })
  );
};
