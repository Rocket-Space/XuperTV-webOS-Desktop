#!/usr/bin/env node
import fs from "node:fs";
import path from "node:path";
import { ROOT, readVersion } from "./version-lib.mjs";

const { versionName } = readVersion();
const raw = fs.readFileSync(path.join(ROOT, "CHANGELOG.md"), "utf8");
const lines = raw.split(/\r?\n/);
const escaped = versionName.replace(/\./g, "\\.");
const start = lines.findIndex((line) => new RegExp(`^##\\s*\\[?v?${escaped}\\]?`).test(line.trim()));

if (start === -1) {
  console.log(`## Super TV v${versionName}\n\nActualización con mejoras de estabilidad.`);
  process.exit(0);
}

let end = lines.length;
for (let i = start + 1; i < lines.length; i += 1) {
  if (/^##\s/.test(lines[i])) {
    end = i;
    break;
  }
}
console.log(lines.slice(start, end).join("\n").trim());
