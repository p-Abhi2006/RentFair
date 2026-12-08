import React, { useState } from 'react';
import { AiDiagnosisResponse } from '../../types/finance';
import { FinancialProvenanceBadge } from './FinancialProvenanceBadge';
import { AdvisorFormattedText } from './AdvisorFormattedText';
import { formatInr } from '../../utils/formatters';
import {
  ShieldCheck,
  ShieldAlert,
  AlertTriangle,
  CheckCircle2,
  Sparkles,
  DollarSign,
  Briefcase,
  Lock,
  ChevronDown,
  ChevronUp,
  Scale,
  RefreshCw,
} from 'lucide-react';

interface AiFinancialAdvisorPanelProps {
  diagnosis: AiDiagnosisResponse;
  onRefreshDiagnosis?: (focusArea?: string) => void;
  isLoading?: boolean;
  showCalculationProof?: boolean;
  onToggleCalculationProof?: () => void;
  customFocusArea?: string;
  onCustomFocusAreaChange?: (val: string) => void;
}

export const AiFinancialAdvisorPanel: React.FC<AiFinancialAdvisorPanelProps> = ({
  diagnosis,
  onRefreshDiagnosis,
  isLoading = false,
  showCalculationProof: controlledShowProof,
  onToggleCalculationProof,
  customFocusArea: controlledFocusArea,
  onCustomFocusAreaChange,
}) => {
  const [localShowCalculationProof, setLocalShowCalculationProof] = useState<boolean>(false);
  const [localCustomFocusArea, setLocalCustomFocusArea] = useState<string>('');
  const [isSubmittingFocus, setIsSubmittingFocus] = useState<boolean>(false);

  const showCalculationProof =
    controlledShowProof !== undefined ? controlledShowProof : localShowCalculationProof;
  const setShowCalculationProof = (next: boolean) => {
    if (onToggleCalculationProof) {
      onToggleCalculationProof();
    } else {
      setLocalShowCalculationProof(next);
    }
  };

  const customFocusArea =
    controlledFocusArea !== undefined ? controlledFocusArea : localCustomFocusArea;
  const setCustomFocusArea = (next: string) => {
    if (onCustomFocusAreaChange) {
      onCustomFocusAreaChange(next);
    } else {
      setLocalCustomFocusArea(next);
    }
  };

  const getVerdictStyle = (verdict: string) => {
    switch (verdict) {
      case 'RECOMMENDED':
        return {
          label: 'Sound Financial Decision',
          color: 'text-emerald-300',
          bg: 'bg-emerald-950/40 border-emerald-500/40',
          badge: 'bg-emerald-500/20 text-emerald-300 border-emerald-500/50',
          icon: ShieldCheck,
        };
      case 'PROCEED_WITH_CAUTION':
        return {
          label: 'Proceed With Caution',
          color: 'text-cyan-300',
          bg: 'bg-cyan-950/40 border-cyan-500/40',
          badge: 'bg-cyan-500/20 text-cyan-300 border-cyan-500/50',
          icon: AlertTriangle,
        };
      case 'HIGH_RISK':
        return {
          label: 'Elevated Financial Risk',
          color: 'text-amber-300',
          bg: 'bg-amber-950/40 border-amber-500/40',
          badge: 'bg-amber-500/20 text-amber-300 border-amber-500/50',
          icon: AlertTriangle,
        };
      case 'CRITICAL_DEFICIT':
      default:
        return {
          label: 'Severe Financial Hazard',
          color: 'text-rose-300',
          bg: 'bg-rose-950/40 border-rose-500/40',
          badge: 'bg-rose-500/20 text-rose-300 border-rose-500/50',
          icon: ShieldAlert,
        };
    }
  };

  const verdict = getVerdictStyle(diagnosis.executiveVerdict);
  const VerdictIcon = verdict.icon;
  const refs = diagnosis.calculationReferences;

  const handleFocusSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    if (onRefreshDiagnosis) {
      setIsSubmittingFocus(true);
      onRefreshDiagnosis(customFocusArea.trim());
      setIsSubmittingFocus(false);
    }
  };

  return (
    <div className="space-y-6">
      {/* Top Header Card with Provenance & Executive Verdict */}
      <div className={`p-6 rounded-2xl border backdrop-blur-md ${verdict.bg} shadow-lg space-y-4`}>
        <div className="flex flex-col sm:flex-row items-start sm:items-center justify-between gap-3">
          <div className="flex items-center gap-3">
            <div className="p-2.5 rounded-xl bg-slate-900/60 border border-slate-700/60">
              <VerdictIcon className={`w-6 h-6 ${verdict.color}`} />
            </div>
            <div>
              <span className="text-xs font-mono uppercase tracking-wider text-slate-400">Executive Advisor Verdict</span>
              <h2 className={`text-2xl font-bold font-mono tracking-tight ${verdict.color}`}>
                {verdict.label}
              </h2>
            </div>
          </div>

          <FinancialProvenanceBadge
            provenance={diagnosis.provenance}
            modelName={diagnosis.modelName}
            generatedAt={diagnosis.generatedAt}
          />
        </div>

        {/* Diagnosis Summary Text */}
        <div className="p-4 rounded-xl bg-slate-900/80 border border-slate-800 shadow-inner">
          <AdvisorFormattedText content={diagnosis.diagnosisSummary} />
        </div>

        {/* Focus Area Re-query Bar */}
        {onRefreshDiagnosis && (
          <form onSubmit={handleFocusSubmit} className="flex gap-2 pt-1">
            <div className="relative flex-1">
              <input
                type="text"
                placeholder="Ask specific focus (e.g., 'Analyze 5% annual escalation' or 'Evaluate deposit impact')..."
                value={customFocusArea}
                onChange={(e) => setCustomFocusArea(e.target.value)}
                maxLength={300}
                className="w-full px-3.5 py-2 text-xs font-mono bg-slate-900/90 text-slate-200 border border-slate-700/80 rounded-xl focus:outline-none focus:ring-1 focus:ring-rf-teal focus:border-rf-teal placeholder:text-slate-500"
              />
              <span className="absolute right-3 top-2.5 text-[10px] text-slate-400 font-mono">
                {customFocusArea.length}/300
              </span>
            </div>
            <button
              type="submit"
              disabled={isLoading || isSubmittingFocus}
              className="px-4 py-2 text-xs font-mono font-medium rounded-xl bg-rf-teal hover:bg-rf-teal-bright text-slate-950 font-bold transition-all disabled:opacity-50 shrink-0 flex items-center gap-1.5"
            >
              <RefreshCw className={`w-3.5 h-3.5 ${isLoading ? 'animate-spin' : ''}`} />
              <span>Refine Diagnosis</span>
            </button>
          </form>
        )}
      </div>

      {/* Core Grounded Analysis Cards */}
      <div className="grid grid-cols-1 md:grid-cols-3 gap-4">
        {/* Cash Flow */}
        <div className="p-4 rounded-xl bg-rf-bg-secondary/70 border border-rf-border space-y-2">
          <div className="flex items-center justify-between text-xs font-mono text-cyan-300">
            <span className="flex items-center gap-1.5 font-semibold">
              <DollarSign className="w-4 h-4 text-cyan-400" />
              <span>Monthly Cash-Flow Impact</span>
            </span>
          </div>
          <p className="text-xs text-slate-300 leading-relaxed">
            {diagnosis.cashFlowAnalysis}
          </p>
        </div>

        {/* Move-in Capital */}
        <div className="p-4 rounded-xl bg-rf-bg-secondary/70 border border-rf-border space-y-2">
          <div className="flex items-center justify-between text-xs font-mono text-amber-300">
            <span className="flex items-center gap-1.5 font-semibold">
              <Briefcase className="w-4 h-4 text-amber-400" />
              <span>Move-In Capital Requirements</span>
            </span>
          </div>
          <p className="text-xs text-slate-300 leading-relaxed">
            {diagnosis.moveInDrainAnalysis}
          </p>
        </div>

        {/* Stress Resilience */}
        <div className="p-4 rounded-xl bg-rf-bg-secondary/70 border border-rf-border space-y-2">
          <div className="flex items-center justify-between text-xs font-mono text-purple-300">
            <span className="flex items-center gap-1.5 font-semibold">
              <Sparkles className="w-4 h-4 text-purple-400" />
              <span>Stress Test Durability</span>
            </span>
          </div>
          <p className="text-xs text-slate-300 leading-relaxed">
            {diagnosis.stressTestResilienceAnalysis}
          </p>
        </div>
      </div>

      {/* Structured Tactical Playbook (Risks, Actions, Negotiations) */}
      <div className="grid grid-cols-1 md:grid-cols-3 gap-5">
        {/* Key Risk Factors */}
        <div className="p-5 rounded-2xl bg-rf-bg-secondary/60 border border-rose-900/30 space-y-3">
          <h3 className="text-xs uppercase font-mono font-bold text-rose-300 tracking-wider flex items-center gap-2">
            <AlertTriangle className="w-4 h-4 text-rose-400" />
            <span>Key Financial Risks</span>
          </h3>
          <ul className="space-y-2">
            {diagnosis.keyRiskFactors && diagnosis.keyRiskFactors.length > 0 ? (
              diagnosis.keyRiskFactors.map((risk, idx) => (
                <li key={idx} className="flex items-start gap-2 text-xs text-slate-300 leading-relaxed">
                  <span className="w-1.5 h-1.5 rounded-full bg-rose-400 shrink-0 mt-1.5" />
                  <span>{risk}</span>
                </li>
              ))
            ) : (
              <li className="text-xs text-slate-400">No elevated risk factors detected.</li>
            )}
          </ul>
        </div>

        {/* Recommended Action Plan */}
        <div className="p-5 rounded-2xl bg-rf-bg-secondary/60 border border-emerald-900/30 space-y-3">
          <h3 className="text-xs uppercase font-mono font-bold text-emerald-300 tracking-wider flex items-center gap-2">
            <CheckCircle2 className="w-4 h-4 text-emerald-400" />
            <span>Strategic Action Plan</span>
          </h3>
          <ul className="space-y-2">
            {diagnosis.actionPlan && diagnosis.actionPlan.length > 0 ? (
              diagnosis.actionPlan.map((action, idx) => (
                <li key={idx} className="flex items-start gap-2 text-xs text-slate-300 leading-relaxed">
                  <span className="w-1.5 h-1.5 rounded-full bg-emerald-400 shrink-0 mt-1.5" />
                  <span>{action}</span>
                </li>
              ))
            ) : (
              <li className="text-xs text-slate-400">Standard lease protocol recommended.</li>
            )}
          </ul>
        </div>

        {/* Tactical Negotiation Points */}
        <div className="p-5 rounded-2xl bg-rf-bg-secondary/60 border border-cyan-900/30 space-y-3">
          <h3 className="text-xs uppercase font-mono font-bold text-cyan-300 tracking-wider flex items-center gap-2">
            <Scale className="w-4 h-4 text-cyan-400" />
            <span>Lease Negotiation Angles</span>
          </h3>
          <ul className="space-y-2">
            {diagnosis.tacticalNegotiationPoints && diagnosis.tacticalNegotiationPoints.length > 0 ? (
              diagnosis.tacticalNegotiationPoints.map((point, idx) => (
                <li key={idx} className="flex items-start gap-2 text-xs text-slate-300 leading-relaxed">
                  <span className="w-1.5 h-1.5 rounded-full bg-cyan-400 shrink-0 mt-1.5" />
                  <span>{point}</span>
                </li>
              ))
            ) : (
              <li className="text-xs text-slate-400">Rent meets fair value standard.</li>
            )}
          </ul>
        </div>
      </div>

      {/* Verifiable Mathematical Proof Drawer */}
      {refs && (
        <div className="rounded-2xl border border-rf-border bg-rf-bg-secondary/40 overflow-hidden">
          <button
            onClick={() => setShowCalculationProof(!showCalculationProof)}
            className="w-full px-5 py-3.5 flex items-center justify-between text-left hover:bg-slate-800/40 transition-colors"
          >
            <div className="flex items-center gap-2.5">
              <Lock className="w-4 h-4 text-rf-teal" />
              <span className="text-xs font-mono font-semibold text-slate-200">
                Verifiable Arithmetic Proof & Grounding References
              </span>
              <span className="px-2 py-0.5 rounded text-[10px] font-mono bg-rf-teal/10 text-rf-teal border border-rf-teal/30">
                Deterministic Math
              </span>
            </div>
            {showCalculationProof ? <ChevronUp className="w-4 h-4 text-slate-400" /> : <ChevronDown className="w-4 h-4 text-slate-400" />}
          </button>

          {showCalculationProof && (
            <div className="p-5 border-t border-slate-800 bg-slate-950/60 space-y-4">
              <p className="text-xs text-slate-400 font-mono">
                The AI Advisor prompt is strictly grounded in these deterministic Java BigDecimal calculations. The model is forbidden from computing financial math independently.
              </p>

              <div className="grid grid-cols-2 sm:grid-cols-3 lg:grid-cols-6 gap-3">
                <div className="p-2.5 rounded-lg bg-slate-900 border border-slate-800">
                  <span className="text-[10px] text-slate-400 uppercase font-mono block">Monthly Rent</span>
                  <span className="text-sm font-bold font-mono text-slate-100">{formatInr(refs.monthlyRent)}</span>
                  <span className="text-[10px] text-slate-400 font-mono block">{refs.rentToIncomeRatio}% income</span>
                </div>

                <div className="p-2.5 rounded-lg bg-slate-900 border border-slate-800">
                  <span className="text-[10px] text-slate-400 uppercase font-mono block">Total Housing Cost</span>
                  <span className="text-sm font-bold font-mono text-cyan-300">{formatInr(refs.totalHousingOutflow)}</span>
                  <span className="text-[10px] text-slate-400 font-mono block">{refs.housingCostToIncomeRatio}% income</span>
                </div>

                <div className="p-2.5 rounded-lg bg-slate-900 border border-slate-800">
                  <span className="text-[10px] text-slate-400 uppercase font-mono block">Total Move-In</span>
                  <span className="text-sm font-bold font-mono text-amber-300">{formatInr(refs.totalMoveInCost)}</span>
                  <span className="text-[10px] text-slate-400 font-mono block">Deposit + Move</span>
                </div>

                <div className="p-2.5 rounded-lg bg-slate-900 border border-slate-800">
                  <span className="text-[10px] text-slate-400 uppercase font-mono block">Free Cash Flow</span>
                  <span className="text-sm font-bold font-mono text-emerald-400">{formatInr(refs.disposableIncome)}</span>
                  <span className="text-[10px] text-slate-400 font-mono block">Monthly disposable</span>
                </div>

                <div className="p-2.5 rounded-lg bg-slate-900 border border-slate-800">
                  <span className="text-[10px] text-slate-400 uppercase font-mono block">Emergency Runway</span>
                  <span className="text-sm font-bold font-mono text-slate-100">
                    {refs.emergencyRunwayMonths !== null ? `${refs.emergencyRunwayMonths} mos` : 'N/A'}
                  </span>
                  <span className="text-[10px] text-slate-400 font-mono block">Post move-in</span>
                </div>

                <div className="p-2.5 rounded-lg bg-slate-900 border border-slate-800">
                  <span className="text-[10px] text-slate-400 uppercase font-mono block">Crisis Cash Flow</span>
                  <span className="text-sm font-bold font-mono text-rose-300">{formatInr(refs.compoundCrisisDisposableIncome)}</span>
                  <span className="text-[10px] text-slate-400 font-mono block">Grade: {refs.stressResilienceGrade}</span>
                </div>
              </div>
            </div>
          )}
        </div>
      )}

      {/* Compliance Disclaimer */}
      <div className="text-[11px] text-slate-400 text-center font-mono">
        {diagnosis.disclaimer}
      </div>
    </div>
  );
};
