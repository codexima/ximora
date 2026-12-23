// The limit in the PRD: at most 80 kB of downloaded JavaScript after gzip.
import { readdirSync, readFileSync } from "node:fs";
import { gzipSync } from "node:zlib";
const dir = `${process.argv[2]}/assets/`, sum = readdirSync(dir).filter((f) => f.endsWith(".js")).reduce((n, f) => n + gzipSync(readFileSync(dir + f), { level: 9 }).length, 0);
console.log(`JavaScript ${(sum / 1000).toFixed(1)} kB after gzip, the limit is 80 kB`);
if (sum > 80_000) process.exit(1);
