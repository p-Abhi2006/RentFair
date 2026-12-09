import React from 'react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { cleanup, render } from '@testing-library/react';
import { useUnmountCleanup } from '../../src/hooks/useUnmountCleanup';

interface TestComponentProps {
  onUnmount: () => void;
  label?: string;
}

const TestComponent: React.FC<TestComponentProps> = ({ onUnmount, label }) => {
  useUnmountCleanup(onUnmount);
  return <div>{label ?? 'mounted'}</div>;
};

describe('useUnmountCleanup', () => {
  afterEach(() => {
    cleanup();
  });

  it('executes the cleanup callback exactly once when the component unmounts', () => {
    const onUnmount = vi.fn();
    const { unmount } = render(<TestComponent onUnmount={onUnmount} />);

    expect(onUnmount).not.toHaveBeenCalled();

    unmount();

    expect(onUnmount).toHaveBeenCalledTimes(1);
  });

  it('executes the latest callback rather than the initial callback on unmount', () => {
    const initialCleanup = vi.fn();
    const updatedCleanup = vi.fn();

    const { rerender, unmount } = render(<TestComponent onUnmount={initialCleanup} />);
    rerender(<TestComponent onUnmount={updatedCleanup} />);

    expect(initialCleanup).not.toHaveBeenCalled();
    expect(updatedCleanup).not.toHaveBeenCalled();

    unmount();

    expect(initialCleanup).not.toHaveBeenCalled();
    expect(updatedCleanup).toHaveBeenCalledTimes(1);
  });

  it('does not execute cleanup prematurely across multiple rerenders', () => {
    const onUnmount = vi.fn();

    const { rerender, unmount } = render(<TestComponent onUnmount={onUnmount} label="v1" />);
    rerender(<TestComponent onUnmount={onUnmount} label="v2" />);
    rerender(<TestComponent onUnmount={onUnmount} label="v3" />);

    expect(onUnmount).not.toHaveBeenCalled();

    unmount();

    expect(onUnmount).toHaveBeenCalledTimes(1);
  });
});
