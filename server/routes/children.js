const db = require("../db");
const { sendJson } = require("../lib/http");
const { withAuth } = require("../lib/auth-helpers");

module.exports = function registerChildrenRoutes(router) {
  router.get(
    "/children",
    withAuth(["admin", "trainer", "parent"], async (req, res, params, user) => {
      const data = await db.readAll();
      let children = data.children || [];
      if (user.role === "parent") {
        children = children.filter((c) => c.parentUserId === user.id);
      } else if (user.role === "trainer") {
        const myGroupIds = new Set(
          (data.groups || []).filter((g) => g.trainerId === user.id).map((g) => g.id)
        );
        children = children.filter((c) => myGroupIds.has(c.groupId));
      }
      sendJson(res, 200, children);
    })
  );

  router.patch(
    "/children/:id",
    withAuth(["admin"], async (req, res, params) => {
      const { fio, dob, gender, phone, groupId, parentUserId } = req.body || {};
      const child = await db.transact((data) => {
        const c = (data.children || []).find((x) => x.id === params.id);
        if (!c) throw new Error("Ребёнок не найден");
        if (groupId !== undefined && groupId && !(data.groups || []).some((g) => g.id === groupId)) {
          throw new Error("Указанная группа не найдена");
        }
        if (
          parentUserId !== undefined &&
          parentUserId &&
          !(data.users || []).some((u) => u.id === parentUserId && u.role === "parent")
        ) {
          throw new Error("Указанный родительский аккаунт не найден");
        }
        if (fio !== undefined) c.fio = fio;
        if (dob !== undefined) c.dob = dob;
        if (gender !== undefined) c.gender = gender;
        if (phone !== undefined) c.phone = phone;
        if (groupId !== undefined) c.groupId = groupId;
        if (parentUserId !== undefined) c.parentUserId = parentUserId;
        return c;
      });
      sendJson(res, 200, child);
    })
  );

  router.delete(
    "/children/:id",
    withAuth(["admin"], async (req, res, params) => {
      await db.transact((data) => {
        data.children = (data.children || []).filter((c) => c.id !== params.id);
      });
      sendJson(res, 200, { ok: true });
    })
  );
};
