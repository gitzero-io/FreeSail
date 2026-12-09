// Protection against server-side request forgery (SSRF).
//
// The worker downloads URLs that strangers type in. Without these checks
// someone could point it at http://169.254.169.254/ (cloud credentials),
// http://localhost:5432/ or other machines on the private network and use
// the worker to reach places the internet can't. So:
//   * https only, default port, no username/password in the URL;
//   * the host must resolve ONLY to public addresses, checked at connect
//     time (see safeLookup) so a DNS answer can't change between the check
//     and the connection ("DNS rebinding");
//   * every redirect hop is checked again (download.ts).

import dns from "node:dns";
import net from "node:net";
import { WorkerError } from "./errors.ts";

const blocked = new net.BlockList();
// IPv4: "this network", private, carrier-grade NAT, loopback, link-local
// (incl. cloud metadata 169.254.169.254), IETF/test/benchmark ranges,
// 6to4 relay, multicast, reserved, broadcast.
for (const [net4, prefix] of [
  ["0.0.0.0", 8], ["10.0.0.0", 8], ["100.64.0.0", 10], ["127.0.0.0", 8],
  ["169.254.0.0", 16], ["172.16.0.0", 12], ["192.0.0.0", 24], ["192.0.2.0", 24],
  ["192.88.99.0", 24], ["192.168.0.0", 16], ["198.18.0.0", 15], ["198.51.100.0", 24],
  ["203.0.113.0", 24], ["224.0.0.0", 4], ["240.0.0.0", 4],
] as const) blocked.addSubnet(net4, prefix, "ipv4");
// IPv6: unspecified, loopback, discard, Teredo, documentation, 6to4,
// unique-local, link-local, site-local, multicast.
for (const [net6, prefix] of [
  ["::", 128], ["::1", 128], ["100::", 64], ["2001::", 32], ["2001:db8::", 32],
  ["2002::", 16], ["fc00::", 7], ["fe80::", 10], ["fec0::", 10], ["ff00::", 8],
] as const) blocked.addSubnet(net6, prefix, "ipv6");

// IPv6 forms that carry an IPv4 address inside: ::ffff:a.b.c.d (mapped),
// ::a.b.c.d (compatible) and 64:ff9b::a.b.c.d (NAT64).
function embeddedIPv4(ip: string): string | null {
  const lower = ip.toLowerCase();
  const dotted = lower.match(/^(?:::ffff:|::|64:ff9b::)(\d+\.\d+\.\d+\.\d+)$/);
  if (dotted) return dotted[1];
  const hex = lower.match(/^(?:::ffff:|64:ff9b::)([0-9a-f]{1,4}):([0-9a-f]{1,4})$/);
  if (hex) {
    const hi = parseInt(hex[1], 16), lo = parseInt(hex[2], 16);
    return `${hi >> 8}.${hi & 255}.${lo >> 8}.${lo & 255}`;
  }
  return null;
}

export function isBlockedAddress(ip: string): boolean {
  const family = net.isIP(ip);
  if (family === 4) return blocked.check(ip, "ipv4");
  if (family === 6) {
    const v4 = embeddedIPv4(ip);
    if (v4) return blocked.check(v4, "ipv4");
    return blocked.check(ip, "ipv6");
  }
  return true; // not an IP at all: refuse
}

export function validateUrl(raw: string): URL {
  let url: URL;
  try {
    url = new URL(raw);
  } catch {
    throw new WorkerError("url_invalid", "That doesn't look like a web address.", 400);
  }
  if (url.protocol !== "https:") {
    throw new WorkerError("url_not_https", "The APK link must start with https://.", 400);
  }
  if (url.username || url.password) {
    throw new WorkerError("url_invalid", "Links with a username or password aren't allowed.", 400);
  }
  if (url.port && url.port !== "443") {
    throw new WorkerError("url_blocked", "Links to non-standard ports aren't allowed.", 400);
  }
  const host = url.hostname.replace(/^\[|\]$/g, "");
  if (net.isIP(host)) {
    if (isBlockedAddress(host)) {
      throw new WorkerError("url_blocked", "That address isn't on the public internet.", 400);
    }
  } else if (!host.includes(".") || /\.(local|internal|localhost|lan|home\.arpa)$/i.test(host) || host === "localhost") {
    throw new WorkerError("url_blocked", "That address isn't on the public internet.", 400);
  }
  return url;
}

type LookupCallback = (err: NodeJS.ErrnoException | null, address: string | dns.LookupAddress[], family?: number) => void;

// Drop-in replacement for dns.lookup used by the HTTPS agent: resolves, and
// refuses the connection if ANY address is private. Runs at connect time, so
// the checked address is the one actually used.
export function safeLookup(hostname: string, options: dns.LookupOptions, callback: LookupCallback): void {
  dns.lookup(hostname, { all: true, verbatim: true }, (err, addresses) => {
    if (err) return callback(err, []);
    const list = addresses as dns.LookupAddress[];
    if (list.length === 0 || list.some((a) => isBlockedAddress(a.address))) {
      const e = new WorkerError("url_blocked", `${hostname} resolves to a non-public address.`, 400);
      return callback(e as unknown as NodeJS.ErrnoException, []);
    }
    if (options.all) return callback(null, list);
    const wanted = options.family === 6 ? 6 : options.family === 4 ? 4 : 0;
    const pick = list.find((a) => wanted === 0 || a.family === wanted) ?? list[0];
    callback(null, pick.address, pick.family);
  });
}
