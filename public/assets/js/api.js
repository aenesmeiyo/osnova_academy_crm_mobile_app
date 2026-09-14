// Небольшой помощник для обращения к /api/* с сессионной cookie.
// Подключается на всех страницах перед конкретным JS-файлом страницы.

const api = {
  async request(method, path, body) {
    const opts = {
      method,
      credentials: "same-origin",
      headers: {},
    };
    if (body !== undefined) {
      opts.headers["Content-Type"] = "application/json";
      opts.body = JSON.stringify(body);
    }
    const res = await fetch("/api" + path, opts);
    let data = null;
    try {
      data = await res.json();
    } catch (e) {
      data = null;
    }
    if (!res.ok) {
      const message = (data && data.error) || `Ошибка запроса (${res.status})`;
      const err = new Error(message);
      err.status = res.status;
      throw err;
    }
    return data;
  },
  get(path) { return api.request("GET", path); },
  post(path, body) { return api.request("POST", path, body || {}); },
  patch(path, body) { return api.request("PATCH", path, body || {}); },
  del(path) { return api.request("DELETE", path); },
};

// Требует, чтобы пользователь был залогинен и имел одну из ролей.
// Если нет — отправляет на страницу входа. Возвращает объект user.
async function requireRole(allowedRoles) {
  try {
    const { user } = await api.get("/auth/me");
    if (!allowedRoles.includes(user.role)) {
      window.location.href = "/login.html";
      return null;
    }
    return user;
  } catch (e) {
    window.location.href = "/login.html";
    return null;
  }
}

function escapeHtml(str) {
  return String(str == null ? "" : str)
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;")
    .replace(/'/g, "&#39;");
}

function formatDate(iso) {
  try {
    return new Date(iso).toLocaleString("ru-RU");
  } catch (e) {
    return iso;
  }
}

async function logout() {
  try { await api.post("/auth/logout"); } catch (e) {}
  window.location.href = "/";
}

/* ---------------- shared modal + change-password (used on all 3 dashboards) ---------------- */

function ensureModalRoot() {
  let root = document.getElementById("modal-root");
  if (!root) {
    root = document.createElement("div");
    root.id = "modal-root";
    document.body.appendChild(root);
  }
  return root;
}

function showModal(innerHtml, opts) {
  const root = ensureModalRoot();
  const maxWidth = (opts && opts.maxWidth) || "480px";
  root.innerHTML = `<div class="modal-backdrop" id="modal-backdrop"><div class="modal-box" style="max-width:${maxWidth}">${innerHtml}</div></div>`;
  document.getElementById("modal-backdrop").addEventListener("click", (e) => {
    if (e.target.id === "modal-backdrop") closeModal();
  });
}
function closeModal() {
  const root = document.getElementById("modal-root");
  if (root) root.innerHTML = "";
}

function openChangePasswordModal() {
  showModal(`
    <h3 style="margin-top:0">Сменить пароль</h3>
    <div id="cp-error"></div>
    <div class="field"><label>Текущий пароль</label><input type="password" id="cp-current" /></div>
    <div class="field"><label>Новый пароль</label><input type="password" id="cp-new" /></div>
    <div style="display:flex;gap:10px;justify-content:flex-end;margin-top:18px">
      <button class="btn btn-outline-dark btn-sm" id="cp-cancel">Отмена</button>
      <button class="btn btn-red btn-sm" id="cp-save">Сохранить</button>
    </div>
  `);
  document.getElementById("cp-cancel").addEventListener("click", closeModal);
  document.getElementById("cp-save").addEventListener("click", async () => {
    const errorBox = document.getElementById("cp-error");
    const currentPassword = document.getElementById("cp-current").value;
    const newPassword = document.getElementById("cp-new").value;
    if (!currentPassword || !newPassword) {
      errorBox.innerHTML = '<div class="alert alert-error">Заполните оба поля.</div>';
      return;
    }
    try {
      await api.post("/auth/change-password", { currentPassword, newPassword });
      showModal('<div class="alert alert-success">Пароль изменён.</div><button class="btn btn-red btn-sm" id="cp-done">Понятно</button>');
      document.getElementById("cp-done").addEventListener("click", closeModal);
    } catch (err) {
      errorBox.innerHTML = `<div class="alert alert-error">${escapeHtml(err.message)}</div>`;
    }
  });
}
