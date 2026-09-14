const ADMIN_STATE = {
  applications: [],
  branches: [],
  groups: [],
  children: [],
  users: [],
  payments: [],
  programs: [],
  currentTab: "applications",
};

const STATUS_LIST = ["Новый", "В работе", "Принят", "Отказ"];
const STATUS_CLASS = {
  "Новый": "badge-new",
  "В работе": "badge-progress",
  "Принят": "badge-accepted",
  "Отказ": "badge-rejected",
};
const PAYMENT_STATUS_LIST = ["Оплачено", "Не оплачено", "Частично"];
const PAYMENT_STATUS_CLASS = {
  "Оплачено": "badge-paid",
  "Не оплачено": "badge-unpaid",
  "Частично": "badge-partial",
};

function branchById(id) { return ADMIN_STATE.branches.find((b) => b.id === id); }
function groupById(id) { return ADMIN_STATE.groups.find((g) => g.id === id); }
function userById(id) { return ADMIN_STATE.users.find((u) => u.id === id); }
// showModal(html) / closeModal() приходят из assets/js/api.js (общие для всех кабинетов)

async function loadAll() {
  const [applications, branches, groups, children, users, payments, programs] = await Promise.all([
    api.get("/applications"),
    api.get("/branches"),
    api.get("/groups"),
    api.get("/children"),
    api.get("/users"),
    api.get("/payments"),
    api.get("/programs"),
  ]);
  ADMIN_STATE.applications = applications;
  ADMIN_STATE.branches = branches;
  ADMIN_STATE.groups = groups;
  ADMIN_STATE.children = children;
  ADMIN_STATE.users = users;
  ADMIN_STATE.payments = payments;
  ADMIN_STATE.programs = programs;
}

async function refreshAndRender() {
  await loadAll();
  renderTab();
}

function switchTab(tab) {
  ADMIN_STATE.currentTab = tab;
  document.querySelectorAll(".app-tab").forEach((btn) => {
    btn.classList.toggle("active", btn.getAttribute("data-tab") === tab);
  });
  renderTab();
}

function renderTab() {
  const root = document.getElementById("tab-content");
  if (ADMIN_STATE.currentTab === "applications") return renderApplicationsTab(root);
  if (ADMIN_STATE.currentTab === "attendance") return renderAttendanceTab(root);
  if (ADMIN_STATE.currentTab === "children") return renderChildrenTab(root);
  if (ADMIN_STATE.currentTab === "pricing") return renderPricingTab(root);
  if (ADMIN_STATE.currentTab === "org") return renderOrgTab(root);
  if (ADMIN_STATE.currentTab === "staff") return renderStaffTab(root);
}

async function init() {
  const user = await requireRole(["admin"]);
  if (!user) return;
  document.getElementById("who").textContent = `${user.fio || user.username} · Администратор`;

  document.querySelectorAll(".app-tab").forEach((btn) => {
    btn.addEventListener("click", () => switchTab(btn.getAttribute("data-tab")));
  });

  try {
    await loadAll();
  } catch (e) {
    document.getElementById("tab-content").innerHTML = `<div class="alert alert-error">Не удалось загрузить данные: ${escapeHtml(e.message)}</div>`;
    return;
  }
  renderTab();
}

/* ================================================================ Заявки */

let applicationsFilter = "Все";
let applicationsSearch = "";

function renderApplicationsTab(root) {
  const filtered = ADMIN_STATE.applications
    .filter((a) => applicationsFilter === "Все" || a.status === applicationsFilter)
    .filter((a) => {
      const q = applicationsSearch.trim().toLowerCase();
      if (!q) return true;
      return (a.parentFio || "").toLowerCase().includes(q) || (a.childFio || "").toLowerCase().includes(q);
    });

  root.innerHTML = `
    <div class="toolbar">
      ${["Все", ...STATUS_LIST]
        .map((s) => `<button class="chip ${applicationsFilter === s ? "active" : ""}" data-filter="${escapeHtml(s)}">${escapeHtml(s)}</button>`)
        .join("")}
      <input type="text" id="app-search" placeholder="Поиск по ФИО…" value="${escapeHtml(applicationsSearch)}" style="max-width:220px;margin-left:auto" />
      <button class="btn btn-outline-dark btn-sm" id="export-csv-btn">Скачать CSV (${filtered.length})</button>
    </div>
    <div id="applications-list">
      ${filtered.length === 0 ? '<div class="empty-state">Заявок не найдено.</div>' : ""}
    </div>
  `;

  document.getElementById("export-csv-btn").addEventListener("click", () => exportApplicationsCsv(filtered));

  root.querySelectorAll("[data-filter]").forEach((btn) => {
    btn.addEventListener("click", () => {
      applicationsFilter = btn.getAttribute("data-filter");
      renderApplicationsTab(root);
    });
  });
  document.getElementById("app-search").addEventListener("input", (e) => {
    applicationsSearch = e.target.value;
    renderApplicationsTab(root);
  });

  const listBox = document.getElementById("applications-list");
  filtered
    .sort((a, b) => b.num - a.num)
    .forEach((app) => {
      listBox.insertAdjacentHTML("beforeend", applicationCardHtml(app));
    });

  filtered.forEach((app) => wireApplicationCard(app));
}

function applicationCardHtml(app) {
  const branch = branchById(app.branchId);
  const group = app.enrolledGroupId ? groupById(app.enrolledGroupId) : null;
  const groupBranch = group ? branchById(group.branchId) : null;

  return `
    <div class="app-card" data-app-id="${app.id}">
      <div class="app-card-head">
        <span class="num display">Заявка № ${app.num}</span>
        <span class="meta">${escapeHtml(formatDate(app.createdAt))}</span>
        <span class="badge ${STATUS_CLASS[app.status] || ""}">${escapeHtml(app.status)}</span>
      </div>
      <table class="row-table">
        <tbody>
          <tr><td class="cat">РОДИТЕЛЬ</td><td class="lbl">ФИО родителя</td><td>${escapeHtml(app.parentFio || "—")}</td></tr>
          <tr><td class="cat" rowspan="3">РЕБЁНОК</td><td class="lbl">ФИО ребёнка</td><td>${escapeHtml(app.childFio || "—")}</td></tr>
          <tr><td class="lbl">Пол ребёнка</td><td>${escapeHtml((app.gender || "—").toUpperCase())}</td></tr>
          <tr><td class="lbl">Дата рождения</td><td>${escapeHtml(app.dob || "—")}</td></tr>
          <tr><td class="cat" rowspan="2">ДАННЫЕ ДЛЯ СВЯЗИ</td><td class="lbl">Телефон</td><td>${escapeHtml(app.phone || "—")}</td></tr>
          <tr><td class="lbl">Почта</td><td>${escapeHtml(app.email || "—")}</td></tr>
          <tr><td class="cat">МЕСТО ЗАНЯТИЙ</td><td class="lbl">Филиал</td><td>${escapeHtml(branch ? branch.name : "—")}</td></tr>
        </tbody>
      </table>
      <div class="card-foot">
        <div class="foot-row">
          <span class="label">Статус</span>
          <select data-role="status" style="max-width:180px">
            ${STATUS_LIST.map((s) => `<option value="${escapeHtml(s)}" ${s === app.status ? "selected" : ""}>${escapeHtml(s)}</option>`).join("")}
          </select>
          <button class="btn btn-outline-dark btn-sm" data-role="copy">Скопировать блок</button>
        </div>
        <div class="foot-row">
          <span class="label">Комментарий</span>
          <textarea data-role="comment" rows="2" style="flex:1;min-width:220px">${escapeHtml(app.comment || "")}</textarea>
          <button class="btn btn-outline-dark btn-sm" data-role="save-comment">Сохранить</button>
        </div>
        ${
          app.status === "Принят"
            ? `<div class="foot-row"><span class="label">Зачислен</span><span style="padding-top:8px;font-size:13.5px">${
                group ? `Группа «${escapeHtml(group.name)}» — ${escapeHtml(groupBranch ? groupBranch.name : "—")}` : "Группа не найдена (возможно, удалена)"
              }</span></div>`
            : `<div class="foot-row"><span class="label">Зачислить</span><button class="btn btn-red btn-sm" data-role="accept">Открыть форму зачисления</button></div>`
        }
      </div>
    </div>
  `;
}

function wireApplicationCard(app) {
  const card = document.querySelector(`[data-app-id="${app.id}"]`);
  if (!card) return;

  card.querySelector('[data-role="status"]').addEventListener("change", async (e) => {
    try {
      await api.patch(`/applications/${app.id}`, { status: e.target.value });
      await refreshAndRender();
    } catch (err) {
      alert(err.message);
    }
  });

  card.querySelector('[data-role="copy"]').addEventListener("click", () => {
    copyApplicationText(app);
  });

  card.querySelector('[data-role="save-comment"]').addEventListener("click", async () => {
    const comment = card.querySelector('[data-role="comment"]').value;
    try {
      await api.patch(`/applications/${app.id}`, { comment });
      const btn = card.querySelector('[data-role="save-comment"]');
      btn.textContent = "Сохранено ✓";
      setTimeout(() => (btn.textContent = "Сохранить"), 1200);
    } catch (err) {
      alert(err.message);
    }
  });

  const acceptBtn = card.querySelector('[data-role="accept"]');
  if (acceptBtn) acceptBtn.addEventListener("click", () => openAcceptModal(app));
}

function csvField(value) {
  const s = String(value == null ? "" : value);
  if (/[",\n;]/.test(s)) {
    return '"' + s.replace(/"/g, '""') + '"';
  }
  return s;
}

function applicationCsvBlock(app) {
  const branch = branchById(app.branchId);
  const rows = [
    [`Заявка № ${app.num}`],
    ["РОДИТЕЛЬ", "ФИО РОДИТЕЛЯ", app.parentFio || "—"],
    ["РЕБЁНОК", "ФИО РЕБЁНКА", app.childFio || "—"],
    ["РЕБЁНОК", "ПОЛ РЕБЁНКА", (app.gender || "—").toUpperCase()],
    ["РЕБЁНОК", "ДАТА РОЖДЕНИЯ", app.dob || "—"],
    ["ДАННЫЕ ДЛЯ СВЯЗИ", "ТЕЛЕФОН", app.phone || "—"],
    ["ДАННЫЕ ДЛЯ СВЯЗИ", "ПОЧТА", app.email || "—"],
    ["МЕСТО ЗАНЯТИЙ", "ФИЛИАЛ", branch ? branch.name : "—"],
    ["", "СТАТУС", app.status],
    ["", "ДАТА ЗАЯВКИ", formatDate(app.createdAt)],
  ];
  if (app.comment) rows.push(["", "КОММЕНТАРИЙ", app.comment]);
  return rows.map((r) => r.map(csvField).join(",")).join("\n");
}

function exportApplicationsCsv(list) {
  if (!list.length) { alert("Нет заявок для экспорта в текущем фильтре."); return; }
  const sorted = list.slice().sort((a, b) => a.num - b.num);
  const blocks = sorted.map(applicationCsvBlock).join("\n\n");
  const csv = "\uFEFF" + blocks + "\n"; // BOM — чтобы Excel правильно показал кириллицу
  const blob = new Blob([csv], { type: "text/csv;charset=utf-8;" });
  const url = URL.createObjectURL(blob);
  const a = document.createElement("a");
  const dateStr = new Date().toISOString().slice(0, 10);
  a.href = url;
  a.download = `zayavki-osnova-${dateStr}.csv`;
  document.body.appendChild(a);
  a.click();
  document.body.removeChild(a);
  URL.revokeObjectURL(url);
}

function copyApplicationText(app) {
  const branch = branchById(app.branchId);
  const lines = [
    `Заявка № ${app.num}`,
    "РОДИТЕЛЬ",
    `ФИО РОДИТЕЛЯ: ${app.parentFio || "—"}`,
    "РЕБЕНОК",
    `ФИО РЕБЕНКА: ${app.childFio || "—"}`,
    `ПОЛ РЕБЕНКА: ${(app.gender || "—").toUpperCase()}`,
    `ДАТА РОЖДЕНИЯ: ${app.dob || "—"}`,
    "ДАННЫЕ ДЛЯ СВЯЗИ",
    `ТЕЛЕФОН: ${app.phone || "—"}`,
    `ПОЧТА: ${app.email || "—"}`,
    "МЕСТО ЗАНЯТИЙ",
    `АДРЕС: ${branch ? branch.name : "—"}`,
  ];
  const text = lines.join("\n");
  if (navigator.clipboard && navigator.clipboard.writeText) {
    navigator.clipboard.writeText(text).catch(() => fallbackCopyText(text));
  } else {
    fallbackCopyText(text);
  }
}
function fallbackCopyText(text) {
  const ta = document.createElement("textarea");
  ta.value = text;
  ta.style.position = "fixed";
  ta.style.opacity = "0";
  document.body.appendChild(ta);
  ta.focus();
  ta.select();
  try { document.execCommand("copy"); } catch (e) {}
  document.body.removeChild(ta);
}

function openAcceptModal(app) {
  const groupsInBranch = ADMIN_STATE.groups.filter((g) => g.branchId === app.branchId);
  const existingParent = ADMIN_STATE.users.find((u) => u.role === "parent" && u.phone === app.phone);

  showModal(`
    <h3 style="margin-top:0">Зачислить заявку № ${app.num}</h3>
    <div id="accept-error"></div>
    <div class="field">
      <label>Группа (в филиале «${escapeHtml(branchById(app.branchId) ? branchById(app.branchId).name : "—")}»)</label>
      <select id="accept-group">
        <option value="">— выберите группу —</option>
        ${groupsInBranch.map((g) => `<option value="${g.id}">${escapeHtml(g.name)}</option>`).join("")}
      </select>
      ${groupsInBranch.length === 0 ? '<div class="side-note">В этом филиале ещё нет групп — создайте её во вкладке «Филиалы и группы».</div>' : ""}
    </div>
    ${
      existingParent
        ? `<div class="alert alert-info">Родитель с телефоном ${escapeHtml(app.phone)} уже имеет аккаунт (<b>${escapeHtml(existingParent.username)}</b>) — ребёнок будет привязан к нему автоматически.</div>`
        : `<label style="display:flex;align-items:center;gap:8px;font-size:13.5px;margin-bottom:12px">
             <input type="checkbox" id="accept-create-account" checked />
             Создать аккаунт родителя для личного кабинета
           </label>
           <div id="accept-account-fields">
             <div class="field">
               <label>Логин родителя</label>
               <input type="text" id="accept-username" value="${suggestUsername(app)}" />
             </div>
             <div class="field">
               <label>Пароль</label>
               <input type="text" id="accept-password" value="${suggestPassword()}" />
             </div>
           </div>`
    }
    <div style="display:flex;gap:10px;justify-content:flex-end;margin-top:18px">
      <button class="btn btn-outline-dark btn-sm" id="accept-cancel">Отмена</button>
      <button class="btn btn-red btn-sm" id="accept-confirm">Зачислить</button>
    </div>
  `);

  document.getElementById("accept-cancel").addEventListener("click", closeModal);

  const createAccountCheckbox = document.getElementById("accept-create-account");
  if (createAccountCheckbox) {
    createAccountCheckbox.addEventListener("change", (e) => {
      document.getElementById("accept-account-fields").style.display = e.target.checked ? "block" : "none";
    });
  }

  document.getElementById("accept-confirm").addEventListener("click", async () => {
    const errorBox = document.getElementById("accept-error");
    errorBox.innerHTML = "";
    const groupId = document.getElementById("accept-group").value;
    if (!groupId) {
      errorBox.innerHTML = '<div class="alert alert-error">Выберите группу.</div>';
      return;
    }
    const payload = { groupId };
    if (!existingParent && createAccountCheckbox && createAccountCheckbox.checked) {
      payload.createParentAccount = true;
      payload.parentUsername = document.getElementById("accept-username").value.trim();
      payload.parentPassword = document.getElementById("accept-password").value;
    }
    try {
      const result = await api.post(`/applications/${app.id}/accept`, payload);
      closeModal();
      if (result.createdAccount) {
        showModal(`
          <h3 style="margin-top:0">Готово!</h3>
          <p>Ребёнок зачислен. Передайте родителю данные для входа в личный кабинет:</p>
          <div class="alert alert-success">
            Логин: <b>${escapeHtml(result.createdAccount.username)}</b><br/>
            Пароль: <b>${escapeHtml(result.createdAccount.password)}</b>
          </div>
          <button class="btn btn-red btn-sm" id="accept-done">Понятно</button>
        `);
        document.getElementById("accept-done").addEventListener("click", closeModal);
      }
      await refreshAndRender();
    } catch (err) {
      errorBox.innerHTML = `<div class="alert alert-error">${escapeHtml(err.message)}</div>`;
    }
  });
}

function suggestUsername(app) {
  const digits = (app.phone || "").replace(/\D/g, "").slice(-6);
  const base = (app.parentFio || "user").split(" ")[0].toLowerCase();
  return translitBase(base) + (digits || "");
}
function suggestPassword() {
  return Math.random().toString(36).slice(-8);
}
function translitBase(s) {
  const map = { а:"a",б:"b",в:"v",г:"g",д:"d",е:"e",ё:"e",ж:"zh",з:"z",и:"i",й:"y",к:"k",л:"l",м:"m",н:"n",о:"o",п:"p",р:"r",с:"s",т:"t",у:"u",ф:"f",х:"h",ц:"c",ч:"ch",ш:"sh",щ:"sch",ъ:"",ы:"y",ь:"",э:"e",ю:"yu",я:"ya" };
  return s.toLowerCase().split("").map((ch) => map[ch] !== undefined ? map[ch] : ch).join("").replace(/[^a-z0-9]/g, "");
}

/* ================================================================ Посещаемость (админ) */

let attendanceSelectedBranch = null;
let attendanceSelectedGroup = null;

function renderAttendanceTab(root) {
  if (!attendanceSelectedBranch && ADMIN_STATE.branches[0]) {
    attendanceSelectedBranch = ADMIN_STATE.branches[0].id;
  }
  const groupsInBranch = ADMIN_STATE.groups.filter((g) => g.branchId === attendanceSelectedBranch);
  if (!groupsInBranch.some((g) => g.id === attendanceSelectedGroup)) {
    attendanceSelectedGroup = groupsInBranch[0] ? groupsInBranch[0].id : null;
  }

  root.innerHTML = `
    <div class="toolbar">
      <select id="att-branch-select" style="max-width:340px">
        ${ADMIN_STATE.branches.map((b) => `<option value="${b.id}" ${b.id === attendanceSelectedBranch ? "selected" : ""}>${escapeHtml(b.name)}</option>`).join("")}
      </select>
      <select id="att-group-select" style="max-width:240px">
        ${groupsInBranch.map((g) => `<option value="${g.id}" ${g.id === attendanceSelectedGroup ? "selected" : ""}>${escapeHtml(g.name)}</option>`).join("")}
      </select>
    </div>
    <div id="admin-attendance-editor"></div>
  `;

  document.getElementById("att-branch-select").addEventListener("change", (e) => {
    attendanceSelectedBranch = e.target.value;
    attendanceSelectedGroup = null;
    renderAttendanceTab(root);
  });
  document.getElementById("att-group-select").addEventListener("change", (e) => {
    attendanceSelectedGroup = e.target.value;
    renderAdminAttendanceEditor();
  });

  if (!attendanceSelectedGroup) {
    document.getElementById("admin-attendance-editor").innerHTML =
      '<div class="empty-state">В этом филиале пока нет групп. Создайте группу во вкладке «Филиалы и группы».</div>';
    return;
  }
  renderAdminAttendanceEditor();
}

function adminTodayIso() {
  return new Date().toISOString().slice(0, 10);
}

function renderAdminAttendanceEditor() {
  const container = document.getElementById("admin-attendance-editor");
  const group = groupById(attendanceSelectedGroup);
  const branch = group ? branchById(group.branchId) : null;
  const roster = ADMIN_STATE.children.filter((c) => c.groupId === attendanceSelectedGroup);
  const date = container.dataset.date || adminTodayIso();

  container.innerHTML = `
    <div class="panel">
      <div style="display:flex;justify-content:space-between;align-items:center;flex-wrap:wrap;gap:10px;margin-bottom:14px">
        <div>
          <h3 style="font-size:17px;margin:0 0 2px">${escapeHtml(group.name)}</h3>
          <div class="side-note">${escapeHtml(branch ? branch.name : "")}</div>
        </div>
        <div class="field" style="margin:0">
          <input type="date" id="admin-att-date" value="${date}" max="${adminTodayIso()}" />
        </div>
      </div>
      <div id="admin-roster-box"></div>
      <div id="admin-history-box" style="margin-top:20px"></div>
    </div>
  `;

  document.getElementById("admin-att-date").addEventListener("change", (e) => {
    container.dataset.date = e.target.value;
    loadAdminRoster(attendanceSelectedGroup, e.target.value, roster);
  });

  loadAdminRoster(attendanceSelectedGroup, date, roster);
  loadAdminHistory(attendanceSelectedGroup, roster.length);
}

async function loadAdminRoster(groupId, date, roster) {
  const box = document.getElementById("admin-roster-box");
  if (roster.length === 0) {
    box.innerHTML = '<div class="empty-state">В этой группе пока нет детей.</div>';
    return;
  }
  box.innerHTML = '<div class="empty-state">Загружаем отметки…</div>';
  let saved = {};
  try {
    saved = await api.get(`/attendance?groupId=${encodeURIComponent(groupId)}&date=${encodeURIComponent(date)}`);
  } catch (e) {
    saved = {};
  }
  const draft = { ...saved };

  function renderRoster() {
    const presentCount = Object.values(draft).filter(Boolean).length;
    box.innerHTML = `
      <table class="simple-table">
        <thead><tr><th>Ребёнок</th><th>Телефон родителя</th><th style="text-align:right">Отметка</th></tr></thead>
        <tbody>
          ${roster
            .map(
              (c) => `
            <tr>
              <td>${escapeHtml(c.fio)}</td>
              <td>${escapeHtml(c.phone || "—")}</td>
              <td style="text-align:right">
                <span class="present-toggle ${draft[c.id] ? "on" : "off"}" data-child="${c.id}">${draft[c.id] ? "Был(а)" : "Не был(а)"}</span>
              </td>
            </tr>`
            )
            .join("")}
        </tbody>
      </table>
      <div style="display:flex;justify-content:space-between;align-items:center;margin-top:14px">
        <span class="side-note">Отмечено присутствующих: ${presentCount} из ${roster.length}</span>
        <button class="btn btn-red btn-sm" id="admin-save-attendance-btn">Сохранить посещаемость</button>
      </div>
    `;
    box.querySelectorAll("[data-child]").forEach((el) => {
      el.addEventListener("click", () => {
        const id = el.getAttribute("data-child");
        draft[id] = !draft[id];
        renderRoster();
      });
    });
    document.getElementById("admin-save-attendance-btn").addEventListener("click", async () => {
      const btn = document.getElementById("admin-save-attendance-btn");
      btn.disabled = true;
      btn.textContent = "Сохраняем…";
      try {
        await api.post("/attendance", { groupId, date, records: draft });
        btn.textContent = "Сохранено ✓";
        loadAdminHistory(groupId, roster.length);
        setTimeout(() => { btn.disabled = false; btn.textContent = "Сохранить посещаемость"; }, 1200);
      } catch (e) {
        alert(e.message);
        btn.disabled = false;
        btn.textContent = "Сохранить посещаемость";
      }
    });
  }
  renderRoster();
}

async function loadAdminHistory(groupId, total) {
  const box = document.getElementById("admin-history-box");
  let history = [];
  try {
    history = await api.get(`/attendance/history?groupId=${encodeURIComponent(groupId)}`);
  } catch (e) {
    box.innerHTML = "";
    return;
  }
  if (history.length === 0) { box.innerHTML = ""; return; }
  box.innerHTML = `
    <div class="side-note" style="margin-bottom:6px">Последние занятия</div>
    ${history.slice(0, 8).map((h) => `<div class="list-line"><span>${escapeHtml(h.date)}</span><span>${h.present} / ${h.total}</span></div>`).join("")}
  `;
}

/* ================================================================ Дети и оплата */

let childrenOpenId = null;

function currentPeriod() {
  const d = new Date();
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, "0")}`;
}
function periodLabelAdmin(period) {
  const [y, m] = period.split("-");
  const months = ["", "январь", "февраль", "март", "апрель", "май", "июнь", "июль", "август", "сентябрь", "октябрь", "ноябрь", "декабрь"];
  return `${months[parseInt(m, 10)] || m} ${y}`;
}

function renderChildrenTab(root) {
  if (ADMIN_STATE.children.length === 0) {
    root.innerHTML = '<div class="empty-state">Пока нет ни одного ребёнка. Зачислите заявку во вкладке «Заявки».</div>';
    return;
  }

  root.innerHTML = `<div id="children-list"></div>`;
  const list = document.getElementById("children-list");

  ADMIN_STATE.children.forEach((child) => {
    const group = groupById(child.groupId);
    const branch = group ? branchById(group.branchId) : null;
    const parent = child.parentUserId ? userById(child.parentUserId) : null;
    const isOpen = childrenOpenId === child.id;
    const childPayments = ADMIN_STATE.payments.filter((p) => p.childId === child.id).sort((a, b) => (a.period < b.period ? 1 : -1));

    const card = document.createElement("div");
    card.className = "app-card";
    card.innerHTML = `
      <div class="app-card-head">
        <span class="num display" style="font-size:15px">${escapeHtml(child.fio)}</span>
        <span class="meta">${group ? escapeHtml(group.name) : "без группы"}${branch ? " · " + escapeHtml(branch.name) : ""}</span>
      </div>
      <div class="card-foot">
        <div class="foot-row">
          <span class="label">Родитель</span>
          <span style="padding-top:8px;font-size:13.5px">${escapeHtml(child.parentFio || "—")}${parent ? ` — аккаунт <b>${escapeHtml(parent.username)}</b>` : " — аккаунт не создан"}</span>
        </div>
        <div class="foot-row">
          <span class="label">Телефон</span>
          <span style="padding-top:8px;font-size:13.5px">${escapeHtml(child.phone || "—")}</span>
        </div>
        <div class="foot-row">
          <button class="btn btn-outline-dark btn-sm" data-role="toggle-payments">${isOpen ? "Скрыть оплату" : "Оплата и посещаемость"}</button>
        </div>
        ${isOpen ? `
          <div style="margin-top:14px">
            <h4 style="font-size:13.5px;margin:0 0 8px">Оплата по месяцам</h4>
            ${childPayments.length ? `
              <table class="simple-table" style="margin-bottom:14px">
                <thead><tr><th>Период</th><th>Сумма</th><th>Статус</th><th>Комментарий</th></tr></thead>
                <tbody>
                  ${childPayments.map((p) => `
                    <tr>
                      <td>${escapeHtml(periodLabelAdmin(p.period))}</td>
                      <td>${p.amount ? p.amount + " ₽" : "—"}</td>
                      <td><span class="badge ${PAYMENT_STATUS_CLASS[p.status] || ""}">${escapeHtml(p.status)}</span></td>
                      <td>${escapeHtml(p.note || "—")}</td>
                    </tr>`).join("")}
                </tbody>
              </table>` : '<div class="side-note" style="margin-bottom:14px">Оплат ещё не зафиксировано.</div>'}
            <button class="btn btn-red btn-sm" data-role="add-payment">Добавить / изменить оплату</button>

            <h4 style="font-size:13.5px;margin:18px 0 8px">Посещаемость</h4>
            <div data-role="attendance-history"><div class="side-note">Загружаем…</div></div>
          </div>
        ` : ""}
      </div>
    `;
    list.appendChild(card);

    card.querySelector('[data-role="toggle-payments"]').addEventListener("click", () => {
      childrenOpenId = isOpen ? null : child.id;
      renderChildrenTab(root);
    });

    const addPaymentBtn = card.querySelector('[data-role="add-payment"]');
    if (addPaymentBtn) addPaymentBtn.addEventListener("click", () => openPaymentModal(child));

    if (isOpen) {
      loadChildAttendanceHistory(child.id, card.querySelector('[data-role="attendance-history"]'));
    }
  });
}

async function loadChildAttendanceHistory(childId, box) {
  let history = [];
  try {
    history = await api.get(`/attendance/child/${childId}`);
  } catch (e) {
    box.innerHTML = '<div class="side-note">Не удалось загрузить.</div>';
    return;
  }
  if (history.length === 0) {
    box.innerHTML = '<div class="side-note">Пока нет отметок о посещаемости.</div>';
    return;
  }
  const presentTotal = history.filter((h) => h.present).length;
  box.innerHTML = `
    <div class="side-note" style="margin-bottom:8px">Посещено ${presentTotal} из ${history.length} занятий</div>
    ${history.slice(0, 10).map((h) => `<div class="list-line"><span>${escapeHtml(h.date)}</span><span class="badge ${h.present ? "badge-paid" : "badge-unpaid"}">${h.present ? "Был(а)" : "Не был(а)"}</span></div>`).join("")}
  `;
}

function openPaymentModal(child) {
  const existing = ADMIN_STATE.payments.find((p) => p.childId === child.id && p.period === currentPeriod());
  showModal(`
    <h3 style="margin-top:0">Оплата — ${escapeHtml(child.fio)}</h3>
    <div id="payment-error"></div>
    <div class="field">
      <label>Период (год-месяц)</label>
      <input type="month" id="payment-period" value="${existing ? existing.period : currentPeriod()}" />
    </div>
    <div class="field">
      <label>Сумма, ₽</label>
      <input type="number" id="payment-amount" value="${existing ? existing.amount : ""}" min="0" />
    </div>
    <div class="field">
      <label>Статус</label>
      <select id="payment-status">
        ${PAYMENT_STATUS_LIST.map((s) => `<option value="${s}" ${existing && existing.status === s ? "selected" : ""}>${s}</option>`).join("")}
      </select>
    </div>
    <div class="field">
      <label>Комментарий</label>
      <input type="text" id="payment-note" value="${existing ? escapeHtml(existing.note || "") : ""}" placeholder="напр. «наличными»" />
    </div>
    <div style="display:flex;gap:10px;justify-content:flex-end;margin-top:18px">
      <button class="btn btn-outline-dark btn-sm" id="payment-cancel">Отмена</button>
      <button class="btn btn-red btn-sm" id="payment-save">Сохранить</button>
    </div>
  `);
  document.getElementById("payment-cancel").addEventListener("click", closeModal);
  document.getElementById("payment-save").addEventListener("click", async () => {
    const errorBox = document.getElementById("payment-error");
    const period = document.getElementById("payment-period").value;
    const amount = parseFloat(document.getElementById("payment-amount").value) || 0;
    const status = document.getElementById("payment-status").value;
    const note = document.getElementById("payment-note").value.trim();
    if (!period) {
      errorBox.innerHTML = '<div class="alert alert-error">Укажите период.</div>';
      return;
    }
    try {
      await api.post("/payments", { childId: child.id, period, amount, status, note });
      closeModal();
      await refreshAndRender();
    } catch (err) {
      errorBox.innerHTML = `<div class="alert alert-error">${escapeHtml(err.message)}</div>`;
    }
  });
}

/* ================================================================ Цены и программы */

function renderPricingTab(root) {
  const programs = ADMIN_STATE.programs.slice().sort((a, b) => (a.order || 0) - (b.order || 0));

  root.innerHTML = `
    <div class="toolbar">
      <span class="side-note">Эти карточки родители видят на сайте в разделе «Цены».</span>
      <button class="btn btn-red btn-sm" id="add-program-btn" style="margin-left:auto">+ Добавить программу</button>
    </div>
    <div id="programs-list"></div>
  `;

  document.getElementById("add-program-btn").addEventListener("click", () => openProgramModal(null));

  const list = document.getElementById("programs-list");
  if (programs.length === 0) {
    list.innerHTML = '<div class="empty-state">Программ пока нет — добавьте первую.</div>';
    return;
  }

  programs.forEach((p, idx) => {
    const card = document.createElement("div");
    card.className = "app-card";
    card.innerHTML = `
      <div class="app-card-head">
        <span class="num display" style="font-size:15px">${escapeHtml(p.title)}</span>
        <span class="meta">${escapeHtml(p.ageRange || "")}</span>
      </div>
      <div class="card-foot">
        <div class="foot-row">
          <span class="label">Цена</span>
          <span style="padding-top:8px;font-size:15px;font-weight:700">${p.price ? p.price + " ₽" : "—"} <span style="font-weight:400;color:var(--muted);font-size:13px">${escapeHtml(p.period || "")}</span></span>
        </div>
        ${p.description ? `<div class="foot-row"><span class="label">Описание</span><span style="padding-top:8px;font-size:13.5px">${escapeHtml(p.description)}</span></div>` : ""}
        ${p.features && p.features.length ? `<div class="foot-row"><span class="label">Входит</span><span style="padding-top:8px;font-size:13.5px">${p.features.map(escapeHtml).join(" · ")}</span></div>` : ""}
        <div class="foot-row">
          <span class="label">Порядок</span>
          <button class="btn btn-outline-dark btn-sm" data-role="move-up" ${idx === 0 ? "disabled" : ""}>▲ Выше</button>
          <button class="btn btn-outline-dark btn-sm" data-role="move-down" ${idx === programs.length - 1 ? "disabled" : ""}>▼ Ниже</button>
          <button class="btn btn-outline-dark btn-sm" data-role="edit-program" style="margin-left:auto">Изменить</button>
          <button class="btn btn-outline-dark btn-sm" data-role="del-program">Удалить</button>
        </div>
      </div>
    `;
    card.querySelector('[data-role="edit-program"]').addEventListener("click", () => openProgramModal(p));
    card.querySelector('[data-role="del-program"]').addEventListener("click", async () => {
      if (!confirm(`Удалить программу «${p.title}»?`)) return;
      try {
        await api.del(`/programs/${p.id}`);
        await refreshAndRender();
      } catch (e) { alert(e.message); }
    });
    const upBtn = card.querySelector('[data-role="move-up"]');
    const downBtn = card.querySelector('[data-role="move-down"]');
    if (!upBtn.disabled) {
      upBtn.addEventListener("click", async () => {
        const other = programs[idx - 1];
        try {
          await Promise.all([
            api.patch(`/programs/${p.id}`, { order: other.order }),
            api.patch(`/programs/${other.id}`, { order: p.order }),
          ]);
          await refreshAndRender();
        } catch (e) { alert(e.message); }
      });
    }
    if (!downBtn.disabled) {
      downBtn.addEventListener("click", async () => {
        const other = programs[idx + 1];
        try {
          await Promise.all([
            api.patch(`/programs/${p.id}`, { order: other.order }),
            api.patch(`/programs/${other.id}`, { order: p.order }),
          ]);
          await refreshAndRender();
        } catch (e) { alert(e.message); }
      });
    }
    list.appendChild(card);
  });
}

function openProgramModal(program) {
  const isNew = !program;
  let title = program ? program.title : "";
  let ageRange = program ? program.ageRange : "";
  let price = program ? program.price : "";
  let period = program ? program.period : "в месяц";
  let description = program ? program.description : "";
  let features = program && program.features ? program.features.slice() : [];

  function renderBody() {
    showModal(`
      <h3 style="margin-top:0">${isNew ? "Новая программа" : "Изменить программу"}</h3>
      <div id="prog-error"></div>
      <div class="field"><label>Название</label><input type="text" id="prog-title" value="${escapeHtml(title)}" placeholder="напр. Юниоры" /></div>
      <div class="grid-2">
        <div class="field"><label>Возраст</label><input type="text" id="prog-age" value="${escapeHtml(ageRange)}" placeholder="напр. 7–10 лет" /></div>
        <div class="field"><label>Цена, ₽</label><input type="number" id="prog-price" value="${price}" min="0" /></div>
      </div>
      <div class="field"><label>Период оплаты</label><input type="text" id="prog-period" value="${escapeHtml(period)}" /></div>
      <div class="field"><label>Короткое описание</label><textarea id="prog-desc" rows="2">${escapeHtml(description)}</textarea></div>
      <div class="field">
        <label>Что входит</label>
        <div id="prog-features"></div>
        <button class="btn btn-outline-dark btn-sm" id="prog-add-feature" style="margin-top:6px">+ Добавить пункт</button>
      </div>
      <div style="display:flex;gap:10px;justify-content:flex-end;margin-top:18px">
        <button class="btn btn-outline-dark btn-sm" id="prog-cancel">Отмена</button>
        <button class="btn btn-red btn-sm" id="prog-save">Сохранить</button>
      </div>
    `, { maxWidth: "560px" });

    document.getElementById("prog-title").addEventListener("input", (e) => (title = e.target.value));
    document.getElementById("prog-age").addEventListener("input", (e) => (ageRange = e.target.value));
    document.getElementById("prog-price").addEventListener("input", (e) => (price = e.target.value));
    document.getElementById("prog-period").addEventListener("input", (e) => (period = e.target.value));
    document.getElementById("prog-desc").addEventListener("input", (e) => (description = e.target.value));

    const featBox = document.getElementById("prog-features");
    featBox.innerHTML = features
      .map(
        (f, i) => `
      <div style="display:flex;gap:8px;margin-bottom:6px">
        <input type="text" data-feature="${i}" value="${escapeHtml(f)}" style="flex:1" />
        <button class="btn btn-outline-dark btn-sm" data-role="del-feature" data-i="${i}">✕</button>
      </div>`
      )
      .join("");
    featBox.querySelectorAll("[data-feature]").forEach((el) => {
      el.addEventListener("input", (e) => { features[+el.getAttribute("data-feature")] = e.target.value; });
    });
    featBox.querySelectorAll('[data-role="del-feature"]').forEach((el) => {
      el.addEventListener("click", () => {
        features.splice(+el.getAttribute("data-i"), 1);
        renderBody();
      });
    });
    document.getElementById("prog-add-feature").addEventListener("click", () => {
      features.push("");
      renderBody();
    });
    document.getElementById("prog-cancel").addEventListener("click", closeModal);
    document.getElementById("prog-save").addEventListener("click", async () => {
      const errorBox = document.getElementById("prog-error");
      if (!title.trim()) {
        errorBox.innerHTML = '<div class="alert alert-error">Укажите название программы.</div>';
        return;
      }
      const payload = {
        title: title.trim(),
        ageRange: ageRange.trim(),
        price: parseFloat(price) || 0,
        period: period.trim(),
        description: description.trim(),
        features: features.filter((f) => f && f.trim()),
      };
      try {
        if (isNew) {
          await api.post("/programs", payload);
        } else {
          await api.patch(`/programs/${program.id}`, payload);
        }
        closeModal();
        await refreshAndRender();
      } catch (err) {
        errorBox.innerHTML = `<div class="alert alert-error">${escapeHtml(err.message)}</div>`;
      }
    });
  }

  renderBody();
}

/* ================================================================ Филиалы и группы */

let orgOpenGroupId = null;

function renderOrgTab(root) {
  const trainers = ADMIN_STATE.users.filter((u) => u.role === "trainer");

  root.innerHTML = `
    <div class="two-col">
      <div class="panel">
        <h3 style="font-size:16px;margin-top:0">Филиалы</h3>
        <div id="branches-list"></div>
        <div style="margin-top:14px">
          <div class="field"><label>Название филиала</label><input type="text" id="new-branch-title" placeholder="напр. ФИЛИАЛ МБОУ СОШ №5" /></div>
          <div class="field"><label>Адрес</label><input type="text" id="new-branch-location" placeholder="напр. г. Видное, ул. Ленина, 5" /></div>
          <div class="field"><label>Расписание</label><textarea id="new-branch-schedule" rows="2" placeholder="Вторник/четверг: 1 группа 16:00-17:00"></textarea></div>
          <button class="btn btn-red btn-sm" id="add-branch-btn">Добавить филиал</button>
        </div>
      </div>

      <div class="panel">
        <h3 style="font-size:16px;margin-top:0">Группы</h3>
        <div id="groups-list"></div>
        <div style="margin-top:14px">
          <div class="field"><label>Название группы</label><input type="text" id="new-group-name" placeholder="напр. Дошкольники 6-7 лет" /></div>
          <div class="field">
            <label>Филиал</label>
            <select id="new-group-branch">
              ${ADMIN_STATE.branches.map((b) => `<option value="${b.id}">${escapeHtml(b.name)}</option>`).join("")}
            </select>
          </div>
          <div class="field">
            <label>Тренер</label>
            <select id="new-group-trainer">
              <option value="">— без тренера —</option>
              ${trainers.map((t) => `<option value="${t.id}">${escapeHtml(t.fio || t.username)} (${escapeHtml(t.username)})</option>`).join("")}
            </select>
          </div>
          <button class="btn btn-red btn-sm" id="add-group-btn">Добавить группу</button>
        </div>
      </div>
    </div>
  `;

  const branchesList = document.getElementById("branches-list");
  if (ADMIN_STATE.branches.length === 0) {
    branchesList.innerHTML = '<div class="side-note">Филиалов пока нет.</div>';
  }
  ADMIN_STATE.branches.forEach((b) => {
    const row = document.createElement("div");
    row.className = "list-line";
    row.innerHTML = `
      <span>${escapeHtml(b.name)}</span>
      <span style="display:flex;gap:6px;flex-shrink:0">
        <button class="btn btn-outline-dark btn-sm" data-role="edit-schedule">Расписание</button>
        <button class="btn btn-outline-dark btn-sm" data-role="del-branch">Удалить</button>
      </span>
    `;
    row.querySelector("[data-role=edit-schedule]").addEventListener("click", () => openBranchScheduleModal(b));
    row.querySelector("[data-role=del-branch]").addEventListener("click", async () => {
      if (!confirm(`Удалить филиал «${b.name}»?`)) return;
      try {
        await api.del(`/branches/${b.id}`);
        await refreshAndRender();
      } catch (e) { alert(e.message); }
    });
    branchesList.appendChild(row);
  });

  const groupsList = document.getElementById("groups-list");
  if (ADMIN_STATE.groups.length === 0) {
    groupsList.innerHTML = '<div class="side-note">Групп пока нет.</div>';
  }
  ADMIN_STATE.groups.forEach((g) => {
    const branch = branchById(g.branchId);
    const trainer = g.trainerId ? userById(g.trainerId) : null;
    const roster = ADMIN_STATE.children.filter((c) => c.groupId === g.id);
    const isOpen = orgOpenGroupId === g.id;

    const wrap = document.createElement("div");
    wrap.style.borderBottom = "1px solid var(--line)";
    wrap.style.paddingBottom = "8px";
    wrap.style.marginBottom = "8px";
    wrap.innerHTML = `
      <div class="list-line" style="border-bottom:none">
        <span>
          <b>${escapeHtml(g.name)}</b> — ${escapeHtml(branch ? branch.name : "—")}<br/>
          <span class="side-note">Тренер: ${trainer ? escapeHtml(trainer.fio || trainer.username) : "не назначен"} · детей: ${roster.length}</span>
        </span>
        <span style="display:flex;gap:6px;flex-shrink:0">
          <button class="btn btn-outline-dark btn-sm" data-role="edit-group">Изменить</button>
          <button class="btn btn-outline-dark btn-sm" data-role="toggle-roster">${isOpen ? "Скрыть" : "Список детей"}</button>
          <button class="btn btn-outline-dark btn-sm" data-role="del-group">Удалить</button>
        </span>
      </div>
      ${isOpen ? `<div style="padding-left:8px">${
        roster.length === 0
          ? '<div class="side-note">Список пуст.</div>'
          : roster.map((c) => `<div class="list-line"><span>${escapeHtml(c.fio)}</span></div>`).join("")
      }</div>` : ""}
    `;
    wrap.querySelector("[data-role=edit-group]").addEventListener("click", () => openEditGroupModal(g));
    wrap.querySelector("[data-role=toggle-roster]").addEventListener("click", () => {
      orgOpenGroupId = isOpen ? null : g.id;
      renderOrgTab(root);
    });
    wrap.querySelector("[data-role=del-group]").addEventListener("click", async () => {
      if (!confirm(`Удалить группу «${g.name}»?`)) return;
      try {
        await api.del(`/groups/${g.id}`);
        await refreshAndRender();
      } catch (e) { alert(e.message); }
    });
    groupsList.appendChild(wrap);
  });

  document.getElementById("add-branch-btn").addEventListener("click", async () => {
    const title = document.getElementById("new-branch-title").value.trim();
    const location = document.getElementById("new-branch-location").value.trim();
    const schedule = document.getElementById("new-branch-schedule").value.trim();
    if (!title) { alert("Укажите название филиала"); return; }
    try {
      await api.post("/branches", { title, location, schedule });
      await refreshAndRender();
    } catch (e) { alert(e.message); }
  });

  document.getElementById("add-group-btn").addEventListener("click", async () => {
    const name = document.getElementById("new-group-name").value.trim();
    const branchId = document.getElementById("new-group-branch").value;
    const trainerId = document.getElementById("new-group-trainer").value;
    if (!name || !branchId) { alert("Укажите название группы и филиал"); return; }
    try {
      await api.post("/groups", { name, branchId, trainerId });
      await refreshAndRender();
    } catch (e) { alert(e.message); }
  });
}

function openEditGroupModal(group) {
  const trainers = ADMIN_STATE.users.filter((u) => u.role === "trainer");
  showModal(`
    <h3 style="margin-top:0">Изменить группу</h3>
    <div id="edit-group-error"></div>
    <div class="field"><label>Название группы</label><input type="text" id="eg-name" value="${escapeHtml(group.name)}" /></div>
    <div class="field">
      <label>Филиал</label>
      <select id="eg-branch">
        ${ADMIN_STATE.branches.map((b) => `<option value="${b.id}" ${b.id === group.branchId ? "selected" : ""}>${escapeHtml(b.name)}</option>`).join("")}
      </select>
    </div>
    <div class="field">
      <label>Тренер</label>
      <select id="eg-trainer">
        <option value="" ${!group.trainerId ? "selected" : ""}>— без тренера —</option>
        ${trainers.map((t) => `<option value="${t.id}" ${t.id === group.trainerId ? "selected" : ""}>${escapeHtml(t.fio || t.username)} (${escapeHtml(t.username)})</option>`).join("")}
      </select>
    </div>
    <div style="display:flex;gap:10px;justify-content:flex-end;margin-top:18px">
      <button class="btn btn-outline-dark btn-sm" id="eg-cancel">Отмена</button>
      <button class="btn btn-red btn-sm" id="eg-save">Сохранить</button>
    </div>
  `);
  document.getElementById("eg-cancel").addEventListener("click", closeModal);
  document.getElementById("eg-save").addEventListener("click", async () => {
    const errorBox = document.getElementById("edit-group-error");
    const name = document.getElementById("eg-name").value.trim();
    const branchId = document.getElementById("eg-branch").value;
    const trainerId = document.getElementById("eg-trainer").value;
    if (!name) {
      errorBox.innerHTML = '<div class="alert alert-error">Укажите название группы.</div>';
      return;
    }
    try {
      await api.patch(`/groups/${group.id}`, { name, branchId, trainerId });
      closeModal();
      await refreshAndRender();
    } catch (err) {
      errorBox.innerHTML = `<div class="alert alert-error">${escapeHtml(err.message)}</div>`;
    }
  });
}

/* ---------------- редактор расписания филиала ---------------- */

// "Вторник/четверг\n2 группа - 14:05-15:05\n3 группа - 15:10-16:10"
// -> [{ days: "Вторник/четверг", slots: [{label:"2 группа", start:"14:05", end:"15:05"}, ...] }, ...]
function parseScheduleText(text) {
  const lines = String(text || "").split("\n").map((l) => l.trim());
  const slotRe = /^(.+?)\s*-\s*(\d{1,2}:\d{2})\s*-\s*(\d{1,2}:\d{2})$/;
  const blocks = [];
  let current = null;
  lines.forEach((line) => {
    if (!line) return;
    const m = line.match(slotRe);
    if (m && current) {
      current.slots.push({ label: m[1].trim(), start: m[2], end: m[3] });
    } else {
      current = { days: line, slots: [] };
      blocks.push(current);
    }
  });
  if (blocks.length === 0) blocks.push({ days: "", slots: [] });
  return blocks;
}

function serializeSchedule(blocks) {
  return blocks
    .map((b) => {
      const slotLines = b.slots
        .filter((s) => s.label && s.start && s.end)
        .map((s) => `${s.label} - ${s.start}-${s.end}`);
      return [b.days.trim(), ...slotLines].filter(Boolean).join("\n");
    })
    .filter(Boolean)
    .join("\n");
}

function openBranchScheduleModal(branch) {
  let blocks = parseScheduleText(branch.schedule);
  let title = branch.title;
  let location = branch.location;

  function renderBody() {
    showModal(`
      <h3 style="margin-top:0">Расписание — ${escapeHtml(branch.name)}</h3>
      <div id="sched-error"></div>
      <div class="grid-2">
        <div class="field"><label>Название филиала</label><input type="text" id="sched-title" value="${escapeHtml(title)}" /></div>
        <div class="field"><label>Адрес</label><input type="text" id="sched-location" value="${escapeHtml(location)}" /></div>
      </div>
      <div id="sched-blocks"></div>
      <button class="btn btn-outline-dark btn-sm" id="sched-add-block" style="margin-top:6px">+ Добавить дни занятий</button>
      <div style="display:flex;gap:10px;justify-content:flex-end;margin-top:20px">
        <button class="btn btn-outline-dark btn-sm" id="sched-cancel">Отмена</button>
        <button class="btn btn-red btn-sm" id="sched-save">Сохранить</button>
      </div>
    `, { maxWidth: "640px" });

    const blocksBox = document.getElementById("sched-blocks");
    blocksBox.innerHTML = blocks
      .map(
        (b, bi) => `
      <div style="border:1px solid var(--line);padding:12px;margin-top:12px">
        <div style="display:flex;gap:8px;align-items:center;margin-bottom:8px">
          <input type="text" data-days="${bi}" value="${escapeHtml(b.days)}" placeholder="напр. Вторник/четверг" style="flex:1" />
          <button class="btn btn-outline-dark btn-sm" data-role="del-block" data-bi="${bi}">Удалить дни</button>
        </div>
        ${b.slots
          .map(
            (s, si) => `
          <div style="display:flex;gap:8px;align-items:center;margin-bottom:6px">
            <input type="text" data-slot-label="${bi}:${si}" value="${escapeHtml(s.label)}" placeholder="напр. 1 группа" style="flex:1" />
            <input type="time" data-slot-start="${bi}:${si}" value="${escapeHtml(s.start)}" style="width:120px" />
            <span style="color:var(--muted)">—</span>
            <input type="time" data-slot-end="${bi}:${si}" value="${escapeHtml(s.end)}" style="width:120px" />
            <button class="btn btn-outline-dark btn-sm" data-role="del-slot" data-bi="${bi}" data-si="${si}">✕</button>
          </div>`
          )
          .join("")}
        <button class="btn btn-outline-dark btn-sm" data-role="add-slot" data-bi="${bi}" style="margin-top:4px">+ Время</button>
      </div>
    `
      )
      .join("");

    // сохраняем текст полей при перерисовке, чтобы не терять фокус/значения
    document.getElementById("sched-title").addEventListener("input", (e) => (title = e.target.value));
    document.getElementById("sched-location").addEventListener("input", (e) => (location = e.target.value));

    blocksBox.querySelectorAll("[data-days]").forEach((el) => {
      el.addEventListener("input", (e) => { blocks[+el.getAttribute("data-days")].days = e.target.value; });
    });
    blocksBox.querySelectorAll("[data-slot-label]").forEach((el) => {
      el.addEventListener("input", (e) => {
        const [bi, si] = el.getAttribute("data-slot-label").split(":").map(Number);
        blocks[bi].slots[si].label = e.target.value;
      });
    });
    blocksBox.querySelectorAll("[data-slot-start]").forEach((el) => {
      el.addEventListener("input", (e) => {
        const [bi, si] = el.getAttribute("data-slot-start").split(":").map(Number);
        blocks[bi].slots[si].start = e.target.value;
      });
    });
    blocksBox.querySelectorAll("[data-slot-end]").forEach((el) => {
      el.addEventListener("input", (e) => {
        const [bi, si] = el.getAttribute("data-slot-end").split(":").map(Number);
        blocks[bi].slots[si].end = e.target.value;
      });
    });
    blocksBox.querySelectorAll('[data-role="del-block"]').forEach((el) => {
      el.addEventListener("click", () => {
        blocks.splice(+el.getAttribute("data-bi"), 1);
        renderBody();
      });
    });
    blocksBox.querySelectorAll('[data-role="add-slot"]').forEach((el) => {
      el.addEventListener("click", () => {
        blocks[+el.getAttribute("data-bi")].slots.push({ label: "", start: "16:00", end: "17:00" });
        renderBody();
      });
    });
    blocksBox.querySelectorAll('[data-role="del-slot"]').forEach((el) => {
      el.addEventListener("click", () => {
        blocks[+el.getAttribute("data-bi")].slots.splice(+el.getAttribute("data-si"), 1);
        renderBody();
      });
    });

    document.getElementById("sched-add-block").addEventListener("click", () => {
      blocks.push({ days: "", slots: [{ label: "", start: "16:00", end: "17:00" }] });
      renderBody();
    });
    document.getElementById("sched-cancel").addEventListener("click", closeModal);
    document.getElementById("sched-save").addEventListener("click", async () => {
      const errorBox = document.getElementById("sched-error");
      if (!title.trim()) {
        errorBox.innerHTML = '<div class="alert alert-error">Укажите название филиала.</div>';
        return;
      }
      const schedule = serializeSchedule(blocks);
      try {
        await api.patch(`/branches/${branch.id}`, { title: title.trim(), location: location.trim(), schedule });
        closeModal();
        await refreshAndRender();
      } catch (err) {
        errorBox.innerHTML = `<div class="alert alert-error">${escapeHtml(err.message)}</div>`;
      }
    });
  }

  renderBody();
}

const ROLE_LABEL_ADMIN = { admin: "Администратор", trainer: "Тренер", parent: "Родитель" };

function renderStaffTab(root) {
  root.innerHTML = `
    <div class="two-col">
      <div class="panel">
        <h3 style="font-size:16px;margin-top:0">Все аккаунты</h3>
        <div class="toolbar">
          ${["Все", "admin", "trainer", "parent"]
            .map(
              (r) =>
                `<button class="chip ${staffFilter === r ? "active" : ""}" data-role-filter="${r}">${r === "Все" ? "Все" : ROLE_LABEL_ADMIN[r]}</button>`
            )
            .join("")}
        </div>
        <div id="staff-list"></div>
      </div>
      <div class="panel">
        <h3 style="font-size:16px;margin-top:0">Добавить аккаунт</h3>
        <div class="field"><label>Логин</label><input type="text" id="new-user-username" /></div>
        <div class="field"><label>Пароль</label><input type="text" id="new-user-password" value="${suggestPassword()}" /></div>
        <div class="field"><label>ФИО</label><input type="text" id="new-user-fio" /></div>
        <div class="field"><label>Телефон</label><input type="text" id="new-user-phone" placeholder="важно для родителя — используется для автосвязи с заявками" /></div>
        <div class="field">
          <label>Роль</label>
          <select id="new-user-role">
            <option value="trainer">Тренер</option>
            <option value="parent">Родитель</option>
            <option value="admin">Администратор</option>
          </select>
        </div>
        <button class="btn btn-red btn-sm" id="add-user-btn">Создать аккаунт</button>
        <div class="side-note" style="margin-top:10px">Чтобы назначить тренера на группу — вкладка «Филиалы и группы». Чтобы привязать ребёнка к родителю — зачислите заявку или отредактируйте ребёнка.</div>
      </div>
    </div>
  `;

  root.querySelectorAll("[data-role-filter]").forEach((btn) => {
    btn.addEventListener("click", () => {
      staffFilter = btn.getAttribute("data-role-filter");
      renderStaffTab(root);
    });
  });

  const list = document.getElementById("staff-list");
  const filteredUsers = ADMIN_STATE.users.filter((u) => staffFilter === "Все" || u.role === staffFilter);
  if (filteredUsers.length === 0) {
    list.innerHTML = '<div class="side-note">Никого не найдено.</div>';
  }
  filteredUsers.forEach((u) => {
    const row = document.createElement("div");
    row.className = "list-line";
    const groupsOfTrainer = u.role === "trainer" ? ADMIN_STATE.groups.filter((g) => g.trainerId === u.id).map((g) => g.name) : [];
    const childrenOfParent = u.role === "parent" ? ADMIN_STATE.children.filter((c) => c.parentUserId === u.id).map((c) => c.fio) : [];
    row.innerHTML = `
      <span>
        <b>${escapeHtml(u.username)}</b> — ${ROLE_LABEL_ADMIN[u.role]}${u.fio ? " · " + escapeHtml(u.fio) : ""}
        ${u.role === "trainer" ? `<div class="side-note">Группы: ${groupsOfTrainer.length ? escapeHtml(groupsOfTrainer.join(", ")) : "нет"}</div>` : ""}
        ${u.role === "parent" ? `<div class="side-note">Дети: ${childrenOfParent.length ? escapeHtml(childrenOfParent.join(", ")) : "не привязаны"}</div>` : ""}
      </span>
      <span style="display:flex;gap:6px;flex-shrink:0">
        <button class="btn btn-outline-dark btn-sm" data-role="reset-pw">Сбросить пароль</button>
        <button class="btn btn-outline-dark btn-sm" data-role="del-user">Удалить</button>
      </span>
    `;
    row.querySelector("[data-role=reset-pw]").addEventListener("click", () => openResetPasswordModal(u));
    row.querySelector("[data-role=del-user]").addEventListener("click", async () => {
      if (!confirm(`Удалить аккаунт «${u.username}»?`)) return;
      try {
        await api.del(`/users/${u.id}`);
        await refreshAndRender();
      } catch (e) { alert(e.message); }
    });
    list.appendChild(row);
  });

  document.getElementById("add-user-btn").addEventListener("click", async () => {
    const username = document.getElementById("new-user-username").value.trim();
    const password = document.getElementById("new-user-password").value;
    const fio = document.getElementById("new-user-fio").value.trim();
    const phone = document.getElementById("new-user-phone").value.trim();
    const role = document.getElementById("new-user-role").value;
    if (!username || !password) { alert("Укажите логин и пароль"); return; }
    try {
      await api.post("/users", { username, password, fio, phone, role });
      await refreshAndRender();
    } catch (e) { alert(e.message); }
  });
}

let staffFilter = "Все";

function openResetPasswordModal(u) {
  showModal(`
    <h3 style="margin-top:0">Новый пароль для «${escapeHtml(u.username)}»</h3>
    <div id="reset-pw-error"></div>
    <div class="field"><label>Новый пароль</label><input type="text" id="reset-pw-value" value="${suggestPassword()}" /></div>
    <div style="display:flex;gap:10px;justify-content:flex-end;margin-top:18px">
      <button class="btn btn-outline-dark btn-sm" id="reset-pw-cancel">Отмена</button>
      <button class="btn btn-red btn-sm" id="reset-pw-save">Сохранить</button>
    </div>
  `);
  document.getElementById("reset-pw-cancel").addEventListener("click", closeModal);
  document.getElementById("reset-pw-save").addEventListener("click", async () => {
    const errorBox = document.getElementById("reset-pw-error");
    const password = document.getElementById("reset-pw-value").value;
    if (!password || password.length < 4) {
      errorBox.innerHTML = '<div class="alert alert-error">Пароль слишком короткий (минимум 4 символа).</div>';
      return;
    }
    try {
      await api.patch(`/users/${u.id}`, { password });
      showModal(`<div class="alert alert-success">Новый пароль для <b>${escapeHtml(u.username)}</b>: <b>${escapeHtml(password)}</b></div><button class="btn btn-red btn-sm" id="reset-pw-done">Понятно</button>`);
      document.getElementById("reset-pw-done").addEventListener("click", closeModal);
      await refreshAndRender();
    } catch (err) {
      errorBox.innerHTML = `<div class="alert alert-error">${escapeHtml(err.message)}</div>`;
    }
  });
}

init();
