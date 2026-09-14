const STATUS_BADGE = {
  "Оплачено": "badge-paid",
  "Не оплачено": "badge-unpaid",
  "Частично": "badge-partial",
};

function periodLabel(period) {
  // period в формате "2026-09"
  const [y, m] = period.split("-");
  const months = ["", "январь", "февраль", "март", "апрель", "май", "июнь", "июль", "август", "сентябрь", "октябрь", "ноябрь", "декабрь"];
  const idx = parseInt(m, 10);
  return `${months[idx] || m} ${y}`;
}

async function init() {
  const user = await requireRole(["parent"]);
  if (!user) return;
  document.getElementById("who").textContent = `${user.fio || user.username} · Родитель`;

  const root = document.getElementById("app-root");

  let children = [];
  try {
    children = await api.get("/children");
  } catch (e) {
    root.innerHTML = `<div class="alert alert-error">Не удалось загрузить данные: ${escapeHtml(e.message)}</div>`;
    return;
  }

  if (children.length === 0) {
    root.innerHTML = '<div class="alert alert-info">К вашему аккаунту пока не привязан ни один ребёнок. Обратитесь к администратору академии.</div>';
    return;
  }

  const [groups, branches, payments] = await Promise.all([
    api.get("/groups"),
    api.get("/branches"),
    api.get("/payments"),
  ]);

  root.innerHTML = children
    .map((child) => renderChildCard(child, groups, branches, payments))
    .join("");

  // подгружаем историю посещаемости отдельно на каждую карточку
  children.forEach((child) => loadAttendanceInto(child.id));
}

function renderChildCard(child, groups, branches, payments) {
  const group = groups.find((g) => g.id === child.groupId);
  const branch = group ? branches.find((b) => b.id === group.branchId) : null;
  const childPayments = payments.filter((p) => p.childId === child.id).sort((a, b) => (a.period < b.period ? 1 : -1));

  return `
    <div class="child-card">
      <div class="child-card-head">
        <h3>${escapeHtml(child.fio)}</h3>
        <div class="sub">${group ? escapeHtml(group.name) : "Группа не назначена"}${branch ? " · " + escapeHtml(branch.name) : ""}</div>
      </div>
      <div class="child-card-body">
        <div class="kv">
          <div class="k">Дата рождения</div><div>${escapeHtml(child.dob || "—")}</div>
          <div class="k">Пол</div><div>${escapeHtml((child.gender || "—").toUpperCase())}</div>
        </div>

        <h4 style="font-size:14px;margin:0 0 10px">Оплата занятий</h4>
        ${
          childPayments.length === 0
            ? '<div class="side-note" style="margin-bottom:18px">Данных об оплате пока нет.</div>'
            : `<table class="simple-table" style="margin-bottom:20px">
                <thead><tr><th>Период</th><th>Сумма</th><th>Статус</th><th>Комментарий</th></tr></thead>
                <tbody>
                  ${childPayments
                    .map(
                      (p) => `
                    <tr>
                      <td>${escapeHtml(periodLabel(p.period))}</td>
                      <td>${p.amount ? p.amount + " ₽" : "—"}</td>
                      <td><span class="badge ${STATUS_BADGE[p.status] || ""}">${escapeHtml(p.status)}</span></td>
                      <td>${escapeHtml(p.note || "—")}</td>
                    </tr>`
                    )
                    .join("")}
                </tbody>
              </table>`
        }

        <h4 style="font-size:14px;margin:0 0 10px">Посещаемость</h4>
        <div id="attendance-${child.id}"><div class="side-note">Загружаем историю…</div></div>
      </div>
    </div>
  `;
}

async function loadAttendanceInto(childId) {
  const box = document.getElementById(`attendance-${childId}`);
  let history = [];
  try {
    history = await api.get(`/attendance/child/${childId}`);
  } catch (e) {
    box.innerHTML = `<div class="side-note">Не удалось загрузить историю посещаемости.</div>`;
    return;
  }
  if (history.length === 0) {
    box.innerHTML = '<div class="side-note">Пока нет отметок о посещаемости.</div>';
    return;
  }
  const presentTotal = history.filter((h) => h.present).length;
  box.innerHTML = `
    <div class="side-note" style="margin-bottom:8px">Посещено ${presentTotal} из ${history.length} занятий</div>
    ${history
      .slice(0, 10)
      .map(
        (h) =>
          `<div class="list-line"><span>${escapeHtml(h.date)}</span><span class="badge ${h.present ? "badge-paid" : "badge-unpaid"}">${h.present ? "Был(а)" : "Не был(а)"}</span></div>`
      )
      .join("")}
  `;
}

init();
