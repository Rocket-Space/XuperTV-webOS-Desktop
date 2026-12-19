#!/usr/bin/env node
import { syncAll } from "./version-lib.mjs";

const check = process.argv.includes("--check");
const { version, changed } = syncAll({ check });

console.log(`Super TV v${version.versionName} (versionCode ${version.versionCode})`);
if (changed.length === 0) {
  console.log("Todo sincronizado.");
} else if (check) {
  console.error(`Desincronizado: ${changed.join(", ")}. Ejecuta: node scripts/sync-version.mjs`);
  process.exit(1);
} else {
  console.log(`Actualizado: ${changed.join(", ")}`);
}
