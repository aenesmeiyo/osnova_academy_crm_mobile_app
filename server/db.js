// Хранилище данных — один JSON-файл (data/db.json). Никакого отдельного
// сервера БД не требуется: для масштаба детской футбольной академии
// (сотни, не миллионы записей) этого достаточно, а установка проекта
// становится предельно простой.
//
// Запись всегда идёт через временный файл + rename (это атомарная операция
// в файловой системе), поэтому читающий запрос никогда не увидит
// наполовину записанный файл. Все операции изменения данных выполняются
// через transact(), которая ставит их в очередь одну за другой — это
// исключает потерю данных при двух одновременных изменениях.

const fs = require("fs/promises");
const fssync = require("fs");
const path = require("path");

const DB_PATH = path.join(__dirname, "..", "data", "db.json");

async function readAll() {
  const text = await fs.readFile(DB_PATH, "utf-8");
  return JSON.parse(text);
}

async function writeAll(data) {
  const tmpPath = DB_PATH + ".tmp";
  await fs.writeFile(tmpPath, JSON.stringify(data, null, 2), "utf-8");
  await fs.rename(tmpPath, DB_PATH);
}

let queue = Promise.resolve();

// mutator(data) может быть async, может менять data «на месте» и/или
// возвращать значение, которое станет результатом transact(...).
function transact(mutator) {
  const run = async () => {
    const data = await readAll();
    const result = await mutator(data);
    await writeAll(data);
    return result;
  };
  const result = queue.then(run, run);
  // Продолжаем очередь независимо от результата текущей операции —
  // ошибка одной транзакции не должна блокировать следующие.
  queue = result.then(
    () => {},
    () => {}
  );
  return result;
}

function ensureDbFile(seedData) {
  if (!fssync.existsSync(DB_PATH)) {
    fssync.mkdirSync(path.dirname(DB_PATH), { recursive: true });
    fssync.writeFileSync(DB_PATH, JSON.stringify(seedData, null, 2), "utf-8");
    return true; // файл был создан заново
  }
  return false; // файл уже существовал
}

function dbFileExists() {
  return fssync.existsSync(DB_PATH);
}

module.exports = { readAll, writeAll, transact, ensureDbFile, dbFileExists, DB_PATH };
