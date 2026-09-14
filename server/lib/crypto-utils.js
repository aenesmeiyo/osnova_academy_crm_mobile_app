// Пароли и подписанные токены сессии — только на встроенном модуле crypto
// Node.js. Внешние библиотеки (bcrypt, jsonwebtoken) не используются
// намеренно, чтобы установка проекта не зависела от нативной сборки
// пакетов и всегда проходила гладко на любой машине.

const crypto = require("crypto");

const SCRYPT_KEYLEN = 64;

function hashPassword(plain) {
  return new Promise((resolve, reject) => {
    const salt = crypto.randomBytes(16).toString("hex");
    crypto.scrypt(String(plain), salt, SCRYPT_KEYLEN, (err, derivedKey) => {
      if (err) return reject(err);
      resolve(`${salt}:${derivedKey.toString("hex")}`);
    });
  });
}

function verifyPassword(plain, stored) {
  return new Promise((resolve, reject) => {
    if (!stored || typeof stored !== "string" || !stored.includes(":")) {
      return resolve(false);
    }
    const [salt, key] = stored.split(":");
    crypto.scrypt(String(plain), salt, SCRYPT_KEYLEN, (err, derivedKey) => {
      if (err) return reject(err);
      const keyBuf = Buffer.from(key, "hex");
      if (keyBuf.length !== derivedKey.length) return resolve(false);
      resolve(crypto.timingSafeEqual(keyBuf, derivedKey));
    });
  });
}

function base64url(str) {
  return Buffer.from(str, "utf-8")
    .toString("base64")
    .replace(/\+/g, "-")
    .replace(/\//g, "_")
    .replace(/=+$/, "");
}

function base64urlDecode(str) {
  let s = str.replace(/-/g, "+").replace(/_/g, "/");
  while (s.length % 4) s += "=";
  return Buffer.from(s, "base64").toString("utf-8");
}

function signToken(payload, secret, expiresInSec = 30 * 24 * 3600) {
  const body = { ...payload, exp: Math.floor(Date.now() / 1000) + expiresInSec };
  const payloadB64 = base64url(JSON.stringify(body));
  const sig = crypto.createHmac("sha256", secret).update(payloadB64).digest("hex");
  return `${payloadB64}.${sig}`;
}

function verifyToken(token, secret) {
  if (!token || typeof token !== "string" || !token.includes(".")) return null;
  const [payloadB64, sig] = token.split(".");
  if (!payloadB64 || !sig) return null;
  const expected = crypto.createHmac("sha256", secret).update(payloadB64).digest("hex");
  const sigBuf = Buffer.from(sig, "hex");
  const expBuf = Buffer.from(expected, "hex");
  if (sigBuf.length !== expBuf.length) return null;
  if (!crypto.timingSafeEqual(sigBuf, expBuf)) return null;
  let payload;
  try {
    payload = JSON.parse(base64urlDecode(payloadB64));
  } catch (e) {
    return null;
  }
  if (payload.exp && Math.floor(Date.now() / 1000) > payload.exp) return null;
  return payload;
}

module.exports = { hashPassword, verifyPassword, signToken, verifyToken };
