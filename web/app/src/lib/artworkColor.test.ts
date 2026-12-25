import { afterEach, describe, expect, it, vi } from 'vitest';
import { measureOnce } from './artworkColor';

function stubArtwork(decode: () => Promise<void>) {
  const drawImage = vi.fn();
  const context = { drawImage, getImageData: () => ({ data: new Uint8ClampedArray(256).fill(128) }) };
  vi.stubGlobal('Image', class { decode = decode; });
  vi.stubGlobal('document', { createElement: () => ({ getContext: () => context }) });
  return drawImage;
}

afterEach(() => { vi.unstubAllGlobals(); });

describe('measureOnce', () => {
  it('shares in-flight work only for the same URL', async () => {
    const decode = vi.fn().mockResolvedValue(undefined);
    const drawImage = stubArtwork(decode);
    const first = measureOnce('https://example.com/shared.jpg');
    const same = measureOnce('https://example.com/shared.jpg');
    const other = measureOnce('https://example.com/other.jpg');
    expect(same).toBe(first);
    expect(other).not.toBe(first);
    expect(decode).toHaveBeenCalledTimes(2);
    await Promise.all([first, same, other]);
    expect(drawImage).toHaveBeenCalledTimes(2);
  });
  it('allows a retry after a failed decode', async () => {
    const decode = vi.fn().mockRejectedValueOnce(new Error('decode failed')).mockResolvedValue(undefined);
    const drawImage = stubArtwork(decode);
    const url = 'https://example.com/retry.jpg';
    await expect(measureOnce(url)).rejects.toThrow('decode failed');
    await expect(measureOnce(url)).resolves.toBeDefined();
    expect(decode).toHaveBeenCalledTimes(2);
    expect(drawImage).toHaveBeenCalledTimes(1);
  });
});
