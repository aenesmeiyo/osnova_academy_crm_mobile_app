// Небольшие помощники для работы с http.IncomingMessage / ServerResponse
// без Express — разбор JSON-тела запроса, куки, отправка JSON-ответа.

const MAX_BODY_SIZE = 2 * 1024 * 1024; // 2 МБ — с запасом для формы заявки

function readJsonBody(req) {
  return new Promise((resolve, reject) => {
    let data = "";
    let size = 0;
    let rejected = false;
    req.on("data", (chunk) => {
      if (rejected) return; // дальше просто игнорируем байты, не копим их в память
      size += chunk.length;
      if (size > MAX_BODY_SIZE) {
        rejected = true;
        const err = new Error("Тело запроса слишком большое (максимум 2 МБ)");
        err.status = 413;
        // Специально НЕ вызываем req.destroy() здесь — это обрывало бы
        // TCP-соединение до того, как сервер успевал отправить ответ, и
        // клиент видел "Connection reset" вместо понятной ошибки 413.
        reject(err);
        return;
      }
      data += chunk;
    });
    req.on("end", () => {
      if (rejected) return;
      if (!data) return resolve({});
      try {
        resolve(JSON.parse(data));
      } catch (e) {
        reject(new Error("Некорректный JSON в теле запроса"));
      }
    });
    req.on("error", reject);
  });
}

function sendJson(res, status, obj) {
  const body = JSON.stringify(obj);
  res.writeHead(status, { "Content-Type": "application/json; charset=utf-8" });
  res.end(body);
}

function parseCookies(header) {
  const out = {};
  if (!header) return out;
  header.split(";").forEach((pair) => {
    const idx = pair.indexOf("=");
    if (idx === -1) return;
    const k = pair.slice(0, idx).trim();
    const v = pair.slice(idx + 1).trim();
    if (k) {
      try {
        out[k] = decodeURIComponent(v);
      } catch (e) {
        out[k] = v;
      }
    }
  });
  return out;
}

module.exports = { readJsonBody, sendJson, parseCookies };
