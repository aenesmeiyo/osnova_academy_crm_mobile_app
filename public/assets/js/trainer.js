let TRAINER_STATE = {
  groups: [],
  branches: [],
  children: [],
  currentGroupId: null,
};

function branchName(branchId) {
  const b = TRAINER_STATE.branches.find((x) => x.id === branchId);
  return b ? b.name : "—";
}

function todayIso() {
  return new Date().toISOString().slice(0, 10);
}

async function init() {
  const user = await requireRole(["trainer"]);
  if (!user) return;
  document.getElementById("who").textContent = `${user.fio || user.username} · Тренер`;

  const [groups, branches, children] = await Promise.all([
    api.get("/groups"),
    api.get("/branches"),
    api.get("/children"),
  ]);
  TRAINER_STATE.groups = groups;
  TRAINER_STATE.branches = branches;
  TRAINER_STATE.children = children;
  TRAINER_STATE.currentGroupId = groups[0] ? groups[0].id : null;

  render();
}

function render() {
  const root = document.getElementById("app-root");
  const { groups } = TRAINER_STATE;

  if (groups.length === 0) {
    root.innerHTML = '<div class="alert alert-info" style="margin-top:24px">Вам пока не назначена группа. Обратитесь к администратору.</div>';
    return;
  }

  let chipsHtml = "";
  if (groups.length > 1) {
    chipsHtml = `<div class="toolbar" style="margin-top:24px">${groups
      .map(
        (g) =>
          `<button class="chip ${g.id === TRAINER_STATE.currentGroupId ? "active" : ""}" data-group="${g.id}">${escapeHtml(g.name)}</button>`
      )
      .join("")}</div>`;
  }

  root.innerHTML = `${chipsHtml}<div id="attendance-editor" style="margin-top:${groups.length > 1 ? "0" : "24px"}"></div>`;

  root.querySelectorAll("[data-group]").forEach((btn) => {
    btn.addEventListener("click", () => {
      TRAINER_STATE.currentGroupId = btn.getAttribute("data-group");
      render();
    });
  });

  renderAttendanceEditor(TRAINER_STATE.currentGroupId);
}

async function renderAttendanceEditor(groupId) {
  const container = document.getElementById("attendance-editor");
  const group = TRAINER_STATE.groups.find((g) => g.id === groupId);
  const roster = TRAINER_STATE.children.filter((c) => c.groupId === groupId);
  const date = container.dataset.date || todayIso();

  container.innerHTML = `
    <div class="panel">
      <div style="display:flex;justify-content:space-between;align-items:center;flex-wrap:wrap;gap:10px;margin-bottom:14px">
        <div>
          <h3 style="font-size:17px;margin:0 0 2px">${escapeHtml(group.name)}</h3>
          <div class="side-note">${escapeHtml(branchName(group.branchId))}</div>
        </div>
        <div class="field" style="margin:0">
          <input type="date" id="att-date" value="${date}" max="${todayIso()}" />
        </div>
      </div>
      <div id="roster-box"></div>
      <div id="history-box" style="margin-top:20px"></div>
    </div>
  `;

  document.getElementById("att-date").addEventListener("change", (e) => {
    container.dataset.date = e.target.value;
    loadRosterFor(groupId, e.target.value);
  });

  loadRosterFor(groupId, date);
  loadHistoryFor(groupId, roster.length);
}

async function loadRosterFor(groupId, date) {
  const box = document.getElementById("roster-box");
  const roster = TRAINER_STATE.children.filter((c) => c.groupId === groupId);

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
                <span class="present-toggle ${draft[c.id] ? "on" : "off"}" data-child="${c.id}">
                  ${draft[c.id] ? "Был(а)" : "Не был(а)"}
                </span>
              </td>
            </tr>`
            )
            .join("")}
        </tbody>
      </table>
      <div style="display:flex;justify-content:space-between;align-items:center;margin-top:14px">
        <span class="side-note">Отмечено присутствующих: ${presentCount} из ${roster.length}</span>
        <button class="btn btn-primary btn-red btn-sm" id="save-attendance-btn">Сохранить посещаемость</button>
      </div>
    `;

    box.querySelectorAll("[data-child]").forEach((el) => {
      el.addEventListener("click", () => {
        const id = el.getAttribute("data-child");
        draft[id] = !draft[id];
        renderRoster();
      });
    });

    document.getElementById("save-attendance-btn").addEventListener("click", async () => {
      const btn = document.getElementById("save-attendance-btn");
      btn.disabled = true;
      btn.textContent = "Сохраняем…";
      try {
        await api.post("/attendance", { groupId, date, records: draft });
        btn.textContent = "Сохранено ✓";
        loadHistoryFor(groupId, roster.length);
        setTimeout(() => {
          btn.disabled = false;
          btn.textContent = "Сохранить посещаемость";
        }, 1200);
      } catch (e) {
        alert(e.message || "Не удалось сохранить");
        btn.disabled = false;
        btn.textContent = "Сохранить посещаемость";
      }
    });
  }

  renderRoster();
}

async function loadHistoryFor(groupId, total) {
  const box = document.getElementById("history-box");
  let history = [];
  try {
    history = await api.get(`/attendance/history?groupId=${encodeURIComponent(groupId)}`);
  } catch (e) {
    box.innerHTML = "";
    return;
  }
  if (history.length === 0) {
    box.innerHTML = "";
    return;
  }
  box.innerHTML = `
    <div class="side-note" style="margin-bottom:6px">Последние занятия</div>
    ${history
      .slice(0, 8)
      .map((h) => `<div class="list-line"><span>${escapeHtml(h.date)}</span><span>${h.present} / ${h.total}</span></div>`)
      .join("")}
  `;
}

init();
