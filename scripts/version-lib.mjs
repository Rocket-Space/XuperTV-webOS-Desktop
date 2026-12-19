import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";

export const ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), "..");
export const VERSION_FILE = path.join(ROOT, "version.json");

export function computeVersionCode(versionName) {
  const [major = 0, minor = 0, patch = 0] = String(versionName)
    .trim()
    .replace(/^v/i, "")
    .split(".")
    .map((n) => Number.parseInt(n, 10) || 0);
  return major * 10000 + minor * 100 + patch;
}

export function readVersion() {
  const data = JSON.parse(fs.readFileSync(VERSION_FILE, "utf8"));
  if (!/^\d+\.\d+\.\d+$/.test(String(data.versionName || ""))) {
    throw new Error(`version.json: versionName inválido (${data.versionName}). Usa formato 3.1.0`);
  }
  data.versionCode = computeVersionCode(data.versionName);
  return data;
}

export function writeVersion(data) {
  const ordered = {
    versionName: data.versionName,
    versionCode: computeVersionCode(data.versionName),
    releaseChannel: data.releaseChannel || "stable",
    updateRepo: data.updateRepo || "Rocket-Space/XuperTV-webOS-Desktop",
    androidPackage: data.androidPackage || "com.supertv.mobile",
  };
  fs.writeFileSync(VERSION_FILE, JSON.stringify(ordered, null, 2) + "\n");
  return ordered;
}

export function readText(rel) {
  return fs.readFileSync(path.join(ROOT, rel), "utf8");
}

export function writeText(rel, content) {
  fs.writeFileSync(path.join(ROOT, rel), content);
}

export const targets = [
  {
    file: "package.json",
    update(content, v) {
      const json = JSON.parse(content);
      json.version = v.versionName;
      return JSON.stringify(json, null, 2) + "\n";
    },
  },
  {
    file: "src-tauri/tauri.conf.json",
    update(content, v) {
      const json = JSON.parse(content);
      json.version = v.versionName;
      return JSON.stringify(json, null, 2) + "\n";
    },
  },
  {
    file: "src-tauri/Cargo.toml",
    update(content, v) {
      let inPackage = false;
      return content
        .split("\n")
        .map((line) => {
          if (/^\[package\]/.test(line)) inPackage = true;
          else if (/^\[/.test(line)) inPackage = false;
          if (inPackage && /^version\s*=\s*"/.test(line)) return `version = "${v.versionName}"`;
          return line;
        })
        .join("\n");
    },
  },
  {
    file: "src-tauri/Cargo.lock",
    update(content, v) {
      return content.replace(
        /(\[\[package\]\]\nname = "supertv-tauri"\nversion = ")[^"]+(")/,
        `$1${v.versionName}$2`,
      );
    },
  },
  {
    file: "platforms/webos/appinfo.json",
    update(content, v) {
      const json = JSON.parse(content);
      json.version = v.versionName;
      return JSON.stringify(json, null, 2) + "\n";
    },
  },
  {
    file: "platforms/tizen/config.xml",
    update(content, v) {
      return content.replace(/(<widget\b[^>]*\bversion=")[^"]+(")/, `$1${v.versionName}$2`);
    },
  },
];

export function syncAll({ check = false } = {}) {
  const version = readVersion();
  const changed = [];
  const normalizeEol = (s) => s.replace(/\r\n/g, "\n");
  for (const target of targets) {
    let current;
    try {
      current = readText(target.file);
    } catch {
      continue;
    }
    const next = target.update(current, version);
    if (normalizeEol(next) !== normalizeEol(current)) {
      changed.push(target.file);
      if (!check) writeText(target.file, next);
    }
  }
  if (!check) writeVersion(version);
  return { version, changed };
}
