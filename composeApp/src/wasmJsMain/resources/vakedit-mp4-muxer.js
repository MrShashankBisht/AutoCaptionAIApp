/**
 * Pure-JS zero-dependency ISO-BMFF (MP4) Muxer for offline WebCodecs H.264 exports.
 * Commercial-safe & 100% local in-browser execution.
 */
(function (global) {
  function u32(v) {
    const b = new Uint8Array(4);
    new DataView(b.buffer).setUint32(0, v >>> 0, false);
    return b;
  }

  function u16(v) {
    const b = new Uint8Array(2);
    new DataView(b.buffer).setUint16(0, v & 0xffff, false);
    return b;
  }

  function strBytes(s) {
    const out = new Uint8Array(s.length);
    for (let i = 0; i < s.length; i++) out[i] = s.charCodeAt(i) & 0xff;
    return out;
  }

  function concat(...arrays) {
    let len = 0;
    for (const a of arrays) len += a.length;
    const out = new Uint8Array(len);
    let off = 0;
    for (const a of arrays) {
      out.set(a, off);
      off += a.length;
    }
    return out;
  }

  function box(type, ...payloads) {
    const body = concat(...payloads);
    return concat(u32(8 + body.length), strBytes(type), body);
  }

  function fullBox(type, version, flags, ...payloads) {
    const vf = new Uint8Array([version & 0xff, (flags >> 16) & 0xff, (flags >> 8) & 0xff, flags & 0xff]);
    return box(type, vf, ...payloads);
  }

  class VakEditMp4Muxer {
    constructor({ width, height, fps }) {
      this.width = width;
      this.height = height;
      this.fps = fps || 30;
      this.timescale = 90000;
      this.samples = [];
      this.avcC = null;
      this.totalMdatBytes = 0;
    }

    addVideoChunk(chunk, meta) {
      const data = new Uint8Array(chunk.byteLength);
      chunk.copyTo(data);
      if (!this.avcC && meta && meta.decoderConfig && meta.decoderConfig.description) {
        this.avcC = new Uint8Array(meta.decoderConfig.description);
      }
      const durTicks = Math.max(
        1,
        Math.round(((chunk.duration || (1000000 / this.fps)) / 1000000) * this.timescale)
      );
      this.samples.push({
        data,
        isKey: chunk.type === 'key',
        duration: durTicks
      });
      this.totalMdatBytes += data.length;
    }

    finalizeBlob() {
      const ftyp = box('ftyp', strBytes('isom'), u32(512), strBytes('isomiso2avc1mp41'));
      const totalDuration = this.samples.reduce((acc, s) => acc + s.duration, 0) || this.timescale;

      // Build mdat payload
      const mdatHeaderSize = 8;
      const mdatOffset = ftyp.length + mdatHeaderSize;
      const mdatBody = new Uint8Array(this.totalMdatBytes);
      let cursor = 0;
      const offsets = [];
      for (const s of this.samples) {
        offsets.push(mdatOffset + cursor);
        mdatBody.set(s.data, cursor);
        cursor += s.data.length;
      }
      const mdat = box('mdat', mdatBody);

      // Build minimal avcC if encoder omitted description
      const avcCPayload = this.avcC || new Uint8Array([1, 0x42, 0xe0, 0x1f, 0xff, 0xe1, 0, 0, 0x01, 0, 0]);
      const avcCBox = box('avcC', avcCPayload);

      const zeros24 = new Uint8Array(24);
      const zeros32 = new Uint8Array(32);
      const avc1 = box(
        'avc1',
        new Uint8Array(6), // reserved
        u16(1), // data_reference_index
        new Uint8Array(16), // pre_defined + reserved
        u16(this.width),
        u16(this.height),
        u32(0x00480000),
        u32(0x00480000),
        u32(0),
        u16(1),
        zeros32,
        u16(0x0018),
        u16(0xffff),
        avcCBox
      );
      const stsd = fullBox('stsd', 0, 0, u32(1), avc1);

      // stts (run-length encode durations)
      const sttsEntries = [];
      for (const s of this.samples) {
        if (sttsEntries.length && sttsEntries[sttsEntries.length - 1].dur === s.duration) {
          sttsEntries[sttsEntries.length - 1].count++;
        } else {
          sttsEntries.push({ count: 1, dur: s.duration });
        }
      }
      const sttsPayload = new Uint8Array(4 + sttsEntries.length * 8);
      const sttsView = new DataView(sttsPayload.buffer);
      sttsView.setUint32(0, sttsEntries.length, false);
      sttsEntries.forEach((e, idx) => {
        sttsView.setUint32(4 + idx * 8, e.count, false);
        sttsView.setUint32(8 + idx * 8, e.dur, false);
      });
      const stts = fullBox('stts', 0, 0, sttsPayload);

      // stss (sync/key frames)
      const syncIndices = [];
      this.samples.forEach((s, idx) => {
        if (s.isKey) syncIndices.push(idx + 1);
      });
      const stssPayload = new Uint8Array(4 + syncIndices.length * 4);
      const stssView = new DataView(stssPayload.buffer);
      stssView.setUint32(0, syncIndices.length, false);
      syncIndices.forEach((n, idx) => stssView.setUint32(4 + idx * 4, n, false));
      const stss = fullBox('stss', 0, 0, stssPayload);

      // stsc (1 chunk containing all samples)
      const stscPayload = concat(u32(1), u32(1), u32(Math.max(1, this.samples.length)), u32(1));
      const stsc = fullBox('stsc', 0, 0, stscPayload);

      // stsz
      const stszPayload = new Uint8Array(8 + this.samples.length * 4);
      const stszView = new DataView(stszPayload.buffer);
      stszView.setUint32(0, 0, false);
      stszView.setUint32(4, this.samples.length, false);
      this.samples.forEach((s, idx) => stszView.setUint32(8 + idx * 4, s.data.length, false));
      const stsz = fullBox('stsz', 0, 0, stszPayload);

      // stco
      const stco = fullBox('stco', 0, 0, u32(1), u32(mdatOffset));

      const stbl = box('stbl', stsd, stts, stss, stsc, stsz, stco);
      const urlBox = fullBox('url ', 0, 1);
      const dref = fullBox('dref', 0, 0, u32(1), urlBox);
      const dinf = box('dinf', dref);
      const vmhd = fullBox('vmhd', 0, 1, new Uint8Array(8));
      const minf = box('minf', vmhd, dinf, stbl);

      const mdhd = fullBox('mdhd', 0, 0, u32(0), u32(0), u32(this.timescale), u32(totalDuration), u16(0x55c4), u16(0));
      const hdlr = fullBox('hdlr', 0, 0, u32(0), strBytes('vide'), new Uint8Array(12), strBytes('VideoHandler\0'));
      const mdia = box('mdia', mdhd, hdlr, minf);

      const identityMatrix = concat(
        u32(0x00010000), u32(0), u32(0),
        u32(0), u32(0x00010000), u32(0),
        u32(0), u32(0), u32(0x40000000)
      );
      const tkhd = fullBox(
        'tkhd', 0, 3,
        u32(0), u32(0), u32(1), u32(0), u32(totalDuration),
        new Uint8Array(8), u16(0), u16(0), u16(0), u16(0),
        identityMatrix,
        u32(this.width << 16), u32(this.height << 16)
      );
      const trak = box('trak', tkhd, mdia);

      const mvhd = fullBox(
        'mvhd', 0, 0,
        u32(0), u32(0), u32(this.timescale), u32(totalDuration),
        u32(0x00010000), u16(0x0100), new Uint8Array(10),
        identityMatrix,
        zeros24,
        u32(2)
      );
      const moov = box('moov', mvhd, trak);

      return new Blob([ftyp, mdat, moov], { type: 'video/mp4' });
    }
  }

  global.VakEditMp4Muxer = VakEditMp4Muxer;
})(window);
