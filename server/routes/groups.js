const crypto = require("crypto");
const db = require("../db");
const { sendJson } = require("../lib/http");
const { withAuth } = require("../lib/auth-helpers");

module.exports = function registerGroupRoutes(router) {
  router.get(
    "/groups",
    withAuth(["admin", "trainer", "parent"], async (req, res, params, user) => {
      const data = await db.readAll();
      let groups = data.groups || [];
      if (user.role === "trainer") {
        groups = groups.filter((g) => g.trainerId === user.id);
      } else if (user.role === "parent") {
        const myGroupIds = new Set(
          (data.children || []).filter((c) => c.parentUserId === user.id).map((c) => c.groupId)
        );
        groups = groups.filter((g) => myGroupIds.has(g.id));
      }
      sendJson(res, 200, groups);
    })
  );

  router.post(
    "/groups",
    withAuth(["admin"], async (req, res) => {
      const { name, branchId, trainerId } = req.body || {};
      if (!name || !String(name).trim() || !branchId) {
        throw new Error("Укажите название группы и филиал");
      }
      const group = await db.transact((data) => {
        if (!(data.branches || []).some((b) => b.id === branchId)) {
          throw new Error("Указанный филиал не найден");
        }
        const g = {
          id: crypto.randomUUID(),
          name: String(name).trim(),
          branchId,
          trainerId: trainerId || "",
        };
        data.groups = data.groups || [];
        data.groups.push(g);
        return g;
      });
      sendJson(res, 200, group);
    })
  );

  router.patch(
    "/groups/:id",
    withAuth(["admin"], async (req, res, params) => {
      const { name, branchId, trainerId } = req.body || {};
      const group = await db.transact((data) => {
        const g = (data.groups || []).find((x) => x.id === params.id);
        if (!g) throw new Error("Группа не найдена");
        if (name !== undefined) g.name = String(name).trim();
        if (branchId !== undefined) g.branchId = branchId;
        if (trainerId !== undefined) g.trainerId = trainerId;
        return g;
      });
      sendJson(res, 200, group);
    })
  );

  router.delete(
    "/groups/:id",
    withAuth(["admin"], async (req, res, params) => {
      await db.transact((data) => {
        if ((data.children || []).some((c) => c.groupId === params.id)) {
          throw new Error("В группе ещё есть дети — сначала перенесите их в другую группу");
        }
        data.groups = (data.groups || []).filter((g) => g.id !== params.id);
      });
      sendJson(res, 200, { ok: true });
    })
  );
};
