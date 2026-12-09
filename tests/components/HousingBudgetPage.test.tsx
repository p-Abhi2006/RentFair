import React from 'react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { HousingBudgetPage } from '../../src/pages/HousingBudgetPage';
import { financeService } from '../../src/services/financeService';
import type { HousingBudgetResponse } from '../../src/types/finance';

function createDeferred<T>() {
  let resolve!: (value: T) => void;
  let reject!: (reason?: unknown) => void;
  const promise = new Promise<T>((res, rej) => {
    resolve = res;
    reject = rej;
  });
  return { promise, resolve, reject };
}

function buildMockBudgetResponse(
  overrides: Partial<HousingBudgetResponse> = {}
): HousingBudgetResponse {
  return {
    monthlyIncome: 120000,
    totalLivingExpenses: 30000,
    availableDisposableIncome: 90000,
    recommendedHousingBudget: 36000,
    totalMonthlyExpenses: 66000,
    disposableIncomeAfterHousing: 54000,
    estimatedMonthlySavings: 54000,
    estimatedAnnualSavings: 648000,
    monthlySavingsTarget: 20000,
    savingsTargetShortfallOrSurplus: 34000,
    rentToIncomeRatio: 30,
    totalExpenseRatio: 55,
    debtToIncomeRatio: 4.2,
    savingsRatio: 45,
    currentSavings: 300000,
    emergencyFundMonths: 4.5,
    budgetHealthStatus: 'HEALTHY',
    healthSummary: 'Healthy cash flow cushion.',
    tiers: [
      {
        tierName: 'Conservative (25%)',
        percentageOfIncome: 25,
        maxMonthlyRent: 30000,
        remainingMonthlySavings: 60000,
        description: 'Maximum savings cushion.',
      },
      {
        tierName: 'Balanced (30%)',
        percentageOfIncome: 30,
        maxMonthlyRent: 36000,
        remainingMonthlySavings: 54000,
        description: 'Standard benchmark.',
      },
    ],
    expenseCategoryBreakdown: {
      'Recommended Housing': { amount: 36000, percentageOfIncome: 30 },
    },
    actionableInsights: ['Healthy housing allocation.'],
    ...overrides,
  };
}

describe('HousingBudgetPage lifecycle', () => {
  afterEach(() => {
    cleanup();
    vi.restoreAllMocks();
  });

  it('renders empty initial state without calling calculateBudget on mount', () => {
    const calculateSpy = vi.spyOn(financeService, 'calculateBudget');

    render(<HousingBudgetPage onNavigateTab={vi.fn()} />);

    expect(
      screen.getByRole('heading', { name: /Smart Housing Budget & Cash Flow Planner/i })
    ).toBeTruthy();
    expect(screen.getByText(/No Budget Calculated Yet/i)).toBeTruthy();
    expect(calculateSpy).not.toHaveBeenCalled();
  });

  it('validates invalid monthly income before dispatching calculateBudget', () => {
    const calculateSpy = vi.spyOn(financeService, 'calculateBudget');

    render(<HousingBudgetPage onNavigateTab={vi.fn()} />);

    const submitButton = screen.getByRole('button', {
      name: /Calculate Smart Housing Budget/i,
    });
    const form = submitButton.closest('form');
    expect(form).not.toBeNull();

    // Submit with default invalid 0/empty income
    fireEvent.submit(form!);

    expect(
      screen.getByText(/Please provide a valid monthly income greater than zero\./i)
    ).toBeTruthy();
    expect(calculateSpy).not.toHaveBeenCalled();

    // Submit with negative income
    const incomeInput = screen.getByPlaceholderText('e.g. 95000');
    fireEvent.change(incomeInput, { target: { value: '-500' } });
    fireEvent.submit(form!);

    expect(
      screen.getByText(/Please provide a valid monthly income greater than zero\./i)
    ).toBeTruthy();
    expect(calculateSpy).not.toHaveBeenCalled();
  });

  it('calls financeService.calculateBudget and displays results for valid input', async () => {
    const mockResponse = buildMockBudgetResponse({
      monthlyIncome: 120000,
      recommendedHousingBudget: 36000,
      budgetHealthStatus: 'HEALTHY',
    });
    const calculateSpy = vi
      .spyOn(financeService, 'calculateBudget')
      .mockResolvedValueOnce(mockResponse);

    render(<HousingBudgetPage onNavigateTab={vi.fn()} />);

    const incomeInput = screen.getByPlaceholderText('e.g. 95000');
    fireEvent.change(incomeInput, { target: { value: '120000' } });

    const submitButton = screen.getByRole('button', {
      name: /Calculate Smart Housing Budget/i,
    });
    fireEvent.click(submitButton);

    await waitFor(() => {
      expect(calculateSpy).toHaveBeenCalledTimes(1);
    });

    expect(calculateSpy.mock.calls[0][0]).toMatchObject({ monthlyIncome: 120000 });
    expect(await screen.findByText(/Status:\s*HEALTHY/i)).toBeTruthy();
    expect(screen.getAllByText('₹36,000').length).toBeGreaterThan(0);
  });

  it('aborts an in-flight calculation signal when the component unmounts', async () => {
    const deferred = createDeferred<HousingBudgetResponse>();
    let capturedSignal: AbortSignal | undefined;

    const calculateSpy = vi
      .spyOn(financeService, 'calculateBudget')
      .mockImplementationOnce((_req, options) => {
        capturedSignal = options?.signal;
        return deferred.promise;
      });

    const { unmount } = render(<HousingBudgetPage onNavigateTab={vi.fn()} />);

    const incomeInput = screen.getByPlaceholderText('e.g. 95000');
    fireEvent.change(incomeInput, { target: { value: '100000' } });

    fireEvent.click(
      screen.getByRole('button', { name: /Calculate Smart Housing Budget/i })
    );

    await waitFor(() => {
      expect(calculateSpy).toHaveBeenCalledTimes(1);
    });

    expect(capturedSignal).toBeDefined();
    expect(capturedSignal?.aborted).toBe(false);

    unmount();

    expect(capturedSignal?.aborted).toBe(true);

    // Resolve after unmount to ensure no late unhandled rejection or crash occurs
    deferred.resolve(buildMockBudgetResponse());
    await Promise.resolve();
  });

  it('cancels an earlier overlapping request and prevents stale results from overwriting newer results', async () => {
    const firstDeferred = createDeferred<HousingBudgetResponse>();
    const secondDeferred = createDeferred<HousingBudgetResponse>();
    const signals: Array<AbortSignal | undefined> = [];

    const calculateSpy = vi
      .spyOn(financeService, 'calculateBudget')
      .mockImplementationOnce((_req, options) => {
        signals.push(options?.signal);
        return firstDeferred.promise;
      })
      .mockImplementationOnce((_req, options) => {
        signals.push(options?.signal);
        return secondDeferred.promise;
      });

    render(<HousingBudgetPage onNavigateTab={vi.fn()} />);

    fireEvent.click(screen.getByRole('button', { name: /Bangalore Tech Worker/i }));
    await waitFor(() => {
      expect(calculateSpy).toHaveBeenCalledTimes(1);
    });
    expect(signals[0]?.aborted).toBe(false);

    // Trigger second calculation before first finishes
    fireEvent.click(screen.getByRole('button', { name: /Early Career Professional/i }));
    await waitFor(() => {
      expect(calculateSpy).toHaveBeenCalledTimes(2);
    });

    expect(signals[0]?.aborted).toBe(true);
    expect(signals[1]?.aborted).toBe(false);

    // Newer request completes first
    secondDeferred.resolve(
      buildMockBudgetResponse({
        monthlyIncome: 45000,
        recommendedHousingBudget: 11250,
        budgetHealthStatus: 'BALANCED',
        tiers: [],
        expenseCategoryBreakdown: {},
      })
    );

    expect(await screen.findByText(/Status:\s*BALANCED/i)).toBeTruthy();
    expect(screen.getAllByText('₹11,250').length).toBeGreaterThan(0);

    // Stale first request resolves later and must NOT overwrite newer UI state
    firstDeferred.resolve(
      buildMockBudgetResponse({
        monthlyIncome: 95000,
        recommendedHousingBudget: 28500,
        budgetHealthStatus: 'HEALTHY',
        tiers: [],
        expenseCategoryBreakdown: {},
      })
    );
    await Promise.resolve();

    expect(screen.getByText(/Status:\s*BALANCED/i)).toBeTruthy();
    expect(screen.queryByText(/Status:\s*HEALTHY/i)).toBeNull();
    expect(screen.queryByText('₹28,500')).toBeNull();
  });

  it('cancels a pending calculation and resets the form when Clear is clicked', async () => {
    const deferred = createDeferred<HousingBudgetResponse>();
    let capturedSignal: AbortSignal | undefined;

    const calculateSpy = vi
      .spyOn(financeService, 'calculateBudget')
      .mockImplementationOnce((_req, options) => {
        capturedSignal = options?.signal;
        return deferred.promise;
      });

    render(<HousingBudgetPage onNavigateTab={vi.fn()} />);

    const incomeInput = screen.getByPlaceholderText('e.g. 95000') as HTMLInputElement;
    fireEvent.change(incomeInput, { target: { value: '120000' } });
    expect(incomeInput.value).toBe('120000');

    fireEvent.click(
      screen.getByRole('button', { name: /Calculate Smart Housing Budget/i })
    );

    await waitFor(() => {
      expect(calculateSpy).toHaveBeenCalledTimes(1);
    });
    expect(capturedSignal?.aborted).toBe(false);

    fireEvent.click(screen.getByRole('button', { name: /Clear/i }));

    expect(capturedSignal?.aborted).toBe(true);
    expect(incomeInput.value).toBe('');
    expect(screen.getByText(/No Budget Calculated Yet/i)).toBeTruthy();

    // Resolving the cancelled promise afterward must not repopulate results
    deferred.resolve(buildMockBudgetResponse());
    await Promise.resolve();

    expect(screen.getByText(/No Budget Calculated Yet/i)).toBeTruthy();
  });
});
