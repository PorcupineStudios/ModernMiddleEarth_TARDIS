// Checks the tuner's maths: node tardis/tools/vortex-tuner/test.mjs
// The check table came from running Minecraft 1.21.1's own SimplexNoise (docs/plans/vortex-current-tuner.md).
import { readFileSync } from "node:fs";

const html = readFileSync(new URL("index.html", import.meta.url), "utf8");
const part = (id) => html.match(new RegExp(`<script id="${id}">([\\s\\S]*?)</script>`))[1];
const { C, START, CHECKS } = new Function(part("core") + part("defaults") + part("checks") + "return { C, START, CHECKS };")();
let bad = 0;
for (const [name, ok, note] of CHECKS(C, START)) {
  console.log(`${ok ? "ok  " : "FAIL"} ${name}${note ? ": " + note : ""}`);
  if (!ok) bad++;
}
process.exit(bad ? 1 : 0);
