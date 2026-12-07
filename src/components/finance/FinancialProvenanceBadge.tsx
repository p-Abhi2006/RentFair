import React from 'react';
import { Sparkles, ShieldCheck } from 'lucide-react';
import { resolveProvenanceBadge } from '../../utils/provenanceBadge';

interface FinancialProvenanceBadgeProps {
  provenance: 'GEMINI_AI' | 'RULE_BASED_FALLBACK' | string;
  modelName?: string | null;
  generatedAt?: string;
  className?: string;
}

export const FinancialProvenanceBadge: React.FC<FinancialProvenanceBadgeProps> = ({
  provenance,
  modelName,
  generatedAt,
  className = '',
}) => {
  const { isGemini, label } = resolveProvenanceBadge(provenance, modelName);

  return (
    <div className={`inline-flex items-center gap-2 px-3 py-1.5 rounded-full text-xs font-mono font-medium border backdrop-blur-sm ${
      isGemini
        ? 'bg-purple-950/40 text-purple-300 border-purple-700/60 shadow-[0_0_15px_rgba(168,85,247,0.15)]'
        : 'bg-emerald-950/40 text-emerald-300 border-emerald-700/60 shadow-[0_0_15px_rgba(16,185,129,0.15)]'
    } ${className}`}>
      {isGemini ? (
        <>
          <Sparkles className="w-3.5 h-3.5 text-purple-400 animate-pulse" />
          <span className="font-semibold text-purple-200 tracking-wide">{label}</span>
          <span className="w-1.5 h-1.5 rounded-full bg-purple-400 animate-ping ml-0.5" />
        </>
      ) : (
        <>
          <ShieldCheck className="w-3.5 h-3.5 text-emerald-400" />
          <span className="font-semibold text-emerald-200 tracking-wide">{label}</span>
          <span className="w-1.5 h-1.5 rounded-full bg-emerald-400 ml-0.5" />
        </>
      )}

      {generatedAt && (
        <span className="text-slate-500 border-l border-slate-700/80 pl-2 text-[10px]" title={`Generated: ${generatedAt}`}>
          {new Date(generatedAt).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit', second: '2-digit' })}
        </span>
      )}
    </div>
  );
};
