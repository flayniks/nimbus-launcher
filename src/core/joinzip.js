'use strict';

/** Where a zip's list of files is, how long, and how many it names. */
function end(zip) {
  for (let i = zip.length - 22; i >= 0; i--) {
    if (zip.readUInt32LE(i) === 0x06054b50) return { count: zip.readUInt16LE(i + 10), size: zip.readUInt32LE(i + 12), at: zip.readUInt32LE(i + 16) };
  }
  throw new Error('Not a zip file');
}

/** One zip with everything from both (which may not share a file), without unpacking either. */
function joinZips(a, b) {
  const x = end(a);
  const y = end(b);
  const list = Buffer.from(b.subarray(y.at, y.at + y.size));
  for (let p = 0; p < list.length;) {
    list.writeUInt32LE(list.readUInt32LE(p + 42) + x.at, p + 42); // where the file itself starts
    p += 46 + list.readUInt16LE(p + 28) + list.readUInt16LE(p + 30) + list.readUInt16LE(p + 32);
  }
  const tail = Buffer.alloc(22);
  tail.writeUInt32LE(0x06054b50, 0);
  tail.writeUInt16LE(x.count + y.count, 8);
  tail.writeUInt16LE(x.count + y.count, 10);
  tail.writeUInt32LE(x.size + y.size, 12);
  tail.writeUInt32LE(x.at + y.at, 16);
  return Buffer.concat([a.subarray(0, x.at), b.subarray(0, y.at), a.subarray(x.at, x.at + x.size), list, tail]);
}

module.exports = { joinZips };
