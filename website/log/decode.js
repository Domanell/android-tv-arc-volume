/**
 * Unpacks the digits after the # of a debug log link. The format is described in LogShare.java,
 * which writes it.
 */

const FORMAT = 1;
const VOLUME_MARK = '\u0001';

/** Undoes the 4 digits per 13 bits; the last 1 bit closes the data. */
const toBytes = (digits) => {
  let bits = '';
  for (let i = 0; i < digits.length; i += 4) {
    bits += Number(digits.slice(i, i + 4)).toString(2).padStart(13, '0');
  }
  const length = bits.lastIndexOf('1');
  if (digits.length % 4 || length < 8 || length % 8) throw new Error('The link is cut.');
  return Uint8Array.from({ length: length / 8 }, (_, i) => parseInt(bits.substr(i * 8, 8), 2));
};

const inflate = async (bytes) => {
  const stream = new Blob([bytes]).stream().pipeThrough(new DecompressionStream('deflate'));
  return new Uint8Array(await new Response(stream).arrayBuffer());
};

/**
 * The state of the TV as text, and the events as the TV prints them, oldest first. Rejects when the
 * digits are damaged.
 */
export const decode = async (digits) => {
  const data = await inflate(toBytes(digits));
  let at = 0;
  const number = () => {
    let value = 0;
    for (let shift = 0; ; shift += 7) {
      if (at >= data.length) throw new Error('The data ends too early.');
      const byte = data[at++];
      value |= (byte & 127) << shift;
      if (byte < 128) return value;
    }
  };
  const text = () => {
    const length = number();
    at += length;
    return new TextDecoder().decode(data.subarray(at - length, at));
  };

  if (number() !== FORMAT) throw new Error('This page does not know the format of the log.');
  const state = text();
  const count = number();
  const first = number();
  const patterns = text().split('\n');
  const indexes = Array.from({ length: count }, number);
  const gaps = Array.from({ length: count }, number);
  let halves = 0;
  const events = indexes.map((index, i) => {
    const line = patterns[index].replaceAll(VOLUME_MARK, () => {
      const change = number();
      halves += (change >>> 1) ^ -(change & 1);
      return halves / 2;
    });
    const gap = gaps[i] ? `+${gaps[i] - 1}ms` : 'start';
    return `#${String(first + i).padEnd(3)} ${gap.padEnd(8)} ${line}`;
  });
  return { state: state.trimEnd(), events };
};

export const toText = ({ state, events }) =>
  `${state}\n\n${events.length ? `Events, oldest first\n${events.join('\n')}` : 'No events'}\n`;
