import { describe, expect, it } from 'vitest';
import { SpeechInput, type Recognition, type RecognitionResultEvent } from './speech-input';

class FakeRecognition implements Recognition {
  lang = '';
  continuous = true;
  interimResults = false;
  onresult: Recognition['onresult'] = null;
  onerror: Recognition['onerror'] = null;
  onend: Recognition['onend'] = null;
  started = 0;
  stopped = 0;
  aborted = 0;
  start() {
    this.started++;
  }
  stop() {
    this.stopped++;
  }
  abort() {
    this.aborted++;
  }
}
function fixture() {
  const native = new FakeRecognition();
  const text: string[] = [];
  const states: { active: boolean; error: string | null }[] = [];
  const completed: string[] = [];
  const speech = new SpeechInput(
    () => native,
    (value) => text.push(value),
    (state) => states.push(state),
    (value) => completed.push(value),
  );
  const result = (...parts: string[]) =>
    native.onresult?.({
      results: parts.map((transcript) => [{ transcript }]),
    } as RecognitionResultEvent);
  return { native, speech, text, states, completed, result };
}
describe('speech input', () => {
  it('uses Vietnamese, previews results, and completes once recognition ends', () => {
    const f = fixture();
    f.speech.start('Chuyển mẹ', 500);
    expect(f.native.lang).toBe('vi-VN');
    expect(f.native.continuous).toBe(false);
    expect(f.native.interimResults).toBe(true);
    f.result('năm');
    f.result('năm trăm nghìn');
    expect(f.text).toEqual(['Chuyển mẹ năm', 'Chuyển mẹ năm trăm nghìn']);
    f.result('500 nghìn');
    expect(f.text.at(-1)).toBe('Chuyển mẹ 500 nghìn');
    f.native.onend?.();
    expect(f.states.at(-1)?.active).toBe(false);
    expect(f.completed).toEqual(['Chuyển mẹ 500 nghìn']);
    f.native.onend?.();
    expect(f.completed).toHaveLength(1);
  });
  it('does not send an empty recognition session', () => {
    const f = fixture();
    f.speech.start('typed text', 500);
    f.native.onend?.();
    expect(f.completed).toEqual([]);
    expect(f.states.at(-1)).toEqual({
      active: false,
      error: 'Chưa nghe rõ giọng nói. Bạn hãy bấm mic và thử lại.',
    });
  });
  it('does not replace or truncate text when the recognized command exceeds the limit', () => {
    const f = fixture();
    f.speech.start('Mẹ', 10);
    f.result('5000000000');
    expect(f.text).toEqual([]);
    expect(f.native.aborted).toBe(1);
    expect(f.states.at(-1)?.error).toContain('quá dài');
    expect(f.completed).toEqual([]);
  });
  it('rejects stale results after cancellation or disposal', () => {
    const f = fixture();
    f.speech.start('', 500);
    const stale = f.native.onresult;
    f.speech.cancel();
    stale?.({ results: [[{ transcript: 'không được xuất hiện' }]] });
    expect(f.text).toEqual([]);
    expect(f.native.aborted).toBe(1);
    f.speech.start('', 500);
    const late = f.native.onresult;
    f.speech.dispose();
    late?.({ results: [[{ transcript: 'late' }]] });
    expect(f.text).toEqual([]);
  });
  it('handles denied permission, missing audio, offline provider and start failure', () => {
    for (const error of ['not-allowed', 'audio-capture', 'network', 'no-speech']) {
      const f = fixture();
      f.speech.start('', 500);
      f.native.onerror?.({ error });
      expect(f.states.at(-1)?.active).toBe(false);
      expect(f.states.at(-1)?.error).toBeTruthy();
      expect(f.text).toEqual([]);
      expect(f.completed).toEqual([]);
    }
    const f = fixture();
    f.native.start = () => {
      throw new Error('blocked');
    };
    f.speech.start('', 500);
    expect(f.states.at(-1)?.error).toBeTruthy();
  });
  it('reports unsupported browsers and blocks duplicate starts', () => {
    const states: unknown[] = [];
    const unsupported = new SpeechInput(
      () => null,
      () => {},
      (state) => states.push(state),
      () => {},
    );
    unsupported.start('', 500);
    expect(states).toEqual([
      {
        active: false,
        error: 'Trình duyệt chưa hỗ trợ nhập giọng nói. Bạn vẫn có thể nhập bằng bàn phím.',
      },
    ]);
    const f = fixture();
    f.speech.start('', 500);
    f.speech.start('', 500);
    expect(f.native.started).toBe(1);
  });
});

