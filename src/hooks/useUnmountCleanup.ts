import { useEffect, useRef } from 'react';

/**
 * Registers a callback to execute on component unmount using the latest closure.
 */
export function useUnmountCleanup(cleanup: () => void): void {
  const cleanupRef = useRef(cleanup);
  cleanupRef.current = cleanup;

  useEffect(() => {
    return () => {
      cleanupRef.current();
    };
  }, []);
}
