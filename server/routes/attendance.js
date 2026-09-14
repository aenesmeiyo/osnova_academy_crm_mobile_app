const crypto = require("crypto");
const db = require("../db");
const { sendJson } = require("../lib/http");
const { withAuth } = require("../lib/auth-helpers");

function isGroupOwnedByTrainer(data, groupId, trainerId) {
  const g = (data.groups || []).find((x) => x.id === groupId);
  return !!g && g.trainerId === trainerId;
}

module.exports = function registerAttendanceRoutes(router) {
  // Отметки за конкретную группу и дату (для отображения формы отметки).
  router.get(
    "/attendance",
    withAuth(["admin", "trainer"], async (req, res, params, user) => {
      const { groupId, date } = req.query || {};
      if (!groupId || !date) throw new Error("Укажите группу и дату");
      const data = await db.readAll();
      if (user.role === "trainer" && !isGroupOwnedByTrainer(data, groupId, user.id)) {
        return sendJson(res, 403, { error: "Это не ваша группа" });
      }
      const entry = (data.attendance || []).find((a) => a.groupId === groupId && a.date === date);
      sendJson(res, 200, entry ? entry.records : {});
    })
  );

  // История посещаемости группы: список дат с числом присутствующих.
  router.get(
    "/attendance/history",
    withAuth(["admin", "trainer"], async (req, res, params, user) => {
      const { groupId } = req.query || {};
      if (!groupId) throw new Error("Укажите группу");
      const data = await db.readAll();
      if (user.role === "trainer" && !isGroupOwnedByTrainer(data, groupId, user.id)) {
        return sendJson(res, 403, { error: "Это не ваша группа" });
      }
      const total = (data.children || []).filter((c) => c.groupId === groupId).length;
      const entries = (data.attendance || [])
        .filter((a) => a.groupId === groupId)
        .map((a) => ({
          date: a.date,
          present: Object.values(a.records || {}).filter(Boolean).length,
          total,
        }))
        .sort((a, b) => (a.date < b.date ? 1 : -1));
      sendJson(res, 200, entries);
    })
  );

  // Сохранить/обновить отметки за группу и дату.
  router.post(
    "/attendance",
    withAuth(["admin", "trainer"], async (req, res, params, user) => {
      const { groupId, date, records } = req.body || {};
      if (!groupId || !date || !records || typeof records !== "object") {
        throw new Error("Недостаточно данных для сохранения");
      }
      const result = await db.transact((data) => {
        if (user.role === "trainer" && !isGroupOwnedByTrainer(data, groupId, user.id)) {
          throw new Error("Это не ваша группа");
        }
        data.attendance = data.attendance || [];
        let entry = data.attendance.find((a) => a.groupId === groupId && a.date === date);
        if (!entry) {
          entry = {
            id: crypto.randomUUID(),
            groupId,
            date,
            records: {},
          };
          data.attendance.push(entry);
        }
        entry.records = records;
        entry.markedBy = user.id;
        entry.markedAt = new Date().toISOString();
        return entry;
      });
      sendJson(res, 200, result);
    })
  );

  // История посещаемости одного ребёнка — для админа, тренера его группы
  // или родителя этого ребёнка.
  router.get(
    "/attendance/child/:childId",
    withAuth(["admin", "trainer", "parent"], async (req, res, params, user) => {
      const data = await db.readAll();
      const child = (data.children || []).find((c) => c.id === params.childId);
      if (!child) throw new Error("Ребёнок не найден");
      if (user.role === "parent" && child.parentUserId !== user.id) {
        return sendJson(res, 403, { error: "Доступ запрещён" });
      }
      if (user.role === "trainer" && !isGroupOwnedByTrainer(data, child.groupId, user.id)) {
        return sendJson(res, 403, { error: "Доступ запрещён" });
      }
      const entries = (data.attendance || [])
        .filter((a) => a.groupId === child.groupId)
        .map((a) => ({ date: a.date, present: !!(a.records && a.records[child.id]) }))
        .sort((a, b) => (a.date < b.date ? 1 : -1));
      sendJson(res, 200, entries);
    })
  );
};
