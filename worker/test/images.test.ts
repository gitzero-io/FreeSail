import assert from "node:assert/strict";
import { test } from "node:test";
import { PNG } from "pngjs";
import { dHash, hammingDistance, iconHash, pngSize, sniffImage } from "../src/images.ts";

// A test "icon": a dark circle on a transparent background, optionally
// shifted, scaled or recoloured.
function icon(size: number, opts: { invert?: boolean; dx?: number; grey?: number } = {}): Buffer {
  const png = new PNG({ width: size, height: size });
  const c = size / 2 + (opts.dx ?? 0), r = size * 0.35;
  for (let y = 0; y < size; y++) {
    for (let x = 0; x < size; x++) {
      const i = (y * size + x) * 4;
      let inside = (x - c) ** 2 + (y - size / 2) ** 2 < r * r;
      if (opts.invert) inside = !inside;
      const g = opts.grey ?? 30;
      png.data[i] = g + Math.round((x / size) * 60);
      png.data[i + 1] = g;
      png.data[i + 2] = g + Math.round((y / size) * 60);
      png.data[i + 3] = inside ? 255 : 0;
    }
  }
  return PNG.sync.write(png);
}

test("sniffImage recognises PNG, WebP and JPEG by their first bytes", () => {
  assert.equal(sniffImage(icon(16)), "png");
  assert.equal(sniffImage(Buffer.from("RIFF\0\0\0\0WEBPVP8 ", "latin1")), "webp");
  assert.equal(sniffImage(Buffer.from([0xff, 0xd8, 0xff, 0xe0])), "jpeg");
  assert.equal(sniffImage(Buffer.from("<html>")), null);
});

test("pngSize reads the header without decoding", () => {
  assert.deepEqual(pngSize(icon(48)), { width: 48, height: 48 });
});

test("the same icon at different sizes hashes (almost) the same", () => {
  const a = iconHash(icon(192))!, b = iconHash(icon(96))!, c = iconHash(icon(48))!;
  assert.ok(hammingDistance(a, b) <= 4, `192 vs 96: ${hammingDistance(a, b)}`);
  assert.ok(hammingDistance(a, c) <= 6, `192 vs 48: ${hammingDistance(a, c)}`);
});

test("a slightly tweaked icon stays within the look-alike threshold (8 bits)", () => {
  const d = hammingDistance(iconHash(icon(192))!, iconHash(icon(192, { grey: 45, dx: 3 }))!);
  assert.ok(d <= 8, `distance ${d}`);
});

test("a very different icon is far away", () => {
  const d = hammingDistance(iconHash(icon(192))!, iconHash(icon(192, { invert: true }))!);
  assert.ok(d > 8, `distance ${d}`);
});

test("hash fits a signed 64-bit Postgres bigint", () => {
  const h = BigInt(iconHash(icon(64))!);
  assert.ok(h >= -(2n ** 63n) && h < 2n ** 63n);
});

test("a PNG claiming huge dimensions is not decoded", () => {
  const buf = Buffer.from(icon(8));
  buf.writeUInt32BE(50_000, 16);
  buf.writeUInt32BE(50_000, 20);
  assert.equal(iconHash(buf), null);
});

test("non-PNG or broken data gives no hash instead of crashing", () => {
  assert.equal(iconHash(Buffer.from("RIFF\0\0\0\0WEBPVP8 ", "latin1")), null);
  const broken = Buffer.concat([icon(16).subarray(0, 40), Buffer.alloc(20)]);
  assert.equal(iconHash(broken), null);
});

test("dHash of a flat image is all zeros", () => {
  assert.equal(dHash(new Uint8Array(16 * 16 * 4).fill(255), 16, 16), "0");
});
