/**
 * Checks whether an unknown thrown value represents a Fetch / DOM AbortError.
 */
export function isAbortError(error: unknown): boolean {
  return (error as { name?: unknown } | null | undefined)?.name === 'AbortError';
}

export interface RequestHandle {
  seq: number;
  signal: AbortSignal;
}

export interface RequestGuard {
  /**
   * Aborts any active request, advances the monotonic sequence number, and
   * returns a fresh `{ seq, signal }` pair for the new request.
   */
  begin: () => RequestHandle;
  /**
   * Aborts any active request and increments the sequence number so pending
   * responses cannot commit state after cancellation or unmount.
   */
  cancel: () => void;
  /**
   * Returns `true` only if `seq` still matches the latest request/cancellation.
   */
  isCurrent: (seq: number) => boolean;
}

/**
 * Creates a combined monotonic sequence counter and `AbortController` manager
 * to guard async UI requests against stale overwrites and unmount leaks.
 */
export function createRequestGuard(): RequestGuard {
  let seq = 0;
  let activeController: AbortController | null = null;

  return {
    begin(): RequestHandle {
      if (activeController) {
        activeController.abort();
      }
      activeController = new AbortController();
      seq += 1;
      return { seq, signal: activeController.signal };
    },
    cancel(): void {
      seq += 1;
      if (activeController) {
        activeController.abort();
        activeController = null;
      }
    },
    isCurrent(candidateSeq: number): boolean {
      return candidateSeq === seq;
    },
  };
}

export interface DebouncedTask<TArgs extends unknown[]> {
  schedule: (...args: TArgs) => void;
  cancel: () => void;
  isPending: () => boolean;
}

/**
 * Creates a timer-backed debounced dispatcher with deterministic cleanup.
 */
export function createDebouncedTask<TArgs extends unknown[]>(
  fn: (...args: TArgs) => void,
  delayMs: number
): DebouncedTask<TArgs> {
  let timerId: ReturnType<typeof setTimeout> | null = null;

  const cancel = () => {
    if (timerId !== null) {
      clearTimeout(timerId);
      timerId = null;
    }
  };

  const schedule = (...args: TArgs) => {
    cancel();
    timerId = setTimeout(() => {
      timerId = null;
      fn(...args);
    }, delayMs);
  };

  const isPending = () => timerId !== null;

  return { schedule, cancel, isPending };
}
