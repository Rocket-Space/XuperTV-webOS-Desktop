#!/usr/bin/env node
import fs from "node:fs";
import path from "node:path";
import { ROOT, readVersion, syncAll, writeVersion } from "./version-lib.mjs";

const arg = process.argv[2];
if (!arg) {
  console.error("Uso: node scripts/bump-version.mjs <major|minor|patch|x.y.z>");
  process.exit(1);
}

const current = readVersion();
let [major, minor, patch] = String(current.versionName).split(".").map((n) => Number(n) || 0);

if (arg === "major") major += 1, (minor = 0), (patch = 0);
else if (arg === "minor") minor += 1, (patch = 0);
else if (arg === "patch") patch += 1;
else if (/^\d+\.\d+\.\d+$/.test(arg)) [major, minor, patch] = arg.split(".").map(Number);
else {
  console.error(`Versión inválida: ${arg}`);
  process.exit(1);
}

const versionName = `${major}.${minor}.${patch}`;
writeVersion({ ...current, versionName });
const { version } = syncAll();

const changelogPath = path.join(ROOT, "CHANGELOG.md");
const marker = "# Changelog";
const entry = `\n## [${version.versionName}] - ${new Date().toISOString().slice(0, 10)}\n\n### Añadido\n- \n\n### Mejorado\n* \n\n### Corregido\n~ \n\n### Eliminado\n- \n`;
let changelog = "";
try {
  changelog = fs.readFileSync(changelogPath, "utf8");
} catch {
  changelog = marker + "\n";
}
const firstEntry = changelog.search(/^##\s/m);
if (firstEntry >= 0) {
  changelog = changelog.slice(0, firstEntry) + entry.trimStart() + "\n" + changelog.slice(firstEntry);
} else {
  changelog = changelog.trimEnd() + "\n\n" + entry.trimStart();
}
fs.writeFileSync(changelogPath, changelog);

console.log(`Nueva versión: v${version.versionName} (versionCode ${version.versionCode})`);
console.log("Completa la entrada nueva de CHANGELOG.md antes de publicar.");
