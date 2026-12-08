import React, { useRef, useState } from 'react';
import { HousingBudgetRequest, HousingBudgetResponse } from '../types/finance';
import { financeService, EMPTY_BUDGET_REQUEST } from '../services/financeService';
import { formatInr } from '../utils/formatters';
import { createRequestGuard, isAbortError } from '../utils/requestLifecycle';
import {
  isOptionalNonNegativeFinite,
  isPositiveFinite,
} from '../utils/affordabilityState';
import { useUnmountCleanup } from '../hooks/useUnmountCleanup';
import { NavTab } from '../components/layout/Navbar';
import {
  Wallet,
  ShieldAlert,
  ShieldCheck,
  CheckCircle2,
  AlertTriangle,
  ArrowRight,
  Sparkles,
  Sliders,
  PiggyBank,
  RefreshCw,
  Building2,
  TrendingUp,
  Percent,
} from 'lucide-react';

interface HousingBudgetPageProps {
  onNavigateTab: (tab: NavTab) => void;
  onApplyBudgetToSearch?: (maxRent: number) => void;
  form?: HousingBudgetRequest;
  result?: HousingBudgetResponse | null;
  onFormChange?: (nextForm: HousingBudgetRequest) => void;
  onResultChange?: (nextResult: HousingBudgetResponse | null) => void;
}

interface HousingBudgetPageContentProps {
  onNavigateTab: (tab: NavTab) => void;
  onApplyBudgetToSearch?: (maxRent: number) => void;
  form: HousingBudgetRequest;
  result: HousingBudgetResponse | null;
  setForm: (
    nextOrUpdater: HousingBudgetRequest | ((prev: HousingBudgetRequest) => HousingBudgetRequest)
  ) => void;
  setResult: (nextResult: HousingBudgetResponse | null) => void;
}

export const HousingBudgetPage: React.FC<HousingBudgetPageProps> = ({
  onNavigateTab,
  onApplyBudgetToSearch,
  form: controlledForm,
  result: controlledResult,
  onFormChange,
  onResultChange,
}) => {
  const [form, setForm] = useState<HousingBudgetRequest>(EMPTY_BUDGET_REQUEST);
  const [result, setResult] = useState<HousingBudgetResponse | null>(null);

  if (controlledForm !== undefined && onFormChange) {
    return (
      <HousingBudgetPageContent
        onNavigateTab={onNavigateTab}
        onApplyBudgetToSearch={onApplyBudgetToSearch}
        form={controlledForm}
        result={controlledResult !== undefined ? controlledResult : null}
        setForm={(nextOrUpdater) => {
          const next =
            typeof nextOrUpdater === 'function' ? nextOrUpdater(controlledForm) : nextOrUpdater;
          onFormChange(next);
        }}
        setResult={(nextResult) => {
          onResultChange?.(nextResult);
        }}
      />
    );
  }

  return (
    <HousingBudgetPageContent
      onNavigateTab={onNavigateTab}
      onApplyBudgetToSearch={onApplyBudgetToSearch}
      form={form}
      result={result}
      setForm={setForm}
      setResult={setResult}
    />
  );
};

const HousingBudgetPageContent: React.FC<HousingBudgetPageContentProps> = ({
  onNavigateTab,
  onApplyBudgetToSearch,
  form,
  result,
  setForm,
  setResult,
}) => {
  const [isCalculating, setIsCalculating] = useState<boolean>(false);
  const [error, setError] = useState<string | null>(null);
  const requestGuardRef = useRef(createRequestGuard());

  useUnmountCleanup(() => {
    requestGuardRef.current.cancel();
  });

  const handleInputChange = (field: keyof HousingBudgetRequest, rawValue: string) => {
    const parsed = rawValue === '' ? undefined : Number(rawValue);
    setForm((prev) => ({
      ...prev,
      [field]: field === 'monthlyIncome' ? (parsed ?? 0) : parsed,
    }));
  };

  const handlePreset = (preset: HousingBudgetRequest) => {
    setForm(preset);
    handleCalculate(preset);
  };

  const handleClearForm = () => {
    requestGuardRef.current.cancel();
    setIsCalculating(false);
    setForm(EMPTY_BUDGET_REQUEST);
    setResult(null);
    setError(null);
  };

  const handleCalculate = async (payloadToUse?: HousingBudgetRequest) => {
    const payload = payloadToUse || form;
    if (!isPositiveFinite(payload.monthlyIncome)) {
      requestGuardRef.current.cancel();
      setIsCalculating(false);
      setError('Please provide a valid monthly income greater than zero.');
      return;
    }

    const optionalFields: Array<{ key: keyof HousingBudgetRequest; label: string }> = [
      { key: 'foodExpenses', label: 'Food expenses' },
      { key: 'transportationExpenses', label: 'Transportation expenses' },
      { key: 'utilityExpenses', label: 'Utility expenses' },
      { key: 'debtObligations', label: 'Debt obligations' },
      { key: 'otherExpenses', label: 'Other expenses' },
      { key: 'currentSavings', label: 'Current savings' },
      { key: 'monthlySavingsTarget', label: 'Monthly savings goal' },
    ];

    for (const field of optionalFields) {
      if (!isOptionalNonNegativeFinite(payload[field.key])) {
        requestGuardRef.current.cancel();
        setIsCalculating(false);
        setError(`${field.label} must be a valid non-negative number.`);
        return;
      }
    }

    if (
      payload.customHousingRatioPercentage !== undefined &&
      payload.customHousingRatioPercentage !== null &&
      (typeof payload.customHousingRatioPercentage !== 'number' ||
        !Number.isFinite(payload.customHousingRatioPercentage) ||
        payload.customHousingRatioPercentage < 10 ||
        payload.customHousingRatioPercentage > 60)
    ) {
      requestGuardRef.current.cancel();
      setIsCalculating(false);
      setError('Custom housing ratio percentage must be between 10% and 60%.');
      return;
    }

    const { seq, signal } = requestGuardRef.current.begin();
    setIsCalculating(true);
    setError(null);

    try {
      const data = await financeService.calculateBudget(payload, { signal });
      if (signal.aborted || !requestGuardRef.current.isCurrent(seq)) {
        return;
      }
      setResult(data);
    } catch (err: any) {
      if (isAbortError(err) || !requestGuardRef.current.isCurrent(seq)) {
        return;
      }
      setError(err?.message || 'Failed to calculate housing budget. Please check your connection.');
    } finally {
      if (requestGuardRef.current.isCurrent(seq)) {
        setIsCalculating(false);
      }
    }
  };

  const handleApplyToExplore = () => {
    if (result && result.recommendedHousingBudget > 0) {
      if (onApplyBudgetToSearch) {
        onApplyBudgetToSearch(Math.round(result.recommendedHousingBudget));
      }
      onNavigateTab('explore');
    }
  };

  const getStatusColor = (status: string) => {
    switch (status) {
      case 'HEALTHY':
        return {
          bg: 'bg-emerald-950/60 border-emerald-500/40 text-emerald-300',
          badge: 'bg-emerald-500/20 text-emerald-300 border-emerald-500/30',
          icon: ShieldCheck,
        };
      case 'BALANCED':
        return {
          bg: 'bg-sky-950/60 border-sky-500/40 text-sky-300',
          badge: 'bg-sky-500/20 text-sky-300 border-sky-500/30',
          icon: CheckCircle2,
        };
      case 'STRETCHED':
        return {
          bg: 'bg-amber-950/60 border-amber-500/40 text-amber-300',
          badge: 'bg-amber-500/20 text-amber-300 border-amber-500/30',
          icon: AlertTriangle,
        };
      case 'DEFICIT':
      default:
        return {
          bg: 'bg-rose-950/60 border-rose-500/40 text-rose-300',
          badge: 'bg-rose-500/20 text-rose-300 border-rose-500/30',
          icon: ShieldAlert,
        };
    }
  };

  return (
    <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8 py-8 font-sans">
      {/* Page Header */}
      <div className="mb-8">
        <div className="flex items-center gap-2 mb-2">
          <span className="px-2.5 py-0.5 rounded-full text-xs font-semibold uppercase tracking-wider bg-teal-500/10 text-teal-400 border border-teal-500/20">
            Module 1: Personal Financial Intelligence
          </span>
          <span className="text-xs text-slate-400">Deterministic Java Engine</span>
        </div>
        <h1 className="text-2xl sm:text-3xl font-bold text-white tracking-tight flex items-center gap-3">
          <Wallet className="w-8 h-8 text-teal-400" />
          Smart Housing Budget & Cash Flow Planner
        </h1>
        <p className="text-sm text-slate-300 max-w-3xl mt-2 leading-relaxed">
          Rent is only one line item in your cost of living. Calculate your real housing budget by balancing
          take-home income against fixed overhead, debt obligations, and wealth accumulation goals.
        </p>
      </div>

      {/* Preset Quick-Buttons */}
      <div className="mb-6 flex flex-wrap items-center gap-2">
        <span className="text-xs text-slate-400 font-medium flex items-center gap-1.5 mr-1">
          <Sparkles className="w-3.5 h-3.5 text-amber-400" /> Sample Profiles:
        </span>
        <button
          type="button"
          onClick={() =>
            handlePreset({
              monthlyIncome: 95000,
              foodExpenses: 14000,
              transportationExpenses: 6000,
              utilityExpenses: 4500,
              debtObligations: 10000,
              otherExpenses: 5500,
              currentSavings: 220000,
              monthlySavingsTarget: 25000,
              customHousingRatioPercentage: 30,
            })
          }
          className="text-xs px-3 py-1.5 rounded-lg bg-slate-800/80 hover:bg-slate-700 text-slate-200 border border-slate-700 transition"
        >
          Bangalore Tech Worker (₹95k/mo)
        </button>
        <button
          type="button"
          onClick={() =>
            handlePreset({
              monthlyIncome: 45000,
              foodExpenses: 9000,
              transportationExpenses: 3500,
              utilityExpenses: 2500,
              debtObligations: 5000,
              otherExpenses: 3000,
              currentSavings: 60000,
              monthlySavingsTarget: 10000,
              customHousingRatioPercentage: 25,
            })
          }
          className="text-xs px-3 py-1.5 rounded-lg bg-slate-800/80 hover:bg-slate-700 text-slate-200 border border-slate-700 transition"
        >
          Early Career Professional (₹45k/mo)
        </button>
        <button
          type="button"
          onClick={() =>
            handlePreset({
              monthlyIncome: 180000,
              foodExpenses: 25000,
              transportationExpenses: 12000,
              utilityExpenses: 8000,
              debtObligations: 28000,
              otherExpenses: 15000,
              currentSavings: 650000,
              monthlySavingsTarget: 45000,
              customHousingRatioPercentage: 28,
            })
          }
          className="text-xs px-3 py-1.5 rounded-lg bg-slate-800/80 hover:bg-slate-700 text-slate-200 border border-slate-700 transition"
        >
          Dual-Income Family (₹180k/mo)
        </button>
      </div>

      <div className="grid grid-cols-1 lg:grid-cols-12 gap-8">
        {/* Left Column: Form Controls (5 Cols) */}
        <div className="lg:col-span-5 space-y-6">
          <form
            onSubmit={(e) => {
              e.preventDefault();
              handleCalculate();
            }}
            className="rounded-2xl bg-slate-900/90 border border-slate-800 p-6 shadow-xl space-y-5"
          >
            <div className="flex items-center justify-between border-b border-slate-800 pb-3">
              <h2 className="text-sm font-semibold uppercase tracking-wider text-slate-200 flex items-center gap-2">
                <Sliders className="w-4 h-4 text-teal-400" />
                Financial Inputs
              </h2>
              <button
                type="button"
                onClick={handleClearForm}
                className="text-xs text-slate-400 hover:text-teal-300 flex items-center gap-1 transition"
                title="Clear all fields"
              >
                <RefreshCw className="w-3 h-3" /> Clear
              </button>
            </div>

            {/* Income Section */}
            <div>
              <label className="block text-xs font-semibold text-slate-300 mb-1.5">
                Net Monthly Take-Home Income <span className="text-rose-400">*</span>
              </label>
              <div className="relative">
                <div className="absolute inset-y-0 left-0 pl-3 flex items-center pointer-events-none text-slate-400 font-mono text-sm">
                  ₹
                </div>
                <input
                  type="number"
                  min="1"
                  step="any"
                  required
                  value={form.monthlyIncome || ''}
                  onChange={(e) => handleInputChange('monthlyIncome', e.target.value)}
                  className="w-full pl-8 pr-4 py-2.5 rounded-xl bg-slate-950 border border-slate-700 text-white font-mono text-sm focus:border-teal-400 focus:outline-none focus:ring-1 focus:ring-teal-400"
                  placeholder="e.g. 95000"
                />
              </div>
              <p className="text-[11px] text-slate-400 mt-1">Post-tax salary credited to your bank account.</p>
            </div>

            {/* Non-Housing Expenses */}
            <div className="border-t border-slate-800/80 pt-4 space-y-3.5">
              <h3 className="text-xs font-semibold text-teal-400 uppercase tracking-wider">
                Non-Housing Living Commitments
              </h3>

              <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
                <div>
                  <label className="block text-xs text-slate-300 mb-1">Food & Groceries</label>
                  <div className="relative">
                    <span className="absolute inset-y-0 left-0 pl-3 flex items-center pointer-events-none text-slate-400 text-xs font-mono">
                      ₹
                    </span>
                    <input
                      type="number"
                      min="0"
                      step="any"
                      value={form.foodExpenses ?? ''}
                      onChange={(e) => handleInputChange('foodExpenses', e.target.value)}
                      placeholder="e.g. 14000"
                      className="w-full pl-7 pr-3 py-1.5 rounded-lg bg-slate-950 border border-slate-700 text-white text-xs font-mono focus:border-teal-400 focus:outline-none"
                    />
                  </div>
                </div>

                <div>
                  <label className="block text-xs text-slate-300 mb-1">Commute & Transit</label>
                  <div className="relative">
                    <span className="absolute inset-y-0 left-0 pl-3 flex items-center pointer-events-none text-slate-400 text-xs font-mono">
                      ₹
                    </span>
                    <input
                      type="number"
                      min="0"
                      step="any"
                      value={form.transportationExpenses ?? ''}
                      onChange={(e) => handleInputChange('transportationExpenses', e.target.value)}
                      placeholder="e.g. 6000"
                      className="w-full pl-7 pr-3 py-1.5 rounded-lg bg-slate-950 border border-slate-700 text-white text-xs font-mono focus:border-teal-400 focus:outline-none"
                    />
                  </div>
                </div>

                <div>
                  <label className="block text-xs text-slate-300 mb-1">Utilities & Phone</label>
                  <div className="relative">
                    <span className="absolute inset-y-0 left-0 pl-3 flex items-center pointer-events-none text-slate-400 text-xs font-mono">
                      ₹
                    </span>
                    <input
                      type="number"
                      min="0"
                      step="any"
                      value={form.utilityExpenses ?? ''}
                      onChange={(e) => handleInputChange('utilityExpenses', e.target.value)}
                      placeholder="e.g. 4500"
                      className="w-full pl-7 pr-3 py-1.5 rounded-lg bg-slate-950 border border-slate-700 text-white text-xs font-mono focus:border-teal-400 focus:outline-none"
                    />
                  </div>
                </div>

                <div>
                  <label className="block text-xs text-slate-300 mb-1">Debt & Loan EMIs</label>
                  <div className="relative">
                    <span className="absolute inset-y-0 left-0 pl-3 flex items-center pointer-events-none text-slate-400 text-xs font-mono">
                      ₹
                    </span>
                    <input
                      type="number"
                      min="0"
                      step="any"
                      value={form.debtObligations ?? ''}
                      onChange={(e) => handleInputChange('debtObligations', e.target.value)}
                      placeholder="e.g. 10000"
                      className="w-full pl-7 pr-3 py-1.5 rounded-lg bg-slate-950 border border-slate-700 text-white text-xs font-mono focus:border-teal-400 focus:outline-none"
                    />
                  </div>
                </div>
              </div>

              <div>
                <label className="block text-xs text-slate-300 mb-1">Other Discretionary & Lifestyle</label>
                <div className="relative">
                  <span className="absolute inset-y-0 left-0 pl-3 flex items-center pointer-events-none text-slate-400 text-xs font-mono">
                    ₹
                  </span>
                  <input
                    type="number"
                    min="0"
                    step="any"
                    value={form.otherExpenses ?? ''}
                    onChange={(e) => handleInputChange('otherExpenses', e.target.value)}
                    placeholder="e.g. 5500"
                    className="w-full pl-7 pr-3 py-1.5 rounded-lg bg-slate-950 border border-slate-700 text-white text-xs font-mono focus:border-teal-400 focus:outline-none"
                  />
                </div>
              </div>
            </div>

            {/* Savings & Reserves */}
            <div className="border-t border-slate-800/80 pt-4 space-y-3">
              <h3 className="text-xs font-semibold text-teal-400 uppercase tracking-wider flex items-center gap-1.5">
                <PiggyBank className="w-3.5 h-3.5" /> Savings & Wealth Targets
              </h3>

              <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
                <div>
                  <label className="block text-xs text-slate-300 mb-1">Target Monthly Savings</label>
                  <div className="relative">
                    <span className="absolute inset-y-0 left-0 pl-3 flex items-center pointer-events-none text-slate-400 text-xs font-mono">
                      ₹
                    </span>
                    <input
                      type="number"
                      min="0"
                      step="any"
                      value={form.monthlySavingsTarget ?? ''}
                      onChange={(e) => handleInputChange('monthlySavingsTarget', e.target.value)}
                      placeholder="e.g. 25000"
                      className="w-full pl-7 pr-3 py-1.5 rounded-lg bg-slate-950 border border-slate-700 text-white text-xs font-mono focus:border-teal-400 focus:outline-none"
                    />
                  </div>
                </div>

                <div>
                  <label className="block text-xs text-slate-300 mb-1">Liquid Bank Savings</label>
                  <div className="relative">
                    <span className="absolute inset-y-0 left-0 pl-3 flex items-center pointer-events-none text-slate-400 text-xs font-mono">
                      ₹
                    </span>
                    <input
                      type="number"
                      min="0"
                      step="any"
                      value={form.currentSavings ?? ''}
                      onChange={(e) => handleInputChange('currentSavings', e.target.value)}
                      placeholder="e.g. 220000"
                      className="w-full pl-7 pr-3 py-1.5 rounded-lg bg-slate-950 border border-slate-700 text-white text-xs font-mono focus:border-teal-400 focus:outline-none"
                    />
                  </div>
                </div>
              </div>
            </div>

            {/* Configurable Affordability Threshold */}
            <div className="border-t border-slate-800/80 pt-4 space-y-2">
              <div className="flex items-center justify-between">
                <label className="text-xs font-semibold text-slate-200 flex items-center gap-1.5">
                  <Percent className="w-3.5 h-3.5 text-teal-400" />
                  Housing Ratio Ceiling
                </label>
                <span className="text-xs font-mono font-bold text-teal-400 bg-teal-500/10 px-2 py-0.5 rounded border border-teal-500/20">
                  {form.customHousingRatioPercentage || 30}% of income
                </span>
              </div>
              <input
                type="range"
                min="15"
                max="50"
                step="1"
                value={form.customHousingRatioPercentage || 30}
                onChange={(e) => handleInputChange('customHousingRatioPercentage', e.target.value)}
                className="w-full accent-teal-400 h-1.5 bg-slate-750 rounded-lg cursor-pointer"
              />
              <div className="flex justify-between text-[10px] text-slate-400 font-mono">
                <span>15% (Ultra-Conservative)</span>
                <span>30% (Standard Benchmark)</span>
                <span>50% (High Burden)</span>
              </div>
              <p className="text-[11px] text-slate-400">
                Configure your personalized housing cap. RentFair avoids treating 30% as an inflexible law.
              </p>
            </div>

            {/* Error Message */}
            {error && (
              <div className="rounded-xl bg-rose-950/60 border border-rose-500/40 p-3 text-xs text-rose-300 flex items-center gap-2">
                <AlertTriangle className="w-4 h-4 text-rose-400 shrink-0" />
                <span>{error}</span>
              </div>
            )}

            {/* Submit Button */}
            <button
              type="submit"
              disabled={isCalculating}
              className="w-full py-3 rounded-xl bg-teal-500 hover:bg-teal-400 text-slate-950 font-bold text-sm tracking-wide transition shadow-lg shadow-teal-500/20 flex items-center justify-center gap-2 disabled:opacity-50"
            >
              {isCalculating ? (
                <>
                  <RefreshCw className="w-4 h-4 animate-spin" />
                  Computing Precision Budget...
                </>
              ) : (
                <>
                  <TrendingUp className="w-4 h-4" />
                  Calculate Smart Housing Budget
                </>
              )}
            </button>
          </form>
        </div>

        {/* Right Column: Calculated Results (7 Cols) */}
        <div className="lg:col-span-7 space-y-6">
          {result ? (
            <>
              {/* Executive Health Banner */}
              {(() => {
                const styling = getStatusColor(result.budgetHealthStatus);
                const IconComponent = styling.icon;
                return (
                  <div className={`rounded-2xl border p-5 sm:p-6 ${styling.bg} shadow-xl`}>
                    <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3 mb-2">
                      <div className="flex items-center gap-2.5">
                        <IconComponent className="w-6 h-6 shrink-0" />
                        <div>
                          <span className="text-[11px] uppercase tracking-wider font-semibold opacity-80">
                            Financial Health Diagnosis
                          </span>
                          <h3 className="text-lg font-bold">Status: {result.budgetHealthStatus}</h3>
                        </div>
                      </div>
                      <span className={`px-3 py-1 rounded-full text-xs font-bold border ${styling.badge} self-start sm:self-auto`}>
                        {result.totalExpenseRatio}% Total Outflow Ratio
                      </span>
                    </div>
                    <p className="text-xs sm:text-sm mt-2 opacity-90 leading-relaxed">
                      {result.healthSummary}
                    </p>
                  </div>
                );
              })()}

              {/* 4 Primary Metric Cards */}
              <div className="grid grid-cols-2 sm:grid-cols-4 gap-3.5">
                <div className="rounded-xl bg-slate-900/90 border border-slate-800 p-4">
                  <span className="text-[10px] uppercase font-semibold text-slate-400 block mb-1">
                    Recommended Housing
                  </span>
                  <div className="text-lg sm:text-xl font-bold font-mono text-teal-300">
                    {formatInr(result.recommendedHousingBudget)}
                  </div>
                  <span className="text-[11px] text-teal-400/80 font-mono">
                    {result.rentToIncomeRatio}% of income
                  </span>
                </div>

                <div className="rounded-xl bg-slate-900/90 border border-slate-800 p-4">
                  <span className="text-[10px] uppercase font-semibold text-slate-400 block mb-1">
                    Living Commitments
                  </span>
                  <div className="text-lg sm:text-xl font-bold font-mono text-slate-200">
                    {formatInr(result.totalLivingExpenses)}
                  </div>
                  <span className="text-[11px] text-slate-400 font-mono">Non-housing overhead</span>
                </div>

                <div className="rounded-xl bg-slate-900/90 border border-slate-800 p-4">
                  <span className="text-[10px] uppercase font-semibold text-slate-400 block mb-1">
                    Monthly Savings
                  </span>
                  <div className="text-lg sm:text-xl font-bold font-mono text-emerald-300">
                    {formatInr(result.estimatedMonthlySavings)}
                  </div>
                  <span className="text-[11px] text-emerald-400/80 font-mono">
                    {result.savingsRatio}% of income
                  </span>
                </div>

                <div className="rounded-xl bg-slate-900/90 border border-slate-800 p-4">
                  <span className="text-[10px] uppercase font-semibold text-slate-400 block mb-1">
                    Emergency Runway
                  </span>
                  <div className="text-lg sm:text-xl font-bold font-mono text-amber-300">
                    {result.emergencyFundMonths} mo
                  </div>
                  <span className="text-[11px] text-amber-400/80 font-mono">Liquid coverage</span>
                </div>
              </div>

              {/* Multi-Tier Affordability Breakdown */}
              <div className="rounded-2xl bg-slate-900/90 border border-slate-800 p-5 sm:p-6 shadow-xl">
                <div className="flex items-center justify-between mb-4 border-b border-slate-800 pb-3">
                  <h3 className="text-xs font-semibold uppercase tracking-wider text-slate-200 flex items-center gap-2">
                    <Building2 className="w-4 h-4 text-teal-400" />
                    Multi-Tier Housing Budget Brackets
                  </h3>
                  <span className="text-[11px] text-slate-400">Monthly Ceiling</span>
                </div>

                <div className="grid grid-cols-1 sm:grid-cols-3 gap-3">
                  {result.tiers.map((tier, idx) => {
                    const isSelected = Math.abs(tier.maxMonthlyRent - result.recommendedHousingBudget) < 50;
                    return (
                      <div
                        key={idx}
                        className={`rounded-xl p-3.5 border transition ${
                          isSelected
                            ? 'bg-teal-950/40 border-teal-500/50 shadow-md ring-1 ring-teal-500/30'
                            : 'bg-slate-950/60 border-slate-800/80 hover:border-slate-700'
                        }`}
                      >
                        <div className="flex items-center justify-between mb-1">
                          <span className="text-xs font-bold text-slate-200">{tier.tierName}</span>
                          {isSelected && (
                            <span className="text-[9px] uppercase tracking-wider font-semibold text-teal-300 bg-teal-500/20 px-1.5 py-0.5 rounded">
                              Target
                            </span>
                          )}
                        </div>
                        <div className="text-base font-bold font-mono text-white mb-1">
                          {formatInr(tier.maxMonthlyRent)}
                          <span className="text-xs text-slate-400 font-normal">/mo</span>
                        </div>
                        <p className="text-[11px] text-slate-400 leading-snug">{tier.description}</p>
                        <div className="mt-2.5 pt-2 border-t border-slate-800/80 text-[11px] font-mono text-emerald-400/90 flex justify-between">
                          <span>Leaves Savings:</span>
                          <span>{formatInr(tier.remainingMonthlySavings)}</span>
                        </div>
                      </div>
                    );
                  })}
                </div>
              </div>

              {/* Categorical Income Allocation Progress Bars */}
              <div className="rounded-2xl bg-slate-900/90 border border-slate-800 p-5 sm:p-6 shadow-xl">
                <h3 className="text-xs font-semibold uppercase tracking-wider text-slate-200 mb-4 flex items-center gap-2">
                  <Percent className="w-4 h-4 text-teal-400" />
                  Monthly Income Distribution (% of Net Pay)
                </h3>

                <div className="space-y-3">
                  {Object.entries(result.expenseCategoryBreakdown).map(([category, item], idx) => {
                    const isHousing = category.includes('Housing');
                    const isSavings = category.includes('Savings');
                    return (
                      <div key={idx} className="space-y-1">
                        <div className="flex justify-between text-xs">
                          <span className={`font-medium ${isHousing ? 'text-teal-300' : isSavings ? 'text-emerald-300' : 'text-slate-300'}`}>
                            {category}
                          </span>
                          <span className="font-mono text-slate-400">
                            {formatInr(item.amount)} ({item.percentageOfIncome}%)
                          </span>
                        </div>
                        <div className="w-full h-2 rounded-full bg-slate-950 overflow-hidden">
                          <div
                            className={`h-full rounded-full transition-all duration-500 ${
                              isHousing
                                ? 'bg-teal-400'
                                : isSavings
                                ? 'bg-emerald-400'
                                : category.includes('Debt')
                                ? 'bg-rose-400'
                                : 'bg-slate-500'
                            }`}
                            style={{ width: `${Math.min(100, Math.max(0, item.percentageOfIncome))}%` }}
                          />
                        </div>
                      </div>
                    );
                  })}
                </div>
              </div>

              {/* Actionable Insights Checklist */}
              {result.actionableInsights && result.actionableInsights.length > 0 && (
                <div className="rounded-2xl bg-slate-900/90 border border-slate-800 p-5 sm:p-6 shadow-xl">
                  <h3 className="text-xs font-semibold uppercase tracking-wider text-slate-200 mb-3 flex items-center gap-2">
                    <TrendingUp className="w-4 h-4 text-teal-400" />
                    Financial Rule Diagnostics
                  </h3>
                  <ul className="space-y-2">
                    {result.actionableInsights.map((insight, idx) => (
                      <li key={idx} className="text-xs text-slate-300 flex items-start gap-2.5">
                        <CheckCircle2 className="w-4 h-4 text-teal-400 shrink-0 mt-0.5" />
                        <span className="leading-relaxed">{insight}</span>
                      </li>
                    ))}
                  </ul>
                </div>
              )}

              {/* Seamless Link to Explore Rentals */}
              <div className="rounded-2xl bg-gradient-to-r from-teal-950/60 to-slate-900 border border-teal-500/30 p-5 flex flex-col sm:flex-row sm:items-center justify-between gap-4 shadow-xl">
                <div>
                  <h4 className="text-sm font-bold text-white flex items-center gap-2">
                    <Building2 className="w-4 h-4 text-teal-400" />
                    Ready to find rental properties?
                  </h4>
                  <p className="text-xs text-slate-300 mt-1">
                    Explore listings capped at your calculated budget of{' '}
                    <strong className="text-teal-300 font-mono">
                      {formatInr(result.recommendedHousingBudget)}/month
                    </strong>
                    .
                  </p>
                </div>
                <button
                  type="button"
                  onClick={handleApplyToExplore}
                  className="px-5 py-2.5 rounded-xl bg-teal-400 hover:bg-teal-300 text-slate-950 font-bold text-xs flex items-center gap-2 transition shrink-0 shadow-lg shadow-teal-500/20"
                >
                  Explore Properties in Budget
                  <ArrowRight className="w-4 h-4" />
                </button>
              </div>

              {/* Seamless Link to AI Financial Advisor & Stress Test */}
              <div className="rounded-2xl bg-gradient-to-r from-purple-950/60 to-slate-900 border border-purple-500/30 p-5 flex flex-col sm:flex-row sm:items-center justify-between gap-4 shadow-xl">
                <div>
                  <h4 className="text-sm font-bold text-white flex items-center gap-2">
                    <Sparkles className="w-4 h-4 text-purple-400" />
                    Stress-Test This Budget with AI Advisor
                  </h4>
                  <p className="text-xs text-slate-300 mt-1">
                    Simulate a 15% income reduction, 10% rent escalation, and compound economic shocks against your{' '}
                    {formatInr(result.monthlyIncome)} monthly cash flow.
                  </p>
                </div>
                <button
                  type="button"
                  onClick={() => onNavigateTab('advisor')}
                  className="px-5 py-2.5 rounded-xl bg-purple-500 hover:bg-purple-400 text-slate-950 font-bold text-xs flex items-center gap-2 transition shrink-0 shadow-lg shadow-purple-500/20"
                >
                  <span>Launch AI Stress Simulation</span>
                  <ArrowRight className="w-4 h-4" />
                </button>
              </div>
            </>
          ) : (
            <div className="rounded-2xl bg-slate-900/60 border border-slate-800/80 p-8 sm:p-12 text-center text-slate-400 flex flex-col items-center justify-center min-h-[420px] space-y-4">
              <div className="w-16 h-16 rounded-2xl bg-slate-800/60 border border-slate-700/60 flex items-center justify-center">
                <Wallet className="w-8 h-8 text-teal-400/80" />
              </div>
              <div className="max-w-md">
                <h3 className="text-base font-bold text-slate-200">No Budget Calculated Yet</h3>
                <p className="text-xs text-slate-400 mt-1.5 leading-relaxed">
                  Enter your net monthly income and living commitments on the left to calculate your personalized housing budget, or load a sample profile above to see how it works.
                </p>
              </div>
              <div className="grid grid-cols-1 sm:grid-cols-3 gap-2.5 max-w-lg w-full text-left pt-2">
                <div className="rounded-xl bg-slate-950/60 border border-slate-800 p-3">
                  <span className="text-[10px] text-teal-400 font-semibold uppercase block">Budget Ceilings</span>
                  <span className="text-xs text-slate-300">Conservative, balanced, and stretched rent targets</span>
                </div>
                <div className="rounded-xl bg-slate-950/60 border border-slate-800 p-3">
                  <span className="text-[10px] text-emerald-400 font-semibold uppercase block">Savings Impact</span>
                  <span className="text-xs text-slate-300">Projected monthly and annual savings cushion</span>
                </div>
                <div className="rounded-xl bg-slate-950/60 border border-slate-800 p-3">
                  <span className="text-[10px] text-amber-400 font-semibold uppercase block">Emergency Runway</span>
                  <span className="text-xs text-slate-300">Months of living expenses covered by reserves</span>
                </div>
              </div>
            </div>
          )}
        </div>
      </div>
    </div>
  );
};
