// Bundles entry.js into ../../landing/vendor/m3e.js, with the licences of everything inside it.
import { build } from "esbuild";
import { copyFileSync, readFileSync, writeFileSync } from "node:fs";

const out = new URL("../../landing/vendor/", import.meta.url);
await build({
  entryPoints: [new URL("entry.js", import.meta.url).pathname],
  bundle: true, format: "esm", minify: true, target: "es2021", legalComments: "none",
  outfile: new URL("m3e.js", out).pathname,
});
const pkgs = ["@m3e/web", "@m3e/icons", "lit", "lit-html", "lit-element", "@lit/reactive-element", "@floating-ui/dom", "@floating-ui/core", "@floating-ui/utils", "@material/material-color-utilities", "composed-offset-position", "tslib"];
let text = "Licences of the code in m3e.js (built from web/m3e).\n";
for (const p of pkgs) {
  const dir = new URL(`node_modules/${p}/`, import.meta.url);
  let pkg; try { pkg = JSON.parse(readFileSync(new URL("package.json", dir))); } catch { continue; }
  const file = ["LICENSE", "LICENSE.md", "LICENSE.txt", "license"].find((f) => { try { readFileSync(new URL(f, dir)); return true; } catch { return false; } });
  text += `\n==== ${p} ${pkg.version} (${pkg.license})\n\n` + (file ? readFileSync(new URL(file, dir), "utf8") : "");
}
text += "\n==== Material Symbols (icons in @m3e/icons)\n\n" + readFileSync(new URL("node_modules/@m3e/icons/NOTICE", import.meta.url), "utf8");
writeFileSync(new URL("m3e-licenses.txt", out), text);
console.log("built landing/vendor/m3e.js");
