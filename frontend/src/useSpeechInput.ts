import { useEffect, useRef, useState } from 'react';
import { SpeechInput, browserRecognition, type SpeechState } from './speech-input';

export function useSpeechInput(
  enabled: boolean,
  setText: (text: string) => void,
  onComplete: (text: string) => void,
) {
  const [state, setState] = useState<SpeechState>({ active: false, error: null });
  const speech = useRef<SpeechInput | null>(null);
  const onCompleteRef = useRef(onComplete);
  onCompleteRef.current = onComplete;
  useEffect(() => {
    const client = new SpeechInput(
      browserRecognition,
      setText,
      setState,
      (text) => onCompleteRef.current(text),
    );
    speech.current = client;
    return () => {
      client.dispose();
      speech.current = null;
    };
  }, [setText]);
  useEffect(() => {
    if (!enabled) speech.current?.cancel();
  }, [enabled]);
  return {
    ...state,
    start: (text: string, limit: number) => {
      if (enabled) speech.current?.start(text, limit);
    },
    stop: () => speech.current?.stop(),
    cancel: () => speech.current?.cancel(),
  };
}
