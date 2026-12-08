import React, { useState, useEffect, useRef } from 'react';
import {
  PropertyFinancialProfile,
  UserFinancialContext,
} from '../../types/finance';
import { financeService } from '../../services/financeService';
import {
  buildAdvisorContextFingerprint,
  hasValidPropertyRent,
  isAdvisoryReady,
  validateAdvisoryInputs,
} from '../../utils/advisorState';
import type { QnaEntry } from '../../utils/financialSync';
import { FinancialProvenanceBadge } from './FinancialProvenanceBadge';
import { AdvisorFormattedText } from './AdvisorFormattedText';
import {
  Send,
  MessageSquare,
  AlertCircle,
  HelpCircle,
  CheckCircle2,
  Lock,
} from 'lucide-react';

interface AiAdvisorQnaProps {
  property: PropertyFinancialProfile | null;
  userProfile: UserFinancialContext;
  history?: QnaEntry[];
  contextFingerprint?: string | null;
  onHistoryChange?: (nextHistory: QnaEntry[], contextFingerprint: string | null) => void;
  question?: string;
  onQuestionChange?: (nextQuestion: string) => void;
}

const SUGGESTED_PROMPTS = [
  'Can I comfortably afford this property with my current savings?',
  'What are the strongest leverage points to negotiate this rent?',
  'What happens to my emergency runway after paying the security deposit?',
  'If my company cuts bonuses or income drops 15%, am I still solvent?',
];

export const AiAdvisorQna: React.FC<AiAdvisorQnaProps> = ({
  property,
  userProfile,
  history: controlledHistory,
  contextFingerprint: controlledContextFingerprint,
  onHistoryChange,
  question: controlledQuestion,
  onQuestionChange,
}) => {
  const [localQuestion, setLocalQuestion] = useState<string>('');
  const [localHistory, setLocalHistory] = useState<QnaEntry[]>([]);
  const [isSubmitting, setIsSubmitting] = useState<boolean>(false);
  const [globalError, setGlobalError] = useState<string | null>(null);

  const question = controlledQuestion !== undefined ? controlledQuestion : localQuestion;
  const setQuestion = (next: string) => {
    if (onQuestionChange) {
      onQuestionChange(next);
    } else {
      setLocalQuestion(next);
    }
  };

  const history = controlledHistory ?? localHistory;
  const contextFingerprint = buildAdvisorContextFingerprint(property, userProfile);
  const latestContextRef = useRef<string>(contextFingerprint);
  latestContextRef.current = contextFingerprint;
  const historyRef = useRef<QnaEntry[]>(history);
  historyRef.current = history;

  const setHistory = (
    nextOrUpdater: QnaEntry[] | ((prev: QnaEntry[]) => QnaEntry[]),
    fpOverride?: string | null
  ) => {
    const next =
      typeof nextOrUpdater === 'function'
        ? nextOrUpdater(historyRef.current)
        : nextOrUpdater;
    historyRef.current = next;
    if (onHistoryChange) {
      const fp =
        fpOverride !== undefined
          ? fpOverride
          : next.length === 0
          ? null
          : contextFingerprint;
      onHistoryChange(next, fp);
    } else {
      setLocalHistory(next);
    }
  };

  // Invalidate Q&A history whenever the active property or tenant profile materially changes
  const activeRequestIdRef = useRef<number>(0);
  const abortControllerRef = useRef<AbortController | null>(null);
  const lastContextRef = useRef<string>(controlledContextFingerprint ?? contextFingerprint);

  useEffect(() => {
    const activeStoredFp =
      controlledContextFingerprint !== undefined
        ? controlledContextFingerprint
        : lastContextRef.current;
    if (lastContextRef.current !== contextFingerprint) {
      lastContextRef.current = contextFingerprint;
      if (activeStoredFp !== contextFingerprint) {
        abortControllerRef.current?.abort();
        activeRequestIdRef.current += 1;
        setHistory([]);
        setGlobalError(null);
        setIsSubmitting(false);
      }
    } else if (historyRef.current.length > 0 && activeStoredFp !== contextFingerprint) {
      abortControllerRef.current?.abort();
      activeRequestIdRef.current += 1;
      setHistory([], null);
      setGlobalError(null);
      setIsSubmitting(false);
    }
  }, [contextFingerprint, controlledContextFingerprint]);

  useEffect(() => {
    return () => {
      activeRequestIdRef.current += 1;
      abortControllerRef.current?.abort();
      // Remove incomplete loading entries on unmount so returning never shows a stuck spinner
      if (historyRef.current.some((item) => item.isLoading)) {
        const cleaned = historyRef.current.filter((item) => !item.isLoading);
        if (onHistoryChange) {
          onHistoryChange(cleaned, cleaned.length > 0 ? latestContextRef.current : null);
        }
      }
    };
  }, []);

  const isPrerequisitesMet = isAdvisoryReady(property, userProfile);

  const handleSubmitQuestion = async (textToSubmit?: string) => {
    const promptText = (textToSubmit || question).trim();
    if (!promptText || isSubmitting) return;

    const validation = validateAdvisoryInputs(property, userProfile);
    if (!validation.valid) {
      setGlobalError(validation.message);
      return;
    }
    const activeProperty = property as PropertyFinancialProfile;

    if (promptText.length > 500) {
      setGlobalError('Question exceeds the 500-character maximum.');
      return;
    }

    abortControllerRef.current?.abort();
    const controller = new AbortController();
    abortControllerRef.current = controller;
    const currentRequestId = ++activeRequestIdRef.current;
    const requestFingerprint = buildAdvisorContextFingerprint(activeProperty, userProfile);

    setGlobalError(null);
    setQuestion('');
    setIsSubmitting(true);

    const newEntry: QnaEntry = {
      question: promptText,
      response: null,
      isLoading: true,
      error: null,
      askedAt: new Date().toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' }),
    };

    setHistory((prev) => [newEntry, ...prev], requestFingerprint);

    try {
      const res = await financeService.askAdvisor(
        {
          property: activeProperty,
          userProfile,
          question: promptText,
        },
        { signal: controller.signal }
      );

      if (currentRequestId !== activeRequestIdRef.current) {
        // Discard answer if context changed while inflight
        return;
      }
      if (controller.signal.aborted || requestFingerprint !== latestContextRef.current) {
        return;
      }

      setHistory(
        (prev) =>
          prev.map((item, idx) =>
            idx === 0
              ? { ...item, response: res, isLoading: false, error: null }
              : item
          ),
        requestFingerprint
      );
    } catch (err: any) {
      if (err?.name === 'AbortError' || currentRequestId !== activeRequestIdRef.current) {
        return;
      }
      const errorMsg = err?.message || 'Failed to receive financial answer. Please retry.';
      setHistory(
        (prev) =>
          prev.map((item, idx) =>
            idx === 0
              ? { ...item, isLoading: false, error: errorMsg }
              : item
          ),
        requestFingerprint
      );
    } finally {
      if (currentRequestId === activeRequestIdRef.current) {
        setIsSubmitting(false);
      }
    }
  };

  return (
    <div className="space-y-5">
      {/* Question Input Card */}
      <div className="p-5 rounded-2xl bg-rf-bg-secondary/80 border border-rf-border shadow-md space-y-4">
        <div className="flex items-center justify-between">
          <div className="flex items-center gap-2">
            <MessageSquare className="w-4 h-4 text-rf-teal" />
            <h3 className="text-sm font-mono font-semibold text-slate-100 uppercase tracking-wider">
              Ask AI Financial Advisor
            </h3>
          </div>
          <span className="text-[11px] font-mono text-slate-400">
            Strictly grounded in verified calculations
          </span>
        </div>

        {/* Prerequisite Alert Banner */}
        {!isPrerequisitesMet && (
          <div className="p-3.5 rounded-xl bg-amber-950/40 border border-amber-800/60 text-amber-300 text-xs flex items-center gap-2 font-mono">
            <AlertCircle className="w-4 h-4 shrink-0 text-amber-400" />
            <span>
              {!property
                ? 'Please select or configure a rental property above to enable lease-grounded Q&A.'
                : !hasValidPropertyRent(property)
                ? 'Selected property must have a finite monthly rent greater than ₹0 above to enable lease-grounded Q&A.'
                : 'Please configure your net monthly income in the Tenant Budget Profile above to consult the AI advisor.'}
            </span>
          </div>
        )}

        {/* Input box */}
        <div className="relative">
          <textarea
            rows={3}
            placeholder={
              isPrerequisitesMet
                ? `Ask any question about this property lease (e.g. "Is the deposit too high?", "How much will I save each month?")...`
                : `Select a property and configure your monthly income above to activate the AI Q&A engine.`
            }
            value={question}
            disabled={!isPrerequisitesMet || isSubmitting}
            onChange={(e) => setQuestion(e.target.value)}
            onKeyDown={(e) => {
              if (e.key === 'Enter' && !e.shiftKey) {
                e.preventDefault();
                handleSubmitQuestion();
              }
            }}
            maxLength={500}
            className="w-full px-4 py-3 text-xs font-mono bg-slate-900/90 text-slate-100 border border-slate-700 rounded-xl focus:outline-none focus:ring-1 focus:ring-rf-teal focus:border-rf-teal placeholder:text-slate-500 resize-none disabled:opacity-50 disabled:cursor-not-allowed"
          />
          <div className="flex items-center justify-between mt-2">
            <span className="text-[10px] text-slate-400 font-mono">
              {question.length}/500 chars • Press Enter to submit
            </span>
            <button
              onClick={() => handleSubmitQuestion()}
              disabled={!isPrerequisitesMet || isSubmitting || !question.trim()}
              className="inline-flex items-center gap-2 px-4 py-2 text-xs font-mono font-medium rounded-xl bg-rf-teal hover:bg-rf-teal-bright text-slate-950 font-bold transition-all disabled:opacity-40 disabled:cursor-not-allowed shadow-md"
            >
              <span>{isSubmitting ? 'Consulting Advisor...' : 'Ask Advisor'}</span>
              <Send className="w-3.5 h-3.5" />
            </button>
          </div>
        </div>

        {globalError && (
          <div className="p-3 rounded-xl bg-rose-950/40 border border-rose-800 text-rose-300 text-xs flex items-center gap-2">
            <AlertCircle className="w-4 h-4 shrink-0" />
            <span>{globalError}</span>
          </div>
        )}

        {/* Suggested Quick Prompts */}
        <div className="space-y-2 pt-1 border-t border-slate-800/80">
          <span className="text-[11px] font-mono text-slate-400 uppercase tracking-wider block">
            Suggested Queries
          </span>
          <div className="flex flex-wrap gap-2">
            {SUGGESTED_PROMPTS.map((prompt, idx) => (
              <button
                key={idx}
                onClick={() => handleSubmitQuestion(prompt)}
                disabled={!isPrerequisitesMet || isSubmitting}
                className="text-left text-xs font-mono px-3 py-1.5 rounded-lg bg-slate-900/80 hover:bg-slate-800 text-slate-300 hover:text-white border border-slate-800 hover:border-slate-700 transition-all disabled:opacity-50"
              >
                "{prompt}"
              </button>
            ))}
          </div>
        </div>
      </div>

      {/* Q&A Thread / History */}
      <div className="space-y-4">
        {history.length === 0 && (
          <div className="p-8 text-center rounded-2xl bg-rf-bg-secondary/30 border border-dashed border-slate-800">
            <HelpCircle className="w-8 h-8 text-slate-600 mx-auto mb-2" />
            <h4 className="text-sm font-mono text-slate-400">No Questions Asked Yet</h4>
            <p className="text-xs text-slate-400 max-w-sm mx-auto mt-1">
              Select one of the suggested queries above or type your own question to receive mathematical advice.
            </p>
          </div>
        )}

        {history.map((entry, idx) => (
          <div key={idx} className="p-5 rounded-2xl bg-rf-bg-secondary/60 border border-rf-border space-y-4">
            {/* User Question Header */}
            <div className="flex items-start justify-between gap-3 border-b border-slate-800 pb-3">
              <div className="flex items-start gap-2.5">
                <span className="w-6 h-6 rounded-full bg-slate-800 text-slate-300 flex items-center justify-center font-mono text-xs font-bold shrink-0 mt-0.5">
                  Q
                </span>
                <div>
                  <p className="text-xs font-mono font-semibold text-white leading-relaxed">
                    {entry.question}
                  </p>
                  <span className="text-[10px] text-slate-400 font-mono">Asked at {entry.askedAt}</span>
                </div>
              </div>

              {entry.response && (
                <FinancialProvenanceBadge
                  provenance={entry.response.provenance}
                  modelName={entry.response.modelName}
                />
              )}
            </div>

            {/* Loading State */}
            {entry.isLoading && (
              <div className="flex items-center gap-3 py-4 text-xs font-mono text-slate-400">
                <div className="w-4 h-4 border-2 border-rf-teal border-t-transparent rounded-full animate-spin" />
                <span>Grounding tenant financial metrics and formulating advisory response...</span>
              </div>
            )}

            {/* Error State */}
            {entry.error && (
              <div className="p-3.5 rounded-xl bg-rose-950/30 border border-rose-900/50 text-rose-300 text-xs flex items-center gap-2">
                <AlertCircle className="w-4 h-4 shrink-0" />
                <span>{entry.error}</span>
              </div>
            )}

            {/* Advisor Response */}
            {entry.response && (
              <div className="space-y-4">
                <div className="p-4 rounded-xl bg-slate-900/90 border border-slate-800">
                  <AdvisorFormattedText content={entry.response.answer} compact />
                </div>

                {/* Key Observations */}
                {entry.response.keyObservations && entry.response.keyObservations.length > 0 && (
                  <div className="space-y-1.5 pt-1">
                    <span className="text-[10px] font-mono uppercase tracking-wider text-slate-400 block">
                      Key Financial Observations
                    </span>
                    <ul className="space-y-1">
                      {entry.response.keyObservations.map((obs, obsIdx) => (
                        <li key={obsIdx} className="flex items-start gap-2 text-xs text-slate-300">
                          <CheckCircle2 className="w-3.5 h-3.5 text-rf-teal shrink-0 mt-0.5" />
                          <span>{obs}</span>
                        </li>
                      ))}
                    </ul>
                  </div>
                )}

                {/* Relevant Verified Calculations */}
                {entry.response.relevantCalculations && entry.response.relevantCalculations.length > 0 && (
                  <div className="flex flex-wrap gap-2 pt-1 border-t border-slate-800/60">
                    {entry.response.relevantCalculations.map((calc, calcIdx) => (
                      <span
                        key={calcIdx}
                        className="inline-flex items-center gap-1.5 px-2.5 py-1 rounded-lg text-[11px] font-mono bg-slate-900 text-cyan-300 border border-cyan-900/40"
                      >
                        <Lock className="w-3 h-3 text-cyan-400" />
                        <span>{calc}</span>
                      </span>
                    ))}
                  </div>
                )}
              </div>
            )}
          </div>
        ))}
      </div>
    </div>
  );
};
