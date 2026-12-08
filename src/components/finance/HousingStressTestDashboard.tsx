import React, { useState } from 'react';
import {
  HousingStressTestResponse,
  StressScenarioResult,
} from '../../types/finance';
import { formatInr } from '../../utils/formatters';
import {
  CustomStressParams,
  DEFAULT_CUSTOM_STRESS_PARAMS,
} from '../../utils/advisorState';
import {
  AlertTriangle,
  ShieldAlert,
  ShieldCheck,
  TrendingDown,
  TrendingUp,
  Activity,
  Flame,
  CheckCircle2,
  Sliders,
  ChevronDown,
  ChevronUp,
} from 'lucide-react';

interface HousingStressTestDashboardProps {
  data: HousingStressTestResponse;
  onRerunStressTest?: (customParams: CustomStressParams) => void;
  isLoading?: boolean;
  selectedScenarioId?: string;
  onSelectScenarioId?: (scenarioId: string) => void;
  showCustomControls?: boolean;
  onToggleCustomControls?: () => void;
  customParams?: CustomStressParams;
  onCustomParamsChange?: (params: CustomStressParams) => void;
}

export const HousingStressTestDashboard: React.FC<HousingStressTestDashboardProps> = ({
  data,
  onRerunStressTest,
  isLoading = false,
  selectedScenarioId: controlledScenarioId,
  onSelectScenarioId,
  showCustomControls: controlledShowCustomControls,
  onToggleCustomControls,
  customParams: controlledCustomParams,
  onCustomParamsChange,
}) => {
  const [localScenarioId, setLocalScenarioId] = useState<string>('COMPOUND_CRISIS');
  const [localShowCustomControls, setLocalShowCustomControls] = useState<boolean>(false);
  const [localCustomParams, setLocalCustomParams] = useState<CustomStressParams>({
    ...DEFAULT_CUSTOM_STRESS_PARAMS,
  });

  const selectedScenarioId = controlledScenarioId ?? localScenarioId;
  const setSelectedScenarioId = onSelectScenarioId ?? setLocalScenarioId;
  const showCustomControls = controlledShowCustomControls ?? localShowCustomControls;
  const toggleCustomControls =
    onToggleCustomControls ?? (() => setLocalShowCustomControls((prev) => !prev));
  const activeCustomParams = controlledCustomParams ?? localCustomParams;
  const customIncomeReduction = activeCustomParams.incomeReduction;
  const customRentEscalation = activeCustomParams.rentEscalation;
  const customExpenseInflation = activeCustomParams.expenseInflation;

  const updateCustomParam = (field: keyof CustomStressParams, value: number) => {
    const next = { ...activeCustomParams, [field]: value };
    if (onCustomParamsChange) {
      onCustomParamsChange(next);
    } else {
      setLocalCustomParams(next);
    }
  };

  const baseline = data.baselinePosition;
  const scenarios: StressScenarioResult[] = [
    data.incomeShockScenario,
    data.rentEscalationScenario,
    data.expenseInflationScenario,
    data.compoundCrisisScenario,
  ].filter(Boolean);

  const activeScenario = scenarios.find((s) => s.scenarioId === selectedScenarioId) || data.compoundCrisisScenario || baseline;

  const getResilienceBadge = (grade: string) => {
    switch (grade) {
      case 'HIGHLY_RESILIENT':
        return {
          label: 'Highly Resilient',
          bg: 'bg-emerald-950/60 border-emerald-500/40 text-emerald-300',
          dot: 'bg-emerald-400',
          icon: ShieldCheck,
          description: 'Solvent & growing savings across all stress vectors.',
        };
      case 'MODERATELY_VULNERABLE':
        return {
          label: 'Moderately Vulnerable',
          bg: 'bg-cyan-950/60 border-cyan-500/40 text-cyan-300',
          dot: 'bg-cyan-400',
          icon: Activity,
          description: 'Cash-flow positive, but savings velocity degrades during shocks.',
        };
      case 'HIGH_RISK':
        return {
          label: 'High Fragility',
          bg: 'bg-amber-950/60 border-amber-500/40 text-amber-300',
          dot: 'bg-amber-400',
          icon: AlertTriangle,
          description: 'Housing consumes >45% of income during combined economic shocks.',
        };
      case 'CRITICAL_DEFICIT':
      default:
        return {
          label: 'Critical Deficit',
          bg: 'bg-rose-950/60 border-rose-500/40 text-rose-300',
          dot: 'bg-rose-400',
          icon: ShieldAlert,
          description: 'Immediate monthly cash burn & rapid capital depletion under stress.',
        };
    }
  };

  const resilience = getResilienceBadge(data.overallResilienceGrade);
  const ResilienceIcon = resilience.icon;

  const handleCustomSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    if (onRerunStressTest) {
      onRerunStressTest({
        incomeReduction: customIncomeReduction,
        rentEscalation: customRentEscalation,
        expenseInflation: customExpenseInflation,
      });
    }
  };

  return (
    <div className="space-y-6">
      {/* Header Resilience Assessment Banner */}
      <div className={`p-5 rounded-2xl border backdrop-blur-md transition-all ${resilience.bg} shadow-lg`}>
        <div className="flex flex-col md:flex-row items-start md:items-center justify-between gap-4">
          <div className="flex items-center gap-3.5">
            <div className="p-3 rounded-xl bg-slate-900/60 border border-slate-700/50">
              <ResilienceIcon className="w-7 h-7 text-current" />
            </div>
            <div>
              <div className="flex items-center gap-2.5">
                <span className="text-xs uppercase tracking-wider font-mono text-slate-400">Deterministic Stress Rating</span>
                <span className="flex h-2 w-2 relative">
                  <span className={`animate-ping absolute inline-flex h-full w-full rounded-full opacity-75 ${resilience.dot}`} />
                  <span className={`relative inline-flex rounded-full h-2 w-2 ${resilience.dot}`} />
                </span>
              </div>
              <h2 className="text-2xl font-bold font-mono tracking-tight text-white mt-0.5">
                {resilience.label}
              </h2>
            </div>
          </div>

          <div className="flex items-center gap-3">
            <button
              type="button"
              onClick={toggleCustomControls}
              className="inline-flex items-center gap-2 px-3.5 py-2 text-xs font-mono font-medium rounded-xl bg-slate-900/80 hover:bg-slate-800 text-slate-200 border border-slate-700 transition-all hover:border-slate-600"
            >
              <Sliders className="w-3.5 h-3.5 text-rf-teal" />
              <span>Simulate Shocks</span>
              {showCustomControls ? <ChevronUp className="w-3.5 h-3.5" /> : <ChevronDown className="w-3.5 h-3.5" />}
            </button>
          </div>
        </div>

        <p className="mt-3.5 text-sm text-slate-300 leading-relaxed max-w-3xl border-t border-slate-800/60 pt-3">
          {data.resilienceSummary}
        </p>

        {/* Primary Vulnerability Tags */}
        {data.primaryRiskFactors && data.primaryRiskFactors.length > 0 && (
          <div className="mt-3.5 flex flex-wrap gap-2 pt-1">
            {data.primaryRiskFactors.map((vuln, i) => (
              <span
                key={i}
                className="inline-flex items-center gap-1.5 px-2.5 py-1 rounded-lg text-xs font-mono bg-slate-900/80 text-rose-300 border border-rose-900/40"
              >
                <Flame className="w-3 h-3 text-rose-400 shrink-0" />
                <span>{vuln}</span>
              </span>
            ))}
          </div>
        )}
      </div>

      {/* Expandable Custom Simulation Parameters */}
      {showCustomControls && (
        <form onSubmit={handleCustomSubmit} className="p-4 rounded-xl bg-rf-bg-secondary/80 border border-rf-border shadow-inner space-y-4">
          <div className="flex items-center justify-between border-b border-slate-800 pb-2">
            <h4 className="text-xs uppercase font-mono text-slate-300 tracking-wider flex items-center gap-2">
              <Sliders className="w-4 h-4 text-rf-teal" />
              <span>Custom Macro Stress Shocks</span>
            </h4>
            <span className="text-[11px] text-slate-400 font-mono">Calculated server-side using Java BigDecimal</span>
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-3 gap-4">
            <div>
              <label className="text-xs font-mono text-slate-300 flex justify-between mb-1">
                <span>Income Shock</span>
                <span className="text-rose-400 font-bold">-{customIncomeReduction}%</span>
              </label>
              <input
                type="range"
                min="0"
                max="50"
                step="5"
                value={customIncomeReduction}
                onChange={(e) => updateCustomParam('incomeReduction', Number(e.target.value))}
                className="w-full accent-rose-500 bg-slate-800 rounded-lg cursor-pointer h-2"
              />
              <span className="text-[10px] text-slate-400">Simulates job transition or bonus cut</span>
            </div>

            <div>
              <label className="text-xs font-mono text-slate-300 flex justify-between mb-1">
                <span>Rent Escalation</span>
                <span className="text-amber-400 font-bold">+{customRentEscalation}%</span>
              </label>
              <input
                type="range"
                min="0"
                max="30"
                step="2"
                value={customRentEscalation}
                onChange={(e) => updateCustomParam('rentEscalation', Number(e.target.value))}
                className="w-full accent-amber-500 bg-slate-800 rounded-lg cursor-pointer h-2"
              />
              <span className="text-[10px] text-slate-400">Simulates lease renewal spike</span>
            </div>

            <div>
              <label className="text-xs font-mono text-slate-300 flex justify-between mb-1">
                <span>Utility & Commute Inflation</span>
                <span className="text-purple-400 font-bold">+{customExpenseInflation}%</span>
              </label>
              <input
                type="range"
                min="0"
                max="50"
                step="5"
                value={customExpenseInflation}
                onChange={(e) => updateCustomParam('expenseInflation', Number(e.target.value))}
                className="w-full accent-purple-500 bg-slate-800 rounded-lg cursor-pointer h-2"
              />
              <span className="text-[10px] text-slate-400">Simulates fuel & power tariff surge</span>
            </div>
          </div>

          <div className="flex justify-end pt-2">
            <button
              type="submit"
              disabled={isLoading}
              className="px-4 py-2 text-xs font-mono font-medium rounded-xl bg-rf-teal hover:bg-rf-teal-bright text-slate-950 font-bold shadow-md transition-all disabled:opacity-50"
            >
              {isLoading ? 'Recalculating Stress Vectors...' : 'Execute Stress Simulation'}
            </button>
          </div>
        </form>
      )}

      {/* Baseline vs Stressed Comparative Overview */}
      <div className="grid grid-cols-2 md:grid-cols-4 gap-3">
        <div className="p-3.5 rounded-xl bg-rf-bg-secondary/60 border border-rf-border">
          <span className="text-[11px] font-mono text-slate-400 uppercase tracking-wider block">Baseline Net Income</span>
          <div className="text-lg font-bold font-mono text-slate-100 mt-1">
            {formatInr(baseline.stressedMonthlyIncome)}
          </div>
          <span className="text-[10px] text-slate-400">Monthly take-home</span>
        </div>

        <div className="p-3.5 rounded-xl bg-rf-bg-secondary/60 border border-rf-border">
          <span className="text-[11px] font-mono text-slate-400 uppercase tracking-wider block">Baseline Housing Cost</span>
          <div className="text-lg font-bold font-mono text-cyan-300 mt-1">
            {formatInr(baseline.stressedTotalHousingOutflow)}
          </div>
          <span className="text-[10px] text-slate-400">{baseline.housingCostToIncomeRatio}% of monthly income</span>
        </div>

        <div className="p-3.5 rounded-xl bg-rf-bg-secondary/60 border border-rf-border">
          <span className="text-[11px] font-mono text-slate-400 uppercase tracking-wider block">Baseline Free Cash</span>
          <div className="text-lg font-bold font-mono text-emerald-400 mt-1">
            {formatInr(baseline.stressedDisposableIncome)}
          </div>
          <span className="text-[10px] text-slate-400">After all living expenses</span>
        </div>

        <div className="p-3.5 rounded-xl bg-rf-bg-secondary/60 border border-rf-border">
          <span className="text-[11px] font-mono text-slate-400 uppercase tracking-wider block">Emergency Runway</span>
          <div className="text-lg font-bold font-mono mt-1 text-slate-100">
            {baseline.emergencyFundRunwayMonths !== null ? (
              <span>{baseline.emergencyFundRunwayMonths} <span className="text-xs text-slate-400">months</span></span>
            ) : (
              <span className="text-slate-400 text-sm">Not Provided</span>
            )}
          </div>
          <span className="text-[10px] text-slate-400">
            {baseline.runwayAssessment === 'UNAVAILABLE' ? 'Liquid savings unspecified' : `Status: ${baseline.runwayAssessment}`}
          </span>
        </div>
      </div>

      {/* Scenario Selector Tabs */}
      <div>
        <div className="flex items-center justify-between mb-3">
          <h3 className="text-sm font-mono font-semibold text-slate-200 uppercase tracking-wider flex items-center gap-2">
            <Activity className="w-4 h-4 text-rf-teal" />
            <span>Select Simulated Stress Scenario</span>
          </h3>
          <span className="text-xs text-slate-400 font-mono">4 Deterministic Stress Tests</span>
        </div>

        <div className="grid grid-cols-2 lg:grid-cols-4 gap-3">
          {scenarios.map((scenario) => {
            const isSelected = scenario.scenarioId === selectedScenarioId;
            const isDeficit = scenario.stressedDisposableIncome < 0;
            const isCompound = scenario.scenarioId === 'COMPOUND_CRISIS';

            return (
              <button
                key={scenario.scenarioId}
                onClick={() => setSelectedScenarioId(scenario.scenarioId)}
                className={`p-3.5 rounded-xl border text-left transition-all relative ${
                  isSelected
                    ? isCompound
                      ? 'bg-rose-950/40 border-rose-500 shadow-md ring-1 ring-rose-500/50'
                      : 'bg-rf-bg-secondary border-rf-teal shadow-md ring-1 ring-rf-teal/50'
                    : 'bg-rf-bg-secondary/40 border-rf-border hover:border-slate-600 hover:bg-rf-bg-secondary/80'
                }`}
              >
                {isCompound && (
                  <span className="absolute -top-2 -right-2 px-2 py-0.5 rounded-full text-[10px] font-mono bg-rose-600 text-white font-bold shadow">
                    Crisis
                  </span>
                )}
                <div className="flex items-center justify-between">
                  <span className="text-xs font-bold font-mono text-slate-200">{scenario.scenarioName}</span>
                </div>
                <div className="text-[11px] font-mono text-slate-400 mt-0.5 truncate">{scenario.shockApplied}</div>

                <div className="mt-3 flex items-baseline justify-between border-t border-slate-800/80 pt-2">
                  <span className="text-[10px] text-slate-400 uppercase font-mono">Disposable</span>
                  <span className={`text-xs font-bold font-mono ${isDeficit ? 'text-rose-400' : 'text-emerald-400'}`}>
                    {formatInr(scenario.stressedDisposableIncome)}
                  </span>
                </div>

                <div className="mt-1 flex items-baseline justify-between">
                  <span className="text-[10px] text-slate-400 uppercase font-mono">Delta</span>
                  <span className={`text-[11px] font-mono ${scenario.disposableIncomeDelta < 0 ? 'text-rose-400' : 'text-emerald-400'}`}>
                    {scenario.disposableIncomeDelta < 0 ? '' : '+'}
                    {formatInr(scenario.disposableIncomeDelta)} ({scenario.disposableIncomeChangePercentage}%)
                  </span>
                </div>
              </button>
            );
          })}
        </div>
      </div>

      {/* Active Scenario Detail Card */}
      {activeScenario && (
        <div className="p-5 rounded-2xl bg-rf-bg-secondary/70 border border-rf-border space-y-5">
          <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-2 border-b border-slate-800 pb-3">
            <div>
              <div className="flex items-center gap-2">
                <span className="px-2 py-0.5 rounded text-[10px] font-mono font-bold bg-slate-800 text-slate-300 uppercase">
                  {activeScenario.scenarioId}
                </span>
                <h3 className="text-lg font-bold font-mono text-white">{activeScenario.scenarioName}</h3>
              </div>
              <p className="text-xs text-slate-400 mt-1">{activeScenario.description}</p>
            </div>

            <div className="text-right">
              <span className="text-[10px] text-slate-400 uppercase font-mono block">Housing Cost Ratio</span>
              <span className={`text-base font-bold font-mono ${
                activeScenario.housingCostToIncomeRatio > 45 ? 'text-rose-400' : activeScenario.housingCostToIncomeRatio > 35 ? 'text-amber-400' : 'text-emerald-400'
              }`}>
                {activeScenario.housingCostToIncomeRatio}%
              </span>
            </div>
          </div>

          {/* Key Metrics Grid */}
          <div className="grid grid-cols-2 md:grid-cols-4 gap-3">
            <div className="p-3 rounded-xl bg-slate-900/70 border border-slate-800">
              <span className="text-[10px] font-mono text-slate-400 uppercase block">Stressed Monthly Income</span>
              <div className="text-base font-bold font-mono text-slate-200 mt-1">
                {formatInr(activeScenario.stressedMonthlyIncome)}
              </div>
              <span className="text-[10px] text-slate-400 font-mono">
                {activeScenario.stressedMonthlyIncome < baseline.stressedMonthlyIncome ? (
                  <span className="text-rose-400 flex items-center gap-1">
                    <TrendingDown className="w-3 h-3" />
                    {formatInr(activeScenario.stressedMonthlyIncome - baseline.stressedMonthlyIncome)}
                  </span>
                ) : (
                  'Unchanged'
                )}
              </span>
            </div>

            <div className="p-3 rounded-xl bg-slate-900/70 border border-slate-800">
              <span className="text-[10px] font-mono text-slate-400 uppercase block">Stressed Housing Outflow</span>
              <div className="text-base font-bold font-mono text-cyan-300 mt-1">
                {formatInr(activeScenario.stressedTotalHousingOutflow)}
              </div>
              <span className="text-[10px] text-slate-400 font-mono">
                {activeScenario.stressedTotalHousingOutflow > baseline.stressedTotalHousingOutflow ? (
                  <span className="text-amber-400 flex items-center gap-1">
                    <TrendingUp className="w-3 h-3" />
                    +{formatInr(activeScenario.stressedTotalHousingOutflow - baseline.stressedTotalHousingOutflow)}
                  </span>
                ) : (
                  'Unchanged'
                )}
              </span>
            </div>

            <div className="p-3 rounded-xl bg-slate-900/70 border border-slate-800">
              <span className="text-[10px] font-mono text-slate-400 uppercase block">Stressed Disposable Cash</span>
              <div className={`text-base font-bold font-mono mt-1 ${activeScenario.stressedDisposableIncome < 0 ? 'text-rose-400' : 'text-emerald-400'}`}>
                {formatInr(activeScenario.stressedDisposableIncome)}
              </div>
              <span className="text-[10px] font-mono text-slate-400">
                Delta: {formatInr(activeScenario.disposableIncomeDelta)} ({activeScenario.disposableIncomeChangePercentage}%)
              </span>
            </div>

            <div className="p-3 rounded-xl bg-slate-900/70 border border-slate-800">
              <span className="text-[10px] font-mono text-slate-400 uppercase block">Post-Shock Runway</span>
              <div className="text-base font-bold font-mono text-slate-200 mt-1">
                {activeScenario.emergencyFundRunwayMonths !== null ? (
                  <span>{activeScenario.emergencyFundRunwayMonths} <span className="text-xs text-slate-400">months</span></span>
                ) : (
                  <span className="text-slate-400 text-sm">Unavailable</span>
                )}
              </div>
              <span className="text-[10px] text-slate-400 font-mono">
                {activeScenario.runwayAssessment === 'DEPLETED'
                  ? 'Reserves exhausted'
                  : activeScenario.runwayAssessment === 'UNAVAILABLE'
                  ? 'Savings not entered'
                  : `Safety: ${activeScenario.runwayAssessment}`}
              </span>
            </div>
          </div>

          {/* Active Risk Indicators */}
          {activeScenario.activeRiskIndicators && activeScenario.activeRiskIndicators.length > 0 && (
            <div className="space-y-2 pt-2">
              <span className="text-xs font-mono uppercase tracking-wider text-slate-400 block">Identified Risk Triggers</span>
              <div className="space-y-1.5">
                {activeScenario.activeRiskIndicators.map((risk, idx) => (
                  <div key={idx} className="flex items-start gap-2.5 p-2 rounded-lg bg-rose-950/20 border border-rose-900/30 text-rose-300 text-xs">
                    <AlertTriangle className="w-3.5 h-3.5 text-rose-400 shrink-0 mt-0.5" />
                    <span>{risk}</span>
                  </div>
                ))}
              </div>
            </div>
          )}
        </div>
      )}

      {/* Actionable Recommendations Section */}
      {data.actionableRecommendations && data.actionableRecommendations.length > 0 && (
        <div className="p-5 rounded-2xl bg-rf-bg-secondary/40 border border-rf-border space-y-3">
          <h4 className="text-xs uppercase font-mono font-semibold text-slate-300 tracking-wider flex items-center gap-2">
            <CheckCircle2 className="w-4 h-4 text-rf-teal" />
            <span>Strategic Risk Mitigations Recommended by Engine</span>
          </h4>
          <div className="grid grid-cols-1 md:grid-cols-2 gap-2.5">
            {data.actionableRecommendations.map((rec, i) => (
              <div key={i} className="flex items-start gap-2.5 p-3 rounded-xl bg-slate-900/50 border border-slate-800 text-xs text-slate-300 leading-relaxed">
                <span className="w-5 h-5 rounded-full bg-rf-teal/20 text-rf-teal flex items-center justify-center font-mono font-bold text-[10px] shrink-0 mt-0.5">
                  {i + 1}
                </span>
                <span>{rec}</span>
              </div>
            ))}
          </div>
        </div>
      )}
    </div>
  );
};
