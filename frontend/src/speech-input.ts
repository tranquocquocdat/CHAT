export type RecognitionResultEvent = {
  results: ArrayLike<ArrayLike<{ transcript: string }>>;
};
export interface Recognition {
  lang: string;
  continuous: boolean;
  interimResults: boolean;
  onresult: ((event: RecognitionResultEvent) => void) | null;
  onerror: ((event: { error: string }) => void) | null;
  onend: (() => void) | null;
  start(): void;
  stop(): void;
  abort(): void;
}
export type SpeechState = { active: boolean; error: string | null };
type SpeechWindow = Window & {
  SpeechRecognition?: new () => Recognition;
  webkitSpeechRecognition?: new () => Recognition;
};
export function browserRecognition(): Recognition | null {
  if (typeof window === 'undefined') return null;
  const browser = window as SpeechWindow;
  const Constructor = browser.SpeechRecognition || browser.webkitSpeechRecognition;
  return Constructor ? new Constructor() : null;
}
const errors: Record<string, string> = {
  'not-allowed': 'Bạn chưa cho phép dùng microphone. Hãy kiểm tra quyền micro của trang.',
  'service-not-allowed': 'Dịch vụ nhận giọng nói chưa được phép trên trình duyệt này.',
  'audio-capture': 'Không nhận được microphone. Hãy kiểm tra thiết bị và quyền truy cập.',
  network: 'Chưa kết nối được dịch vụ nhận giọng nói. Bạn có thể thử lại hoặc nhập bằng bàn phím.',
  'no-speech': 'Chưa nghe rõ giọng nói. Bạn hãy bấm mic và thử lại.',
  'language-not-supported': 'Trình duyệt chưa hỗ trợ nhận giọng nói tiếng Việt.',
};

/** One user-triggered dictation session. Audio is not stored and each result is sent once. */
export class SpeechInput {
  private current: Recognition | null = null;
  private generation = 0;
  constructor(
    private readonly create: () => Recognition | null,
    private readonly onText: (text: string) => void,
    private readonly onState: (state: SpeechState) => void,
    private readonly onComplete: (text: string) => void,
  ) {}

  start(base: string, limit: number) {
    if (this.current) return;
    const token = ++this.generation;
    try {
      const recognition = this.create();
      if (!recognition) {
        this.onState({
          active: false,
          error: 'Trình duyệt chưa hỗ trợ nhập giọng nói. Bạn vẫn có thể nhập bằng bàn phím.',
        });
        return;
      }
      this.current = recognition;
      const valid = () => token === this.generation && this.current === recognition;
      let completedText = '';
      recognition.lang = 'vi-VN';
      recognition.continuous = false;
      recognition.interimResults = true;
      recognition.onresult = (event) => {
        if (!valid()) return;
        const transcript = Array.from(event.results, (result) => result[0]?.transcript || '')
          .join(' ')
          .trim();
        if (!transcript) return;
        const next = [base.trimEnd(), transcript].filter(Boolean).join(' ');
        if (next.length > limit) {
          this.cancel();
          this.onState({
            active: false,
            error: `Nội dung nói quá dài (tối đa ${limit} ký tự). Hãy nói ngắn hơn hoặc sửa văn bản trước khi gửi.`,
          });
        } else {
          completedText = next;
          this.onText(next);
        }
      };
      recognition.onerror = ({ error }) => {
        if (!valid()) return;
        this.cancel();
        this.onState({
          active: false,
          error:
            error === 'aborted'
              ? null
              : errors[error] ||
                'Chưa nhận được giọng nói. Bạn hãy thử lại hoặc nhập bằng bàn phím.',
        });
      };
      recognition.onend = () => {
        if (valid()) {
          this.detach();
          this.onState({
            active: false,
            error: completedText ? null : errors['no-speech'],
          });
          if (completedText) this.onComplete(completedText);
        }
      };
      this.onState({ active: true, error: null });
      recognition.start();
    } catch {
      this.cancel();
      this.onState({
        active: false,
        error: 'Chưa bật được microphone. Hãy kiểm tra quyền micro rồi thử lại.',
      });
    }
  }
  stop() {
    try {
      this.current?.stop();
    } catch {
      this.cancel();
    }
  }
  private detach() {
    const recognition = this.current;
    this.current = null;
    if (recognition) recognition.onresult = recognition.onerror = recognition.onend = null;
    return recognition;
  }
  cancel() {
    ++this.generation;
    const recognition = this.detach();
    try {
      recognition?.abort();
    } catch {
      /* Already stopped by the browser. */
    }
    this.onState({ active: false, error: null });
  }
  dispose() {
    ++this.generation;
    const recognition = this.detach();
    try {
      recognition?.abort();
    } catch {
      /* Component is already leaving. */
    }
  }
}
