// Icon/banner handling: recognise the image format and compute a perceptual
// hash for icon look-alike checks.
//
// "dHash" (difference hash): shrink the icon to 9x8 grey pixels and record,
// for each row, whether each pixel is brighter than its right-hand
// neighbour. That gives 64 bits that barely change when an icon is resized,
// recompressed or slightly tweaked, so two icons whose hashes differ in only
// a few bits look alike. The database compares them (find_lookalikes).

import { PNG } from "pngjs";

export type ImageKind = "png" | "webp" | "jpeg";

export function sniffImage(buf: Buffer): ImageKind | null {
  if (buf.length >= 8 && buf.subarray(0, 8).equals(Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]))) return "png";
  if (buf.length >= 12 && buf.toString("latin1", 0, 4) === "RIFF" && buf.toString("latin1", 8, 12) === "WEBP") return "webp";
  if (buf.length >= 3 && buf[0] === 0xff && buf[1] === 0xd8 && buf[2] === 0xff) return "jpeg";
  return null;
}

export const MIME: Record<ImageKind, string> = { png: "image/png", webp: "image/webp", jpeg: "image/jpeg" };

// PNG width/height straight from the header, before decoding anything: a
// tiny file can claim to be 50,000 x 50,000 pixels and exhaust memory.
export function pngSize(buf: Buffer): { width: number; height: number } | null {
  if (sniffImage(buf) !== "png" || buf.length < 24 || buf.toString("latin1", 12, 16) !== "IHDR") return null;
  return { width: buf.readUInt32BE(16), height: buf.readUInt32BE(20) };
}

const MAX_HASH_DIMENSION = 2048;

// Returns the hash as a signed 64-bit decimal string (Postgres bigint), or
// null when it can't be computed (not a PNG, too big, broken). Best effort:
// WebP/JPEG icons get no hash in phase 1.
export function iconHash(buf: Buffer): string | null {
  const size = pngSize(buf);
  if (!size || size.width < 1 || size.height < 1) return null;
  if (size.width > MAX_HASH_DIMENSION || size.height > MAX_HASH_DIMENSION) return null;
  let png: PNG;
  try {
    png = PNG.sync.read(buf);
  } catch {
    return null;
  }
  return dHash(png.data, png.width, png.height);
}

// RGBA pixels -> 64-bit dHash. Transparent pixels count as white, so an icon
// on a transparent background hashes like the same icon on white.
export function dHash(rgba: Uint8Array, width: number, height: number): string {
  const W = 9, H = 8;
  const grey = new Float64Array(W * H);
  for (let gy = 0; gy < H; gy++) {
    for (let gx = 0; gx < W; gx++) {
      // Average the block of source pixels that maps onto this cell.
      const x0 = Math.floor((gx * width) / W), x1 = Math.max(x0 + 1, Math.floor(((gx + 1) * width) / W));
      const y0 = Math.floor((gy * height) / H), y1 = Math.max(y0 + 1, Math.floor(((gy + 1) * height) / H));
      let sum = 0, n = 0;
      for (let y = y0; y < y1; y++) {
        for (let x = x0; x < x1; x++) {
          const i = (y * width + x) * 4;
          const a = rgba[i + 3] / 255;
          const lum = 0.299 * rgba[i] + 0.587 * rgba[i + 1] + 0.114 * rgba[i + 2];
          sum += a * lum + (1 - a) * 255;
          n++;
        }
      }
      grey[gy * W + gx] = sum / n;
    }
  }
  let bits = 0n;
  for (let y = 0; y < H; y++) {
    for (let x = 0; x < W - 1; x++) {
      bits = (bits << 1n) | (grey[y * W + x] > grey[y * W + x + 1] ? 1n : 0n);
    }
  }
  return BigInt.asIntN(64, bits).toString();
}

export function hammingDistance(a: string, b: string): number {
  let x = BigInt.asUintN(64, BigInt(a) ^ BigInt(b));
  let n = 0;
  while (x) {
    n += Number(x & 1n);
    x >>= 1n;
  }
  return n;
}
