const crypto = require("crypto");
const db = require("../db");
const { sendJson } = require("../lib/http");
const { withAuth } = require("../lib/auth-helpers");

const VALID_STATUSES = ["Оплачено", "Не оплачено", "Частично"];

module.exports = function registerPaymentRoutes(router) {
  router.get(
    "/payments",
    withAuth(["admin", "parent"], async (req, res, params, user) => {
      const data = await db.readAll();
      let payments = data.payments || [];
      const { childId } = req.query || {};

      if (user.role === "parent") {
        const myChildIds = new Set(
          (data.children || []).filter((c) => c.parentUserId === user.id).map((c) => c.id)
        );
        payments = payments.filter((p) => myChildIds.has(p.childId));
      } else if (childId) {
        payments = payments.filter((p) => p.childId === childId);
      }
      sendJson(res, 200, payments);
    })
  );

  router.post(
    "/payments",
    withAuth(["admin"], async (req, res) => {
      const { childId, period, amount, status, note } = req.body || {};
      if (!childId || !period || !status) {
        throw new Error("Укажите ребёнка, период (например 2026-09) и статус оплаты");
      }
      if (!VALID_STATUSES.includes(status)) {
        throw new Error("Недопустимый статус оплаты");
      }
      const record = await db.transact((data) => {
        if (!(data.children || []).some((c) => c.id === childId)) {
          throw new Error("Ребёнок не найден");
        }
        data.payments = data.payments || [];
        let p = data.payments.find((x) => x.childId === childId && x.period === period);
        if (!p) {
          p = { id: crypto.randomUUID(), childId, period };
          data.payments.push(p);
        }
        p.amount = amount || 0;
        p.status = status;
        p.note = note || "";
        p.updatedAt = new Date().toISOString();
        return p;
      });
      sendJson(res, 200, record);
    })
  );

  router.delete(
    "/payments/:id",
    withAuth(["admin"], async (req, res, params) => {
      await db.transact((data) => {
        data.payments = (data.payments || []).filter((p) => p.id !== params.id);
      });
      sendJson(res, 200, { ok: true });
    })
  );
};
