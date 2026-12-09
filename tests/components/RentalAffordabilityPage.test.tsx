import React from 'react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { act, cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { RentalAffordabilityPage } from '../../src/pages/RentalAffordabilityPage';
import { financeService } from '../../src/services/financeService';
import type {
  MultiPropertyComparisonResponse,
  PropertyFinancialProfile,
  SingleAffordabilityResponse,
  UserFinancialContext,
} from '../../src/types/finance';
import type { RentalListing } from '../../src/types/rental';

function createDeferred<T>() {
  let resolve!: (value: T) => void;
  let reject!: (reason?: unknown) => void;
  const promise = new Promise<T>((res, rej) => {
    resolve = res;
    reject = rej;
  });
  return { promise, resolve, reject };
}

function buildMockListing(overrides: Partial<RentalListing> = {}): RentalListing {
  return {
    id: 'listing-wf-1',
    title: '2 BHK Indiranagar Metro Flat',
    locality: 'Indiranagar',
    city: 'Bangalore',
    bhk: 2,
    propertyType: 'APARTMENT',
    rentAmount: 35000,
    depositAmount: 105000,
    areaSqft: 1150,
    furnishing: 'SEMI_FURNISHED',
    sourcePlatform: 'MagicBricks',
    listingUrl: 'https://example.com/listing-wf-1',
    fairnessScore: 80,
    fairnessLabel: 'FAIR',
    localityMedianRent: 36000,
    rentDeviationPct: -2.8,
    ...overrides,
  };
}

function buildMockSingleResponse(
  overrides: Partial<SingleAffordabilityResponse> = {}
): SingleAffordabilityResponse {
  const property: PropertyFinancialProfile = {
    propertyId: 'demo-whitefield-2bhk',
    propertyTitle: '2 BHK Whitefield Premium Gated Community',
    locality: 'Whitefield',
    monthlyRent: 28000,
    maintenanceCharges: 3500,
    utilityExpenses: 2500,
    commuteExpenses: 1500,
    otherHousingExpenses: 0,
    securityDeposit: 84000,
    brokerageFee: 0,
    movingAndSetupCosts: 6000,
  };
  const userProfile: UserFinancialContext = {
    monthlyIncome: 95000,
    nonHousingLivingExpenses: 40000,
    monthlySavingsTarget: 25000,
    currentSavings: 220000,
    customHousingRatioPercentage: 30,
  };
  return {
    property,
    userProfile,
    totalMonthlyHousingOutflow: 35500,
    nonHousingLivingExpenses: 40000,
    totalMonthlyExpenses: 75500,
    remainingDisposableCash: 19500,
    monthlySavingsTarget: 25000,
    monthlySavingsDelta: -5500,
    rentToIncomeRatio: 29.5,
    housingCostRatio: 37.4,
    totalExpenseRatio: 79.5,
    monthlyAffordabilityStatus: 'STRETCHED',
    monthlyStatusSummary: 'Housing costs consume 37.4% of income.',
    securityDeposit: 84000,
    firstMonthRent: 28000,
    brokerageFee: 0,
    movingAndSetupCosts: 6000,
    totalMoveInCost: 118000,
    currentLiquidSavings: 220000,
    remainingSavingsAfterMoveIn: 102000,
    moveInDrainPercentage: 53.6,
    postMoveInEmergencyRunwayMonths: 1.4,
    moveInAffordabilityStatus: 'MODERATE_DRAIN',
    moveInStatusSummary: 'Move-in consumes 53.6% of liquid savings.',
    overallVerdict: 'PROCEED_WITH_CAUTION',
    verdictSummary: 'Feasible, but financially tight.',
    actionableInsights: ['Build additional emergency buffer.'],
    ...overrides,
  };
}

function buildMockComparisonResponse(): MultiPropertyComparisonResponse {
  const eval1 = buildMockSingleResponse({
    property: {
      propertyId: 'comp-1',
      propertyTitle: '2 BHK Whitefield Gated Society',
      locality: 'Whitefield',
      monthlyRent: 26000,
    },
    overallVerdict: 'RECOMMENDED',
  });
  return {
    evaluatedProperties: [eval1],
    bestChoicePropertyId: 'comp-1',
    bestChoicePropertyTitle: '2 BHK Whitefield Gated Society',
    bestChoiceRationale: 'Lowest total monthly housing burden.',
    monthlyOutflowRankings: { '2 BHK Whitefield Gated Society': 32500 },
    moveInCostRankings: { '2 BHK Whitefield Gated Society': 109000 },
    annualCostRankings: { '2 BHK Whitefield Gated Society': 390000 },
    comparativeInsights: ['Best overall value.'],
  };
}

describe('RentalAffordabilityPage lifecycle', () => {
  afterEach(() => {
    vi.useRealTimers();
    cleanup();
    vi.restoreAllMocks();
  });

  it('renders empty initial state without calling evaluateAffordability or comparePropertiesAffordability on mount', () => {
    const evalSpy = vi.spyOn(financeService, 'evaluateAffordability');
    const compareSpy = vi.spyOn(financeService, 'comparePropertiesAffordability');

    render(<RentalAffordabilityPage onNavigateTab={vi.fn()} />);

    expect(
      screen.getByRole('heading', { name: /Rental Affordability Analyzer & Property Comparison/i })
    ).toBeTruthy();
    expect(screen.getByText(/Enter Your Financial Details/i)).toBeTruthy();
    expect(evalSpy).not.toHaveBeenCalled();
    expect(compareSpy).not.toHaveBeenCalled();
  });

  it('consumes pipedListing, calls onClearPipedListing, and evaluates only when income > 0', async () => {
    const mockResponse = buildMockSingleResponse({ overallVerdict: 'RECOMMENDED' });
    const evalSpy = vi
      .spyOn(financeService, 'evaluateAffordability')
      .mockResolvedValue(mockResponse);
    const clearPipedSpy = vi.fn();
    const listing = buildMockListing();

    // Case 1: Positive income + valid pipedListing triggers evaluation and clears pipedListing
    const { unmount } = render(
      <RentalAffordabilityPage
        onNavigateTab={vi.fn()}
        pipedListing={listing}
        onClearPipedListing={clearPipedSpy}
        userProfile={{ monthlyIncome: 110000 }}
      />
    );

    const titleInput = screen.getByPlaceholderText('e.g. 2 BHK Brigade Meadows') as HTMLInputElement;
    const rentInput = screen.getByPlaceholderText('e.g. 28000') as HTMLInputElement;
    expect(titleInput.value).toBe('2 BHK Indiranagar Metro Flat');
    expect(rentInput.value).toBe('35000');
    expect(clearPipedSpy).toHaveBeenCalledTimes(1);

    await waitFor(() => {
      expect(evalSpy).toHaveBeenCalledTimes(1);
    });
    expect(evalSpy.mock.calls[0][0].property.propertyId).toBe('listing-wf-1');
    expect(await screen.findByText('RECOMMENDED')).toBeTruthy();

    unmount();

    // Case 2: No income (default 0) populates property and calls onClearPipedListing without API call
    evalSpy.mockClear();
    const clearNoIncomeSpy = vi.fn();
    render(
      <RentalAffordabilityPage
        onNavigateTab={vi.fn()}
        pipedListing={listing}
        onClearPipedListing={clearNoIncomeSpy}
      />
    );

    expect(clearNoIncomeSpy).toHaveBeenCalledTimes(1);
    expect(evalSpy).not.toHaveBeenCalled();
  });

  it('preserves consumed property when rerendered with pipedListing=null and replaces when a new listing arrives', async () => {
    const evalSpy = vi
      .spyOn(financeService, 'evaluateAffordability')
      .mockResolvedValue(buildMockSingleResponse());
    const clearPipedSpy = vi.fn();

    const listingA = buildMockListing({
      id: 'listing-a',
      title: 'Listing Alpha',
      rentAmount: 32000,
    });
    const listingB = buildMockListing({
      id: 'listing-b',
      title: 'Listing Beta',
      rentAmount: 44000,
    });

    const { rerender } = render(
      <RentalAffordabilityPage
        onNavigateTab={vi.fn()}
        pipedListing={listingA}
        onClearPipedListing={clearPipedSpy}
      />
    );

    const titleInput = screen.getByPlaceholderText('e.g. 2 BHK Brigade Meadows') as HTMLInputElement;
    const rentInput = screen.getByPlaceholderText('e.g. 28000') as HTMLInputElement;

    expect(titleInput.value).toBe('Listing Alpha');
    expect(rentInput.value).toBe('32000');
    expect(clearPipedSpy).toHaveBeenCalledTimes(1);

    // Rerender after parent clears pipedListing -> null: must keep Listing Alpha
    rerender(
      <RentalAffordabilityPage
        onNavigateTab={vi.fn()}
        pipedListing={null}
        onClearPipedListing={clearPipedSpy}
      />
    );

    expect(titleInput.value).toBe('Listing Alpha');
    expect(rentInput.value).toBe('32000');
    expect(clearPipedSpy).toHaveBeenCalledTimes(1);

    // Rerender with a genuinely new Listing Beta: must replace and clear again
    rerender(
      <RentalAffordabilityPage
        onNavigateTab={vi.fn()}
        pipedListing={listingB}
        onClearPipedListing={clearPipedSpy}
      />
    );

    expect(titleInput.value).toBe('Listing Beta');
    expect(rentInput.value).toBe('44000');
    expect(clearPipedSpy).toHaveBeenCalledTimes(2);
    expect(evalSpy).not.toHaveBeenCalled();
  });

  it('invalidates stale result immediately, coalesces rapid profile edits, and recalculates once after 300 ms', async () => {
    vi.useFakeTimers();

    const initialRes = buildMockSingleResponse({ overallVerdict: 'PROCEED_WITH_CAUTION' });
    const updatedRes = buildMockSingleResponse({ overallVerdict: 'RECOMMENDED' });
    const evalSpy = vi
      .spyOn(financeService, 'evaluateAffordability')
      .mockResolvedValueOnce(initialRes)
      .mockResolvedValueOnce(updatedRes);

    render(<RentalAffordabilityPage onNavigateTab={vi.fn()} />);

    fireEvent.click(screen.getByRole('button', { name: /Load Sample Property & Profile/i }));
    await act(async () => {
      await Promise.resolve();
    });

    expect(evalSpy).toHaveBeenCalledTimes(1);
    expect(screen.getByText('PROCEED WITH CAUTION')).toBeTruthy();

    // Open profile editor and perform rapid edits
    fireEvent.click(screen.getByRole('button', { name: /Edit Financial Profile/i }));
    const incomeInput = screen.getByPlaceholderText('e.g. 95000');

    fireEvent.change(incomeInput, { target: { value: '110000' } });
    // Stale verdict cleared immediately
    expect(screen.queryByText('PROCEED WITH CAUTION')).toBeNull();
    expect(screen.getByText(/Enter Your Financial Details/i)).toBeTruthy();
    expect(evalSpy).toHaveBeenCalledTimes(1);

    act(() => {
      vi.advanceTimersByTime(200);
    });
    expect(evalSpy).toHaveBeenCalledTimes(1);

    // Second rapid edit resets the 300 ms debounce
    fireEvent.change(incomeInput, { target: { value: '125000' } });

    act(() => {
      vi.advanceTimersByTime(299);
    });
    expect(evalSpy).toHaveBeenCalledTimes(1);

    await act(async () => {
      vi.advanceTimersByTime(1);
      await Promise.resolve();
    });

    expect(evalSpy).toHaveBeenCalledTimes(2);
    expect(evalSpy.mock.calls[1][0].userProfile.monthlyIncome).toBe(125000);
    expect(screen.getByText('RECOMMENDED')).toBeTruthy();
  });

  it('cancels pending single-property debounce when switching to Multi-Property Comparison mode', async () => {
    vi.useFakeTimers();

    const evalSpy = vi
      .spyOn(financeService, 'evaluateAffordability')
      .mockResolvedValue(buildMockSingleResponse());

    render(<RentalAffordabilityPage onNavigateTab={vi.fn()} />);

    fireEvent.click(screen.getByRole('button', { name: /Load Sample Property & Profile/i }));
    await act(async () => {
      await Promise.resolve();
    });
    expect(evalSpy).toHaveBeenCalledTimes(1);

    fireEvent.click(screen.getByRole('button', { name: /Edit Financial Profile/i }));
    fireEvent.change(screen.getByPlaceholderText('e.g. 95000'), {
      target: { value: '115000' },
    });

    // Switch to Multi-Property Comparison before 300 ms elapses
    fireEvent.click(screen.getByRole('button', { name: /Multi-Property Comparison/i }));

    await act(async () => {
      vi.advanceTimersByTime(500);
      await Promise.resolve();
    });

    expect(evalSpy).toHaveBeenCalledTimes(1);
  });

  it('cancels pending debounced recalculation when component unmounts before 300 ms', async () => {
    vi.useFakeTimers();

    const evalSpy = vi
      .spyOn(financeService, 'evaluateAffordability')
      .mockResolvedValue(buildMockSingleResponse());

    const { unmount } = render(<RentalAffordabilityPage onNavigateTab={vi.fn()} />);

    fireEvent.click(screen.getByRole('button', { name: /Load Sample Property & Profile/i }));
    await act(async () => {
      await Promise.resolve();
    });
    expect(evalSpy).toHaveBeenCalledTimes(1);

    fireEvent.click(screen.getByRole('button', { name: /Edit Financial Profile/i }));
    fireEvent.change(screen.getByPlaceholderText('e.g. 95000'), {
      target: { value: '130000' },
    });

    unmount();

    await act(async () => {
      vi.advanceTimersByTime(500);
      await Promise.resolve();
    });

    expect(evalSpy).toHaveBeenCalledTimes(1);
  });

  it('aborts in-flight single-property and comparison AbortSignals on unmount', async () => {
    // 1. Single-property in-flight abort
    const singleDeferred = createDeferred<SingleAffordabilityResponse>();
    let singleSignal: AbortSignal | undefined;

    const evalSpy = vi
      .spyOn(financeService, 'evaluateAffordability')
      .mockImplementationOnce((_req, options) => {
        singleSignal = options?.signal;
        return singleDeferred.promise;
      });

    const singleRender = render(<RentalAffordabilityPage onNavigateTab={vi.fn()} />);
    fireEvent.click(screen.getByRole('button', { name: /Load Sample Property & Profile/i }));

    await waitFor(() => {
      expect(evalSpy).toHaveBeenCalledTimes(1);
    });
    expect(singleSignal).toBeDefined();
    expect(singleSignal?.aborted).toBe(false);

    singleRender.unmount();
    expect(singleSignal?.aborted).toBe(true);

    singleDeferred.resolve(buildMockSingleResponse());
    await Promise.resolve();
    cleanup();

    // 2. Multi-property comparison in-flight abort
    const compareDeferred = createDeferred<MultiPropertyComparisonResponse>();
    let compareSignal: AbortSignal | undefined;

    const compareSpy = vi
      .spyOn(financeService, 'comparePropertiesAffordability')
      .mockImplementationOnce((_req, options) => {
        compareSignal = options?.signal;
        return compareDeferred.promise;
      });

    const compareRender = render(<RentalAffordabilityPage onNavigateTab={vi.fn()} />);
    fireEvent.click(screen.getByRole('button', { name: /Multi-Property Comparison/i }));
    fireEvent.click(screen.getByRole('button', { name: /Load Sample Comparison Set/i }));

    await waitFor(() => {
      expect(compareSpy).toHaveBeenCalledTimes(1);
    });
    expect(compareSignal).toBeDefined();
    expect(compareSignal?.aborted).toBe(false);

    compareRender.unmount();
    expect(compareSignal?.aborted).toBe(true);

    compareDeferred.resolve(buildMockComparisonResponse());
    await Promise.resolve();
  });
});
