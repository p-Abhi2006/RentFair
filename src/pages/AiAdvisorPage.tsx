import React, { useState, useEffect, useRef } from 'react';
import {
  AiDiagnosisResponse,
  HousingStressTestResponse,
  PropertyFinancialProfile,
  UserFinancialContext,
} from '../types/finance';
import {
  financeService,
  EMPTY_USER_PROFILE,
} from '../services/financeService';
import { AiFinancialAdvisorPanel } from '../components/finance/AiFinancialAdvisorPanel';
import { HousingStressTestDashboard } from '../components/finance/HousingStressTestDashboard';
import { AiAdvisorQna } from '../components/finance/AiAdvisorQna';
import { formatInr } from '../utils/formatters';
import { createRequestGuard, isAbortError } from '../utils/requestLifecycle';
import {
  buildAdvisorContextFingerprint,
  CustomStressParams,
  DEFAULT_CUSTOM_STRESS_PARAMS,
  hasValidPropertyRent,
  hasValidUserIncome,
  isAdvisoryReady,
  validateAdvisoryInputs,
} from '../utils/advisorState';
import {
  applyPipedListingToAdvisorSession,
  createInitialAdvisorSession,
  reconcileAdvisorSessionForContext,
  type AdvisorSessionState,
} from '../utils/financialSync';
import { NavTab } from '../components/layout/Navbar';
import { RentalListing } from '../types/rental';
import {
  Sparkles,
  Activity,
  MessageSquare,
  Building2,
  Wallet,
  AlertTriangle,
  ArrowRight,
  RefreshCw,
  X,
  Sliders,
} from 'lucide-react';

interface AiAdvisorPageProps {
  onNavigateTab: (tab: NavTab) => void;
  pipedListing?: RentalListing | null;
  onClearPipedListing?: () => void;
  userProfile?: UserFinancialContext;
  onUserProfileChange?: (nextUser: UserFinancialContext) => void;
  sessionState?: AdvisorSessionState;
  onSessionStateChange?: React.Dispatch<React.SetStateAction<AdvisorSessionState>>;
}

const SAMPLE_PROPERTIES: PropertyFinancialProfile[] = [
  {
    propertyId: 'sample-wf-1',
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
  },
  {
    propertyId: 'sample-ind-2',
    propertyTitle: '3 BHK Indiranagar Prime Metro View',
    locality: 'Indiranagar',
    monthlyRent: 52000,
    maintenanceCharges: 5000,
    utilityExpenses: 3500,
    commuteExpenses: 1000,
    otherHousingExpenses: 0,
    securityDeposit: 200000,
    brokerageFee: 26000,
    movingAndSetupCosts: 10000,
  },
  {
    propertyId: 'sample-hsr-3',
    propertyTitle: '1.5 BHK HSR Layout Startup Hub',
    locality: 'HSR Layout',
    monthlyRent: 22000,
    maintenanceCharges: 2000,
    utilityExpenses: 2000,
    commuteExpenses: 1200,
    otherHousingExpenses: 0,
    securityDeposit: 66000,
    brokerageFee: 0,
    movingAndSetupCosts: 4500,
  },
];

export const AiAdvisorPage: React.FC<AiAdvisorPageProps> = (props) => {
  const { pipedListing } = props;
  const [userProfile, setUserProfile] = useState<UserFinancialContext>(EMPTY_USER_PROFILE);
  const [property, setProperty] = useState<PropertyFinancialProfile | null>(() => {
    if (pipedListing) {
      return null;
    }
    return null;
  });
  const [diagnosis, setDiagnosis] = useState<AiDiagnosisResponse | null>(null);
  const [stressTest, setStressTest] = useState<HousingStressTestResponse | null>(null);

  return (
    <AiAdvisorPageContent
      {...props}
      standaloneUserProfile={userProfile}
      onStandaloneUserProfileChange={setUserProfile}
      standaloneInitialProperty={property}
      standaloneInitialDiagnosis={diagnosis}
      standaloneInitialStressTest={stressTest}
      onStandalonePropertyReset={setProperty}
      onStandaloneDiagnosisReset={setDiagnosis}
      onStandaloneStressTestReset={setStressTest}
    />
  );
};

interface AiAdvisorPageContentProps extends AiAdvisorPageProps {
  standaloneUserProfile: UserFinancialContext;
  onStandaloneUserProfileChange: React.Dispatch<React.SetStateAction<UserFinancialContext>>;
  standaloneInitialProperty: PropertyFinancialProfile | null;
  standaloneInitialDiagnosis: AiDiagnosisResponse | null;
  standaloneInitialStressTest: HousingStressTestResponse | null;
  onStandalonePropertyReset: React.Dispatch<React.SetStateAction<PropertyFinancialProfile | null>>;
  onStandaloneDiagnosisReset: React.Dispatch<React.SetStateAction<AiDiagnosisResponse | null>>;
  onStandaloneStressTestReset: React.Dispatch<React.SetStateAction<HousingStressTestResponse | null>>;
}

const AiAdvisorPageContent: React.FC<AiAdvisorPageContentProps> = ({
  onNavigateTab,
  pipedListing,
  onClearPipedListing,
  userProfile: controlledUserProfile,
  onUserProfileChange,
  sessionState: controlledSession,
  onSessionStateChange,
  standaloneUserProfile,
  onStandaloneUserProfileChange,
  standaloneInitialProperty,
  standaloneInitialDiagnosis,
  standaloneInitialStressTest,
  onStandalonePropertyReset,
  onStandaloneDiagnosisReset,
  onStandaloneStressTestReset,
}) => {
  const [localSession, setLocalSession] = useState<AdvisorSessionState>(() => ({
    ...createInitialAdvisorSession(),
    property: standaloneInitialProperty,
    diagnosis: standaloneInitialDiagnosis,
    stressTest: standaloneInitialStressTest,
  }));
  const [showProfileDrawer, setShowProfileDrawer] = useState<boolean>(false);

  // Loading flags remain component-local so unmount cancellation never leaves a stuck spinner
  const [isLoadingDiagnosis, setIsLoadingDiagnosis] = useState<boolean>(false);
  const [isLoadingStress, setIsLoadingStress] = useState<boolean>(false);

  const userProfile = controlledUserProfile ?? standaloneUserProfile;
  const setUserProfile = (
    nextOrUpdater: UserFinancialContext | ((prev: UserFinancialContext) => UserFinancialContext)
  ) => {
    const next =
      typeof nextOrUpdater === 'function' ? nextOrUpdater(userProfile) : nextOrUpdater;
    if (onUserProfileChange) {
      onUserProfileChange(next);
    } else {
      onStandaloneUserProfileChange(next);
    }
  };

  const rawSession = controlledSession ?? localSession;
  const setSession = onSessionStateChange ?? setLocalSession;
  const session = reconcileAdvisorSessionForContext(
    rawSession,
    rawSession.property,
    userProfile
  );

  const {
    activeTab,
    property,
    diagnosis,
    diagnosisError,
    stressTest,
    stressError,
    selectedStressScenarioId,
    showCustomStressControls,
    customStressParams,
    qnaHistory,
    qnaContextFingerprint,
    qnaDraft,
    customFocusArea,
    showCalculationProof,
  } = session;

  const setActiveTab = (tab: 'diagnosis' | 'stress' | 'qna') =>
    setSession((prev) => ({ ...prev, activeTab: tab }));
  const setProperty = (nextProperty: PropertyFinancialProfile | null) => {
    if (nextProperty === null) onStandalonePropertyReset(null);
    setSession((prev) => ({ ...prev, property: nextProperty }));
  };
  const setDiagnosis = (nextDiagnosis: AiDiagnosisResponse | null) => {
    if (nextDiagnosis === null) onStandaloneDiagnosisReset(null);
    setSession((prev) => ({
      ...prev,
      diagnosis: nextDiagnosis,
      ...(nextDiagnosis === null ? { diagnosisFingerprint: null } : {}),
    }));
  };
  const setStressTest = (nextStressTest: HousingStressTestResponse | null) => {
    if (nextStressTest === null) onStandaloneStressTestReset(null);
    setSession((prev) => ({
      ...prev,
      stressTest: nextStressTest,
      ...(nextStressTest === null ? { stressTestFingerprint: null } : {}),
    }));
  };
  const setDiagnosisError = (nextError: string | null) =>
    setSession((prev) => ({ ...prev, diagnosisError: nextError }));
  const setStressError = (nextError: string | null) =>
    setSession((prev) => ({ ...prev, stressError: nextError }));
  const setSelectedStressScenarioId = (id: string) =>
    setSession((prev) => ({ ...prev, selectedStressScenarioId: id }));
  const setShowCustomStressControls = (
    nextOrUpdater: boolean | ((prev: boolean) => boolean)
  ) =>
    setSession((prev) => ({
      ...prev,
      showCustomStressControls:
        typeof nextOrUpdater === 'function'
          ? nextOrUpdater(prev.showCustomStressControls)
          : nextOrUpdater,
    }));
  const setCustomStressParams = (params: CustomStressParams) =>
    setSession((prev) => ({ ...prev, customStressParams: params }));

  // Active Async Request and Abort Tracking
  const activeRequestIdRef = useRef<number>(0);
  const abortControllerRef = useRef<AbortController | null>(null);
  const customStressGuardRef = useRef(createRequestGuard());
  const lastDiagnosisFocusRef = useRef<string | undefined>(session.lastDiagnosisFocus);
  const lastSubmittedStressParamsRef = useRef<CustomStressParams | null>(
    session.lastSubmittedStressParams
  );
  const latestPropertyRef = useRef<PropertyFinancialProfile | null>(property);
  const latestUserProfileRef = useRef<UserFinancialContext>(userProfile);
  latestPropertyRef.current = property;
  latestUserProfileRef.current = userProfile;

  const invalidateAnalysis = () => {
    abortControllerRef.current?.abort();
    activeRequestIdRef.current += 1;
    customStressGuardRef.current.cancel();
    lastDiagnosisFocusRef.current = undefined;
    lastSubmittedStressParamsRef.current = null;
    setDiagnosis(null);
    setStressTest(null);
    setSession((prev) => ({
      ...prev,
      diagnosis: null,
      diagnosisFingerprint: null,
      diagnosisError: null,
      lastDiagnosisFocus: undefined,
      stressTest: null,
      stressTestFingerprint: null,
      stressError: null,
      lastSubmittedStressParams: null,
      qnaHistory: [],
      qnaContextFingerprint: null,
    }));
    setIsLoadingDiagnosis(false);
    setIsLoadingStress(false);
  };

  useEffect(() => {
    return () => {
      activeRequestIdRef.current += 1;
      abortControllerRef.current?.abort();
      customStressGuardRef.current.cancel();
    };
  }, []);

  // Reconcile stale results if userProfile changed while away from Advisor
  useEffect(() => {
    setSession((prev) =>
      reconcileAdvisorSessionForContext(prev, prev.property, userProfile)
    );
  }, [userProfile]);

  // Consume newly pipedListing once without reapplying on future tab revisits
  useEffect(() => {
    if (pipedListing) {
      abortControllerRef.current?.abort();
      activeRequestIdRef.current += 1;
      customStressGuardRef.current.cancel();
      setIsLoadingDiagnosis(false);
      setIsLoadingStress(false);
      setSession((prev) =>
        applyPipedListingToAdvisorSession(prev, pipedListing, userProfile)
      );
      onClearPipedListing?.();
    }
  }, [pipedListing]);

  const runDiagnosisRequest = async (
    propToEvaluate: PropertyFinancialProfile | null,
    userToEvaluate: UserFinancialContext,
    focusArea?: string
  ) => {
    const validation = validateAdvisoryInputs(propToEvaluate, userToEvaluate);
    if (!validation.valid) {
      abortControllerRef.current?.abort();
      activeRequestIdRef.current += 1;
      setIsLoadingDiagnosis(false);
      setDiagnosisError(validation.message);
      if (validation.reason === 'missing-income') {
        setShowProfileDrawer(true);
      }
      return;
    }
    const validProperty = propToEvaluate as PropertyFinancialProfile;
    const requestFingerprint = buildAdvisorContextFingerprint(validProperty, userToEvaluate);

    abortControllerRef.current?.abort();
    const controller = new AbortController();
    abortControllerRef.current = controller;
    const currentRequestId = ++activeRequestIdRef.current;
    lastDiagnosisFocusRef.current = focusArea;

    setIsLoadingDiagnosis(true);
    setDiagnosisError(null);

    try {
      const diagRes = await financeService.diagnoseHousing(
        {
          property: validProperty,
          userProfile: userToEvaluate,
          specificFocusArea: focusArea,
        },
        { signal: controller.signal }
      );

      if (currentRequestId !== activeRequestIdRef.current) {
        // Discard stale response if context or property changed while request was in progress
        return;
      }

      const latestFingerprint = buildAdvisorContextFingerprint(
        latestPropertyRef.current,
        latestUserProfileRef.current
      );
      if (controller.signal.aborted || requestFingerprint !== latestFingerprint) {
        return;
      }

      setSession((prev) => {
        const sessionFingerprint = buildAdvisorContextFingerprint(
          prev.property,
          latestUserProfileRef.current
        );
        if (requestFingerprint !== sessionFingerprint) {
          return prev;
        }
        return {
          ...prev,
          diagnosis: diagRes,
          diagnosisFingerprint: requestFingerprint,
          diagnosisError: null,
          lastDiagnosisFocus: focusArea,
        };
      });
    } catch (err: any) {
      if (isAbortError(err) || currentRequestId !== activeRequestIdRef.current) {
        return; // Aborted or superseded by newer request; suppress error
      }
      setSession((prev) => ({
        ...prev,
        diagnosis: null,
        diagnosisFingerprint: null,
        diagnosisError: err?.message || 'Failed to complete AI financial diagnosis.',
      }));
    } finally {
      if (currentRequestId === activeRequestIdRef.current) {
        setIsLoadingDiagnosis(false);
      }
    }
  };

  const loadAllAdvisoryData = async (
    propToEvaluate: PropertyFinancialProfile | null,
    userToEvaluate: UserFinancialContext,
    focusArea?: string
  ) => {
    const validation = validateAdvisoryInputs(propToEvaluate, userToEvaluate);
    if (!validation.valid) {
      abortControllerRef.current?.abort();
      activeRequestIdRef.current += 1;
      customStressGuardRef.current.cancel();
      setIsLoadingDiagnosis(false);
      setIsLoadingStress(false);
      setDiagnosisError(validation.message);
      if (validation.reason === 'missing-income') {
        setShowProfileDrawer(true);
      }
      return;
    }

    // Invalidate old results immediately on new request
    setDiagnosis(null);
    setStressTest(null);
    setIsLoadingDiagnosis(true);
    setIsLoadingStress(true);
    setSession((prev) => ({
      ...prev,
      diagnosis: null,
      diagnosisFingerprint: null,
      diagnosisError: null,
      stressTest: null,
      stressTestFingerprint: null,
      stressError: null,
      lastSubmittedStressParams: null,
    }));
    lastSubmittedStressParamsRef.current = null;

    await Promise.allSettled([
      runDiagnosisRequest(propToEvaluate, userToEvaluate, focusArea),
      handleRerunCustomStress(undefined, propToEvaluate, userToEvaluate),
    ]);
  };

  const handleSelectSample = (sample: PropertyFinancialProfile) => {
    if (
      buildAdvisorContextFingerprint(sample, userProfile) !==
      buildAdvisorContextFingerprint(property, userProfile)
    ) {
      invalidateAnalysis();
    }
    if (onClearPipedListing) onClearPipedListing();
    setProperty(sample);
  };

  const handleClearProperty = () => {
    invalidateAnalysis();
    if (onClearPipedListing) onClearPipedListing();
    setProperty(null);
    setDiagnosis(null);
    setStressTest(null);
    setSession((prev) => ({
      ...prev,
      property: null,
      diagnosis: null,
      diagnosisFingerprint: null,
      stressTest: null,
      stressTestFingerprint: null,
      selectedStressScenarioId: 'COMPOUND_CRISIS',
      showCustomStressControls: false,
      customStressParams: { ...DEFAULT_CUSTOM_STRESS_PARAMS },
      qnaHistory: [],
      qnaContextFingerprint: null,
      qnaDraft: '',
      customFocusArea: '',
      showCalculationProof: false,
    }));
  };

  const handleRerunCustomStress = async (
    customParams?: CustomStressParams,
    propOverride?: PropertyFinancialProfile | null,
    userOverride?: UserFinancialContext
  ) => {
    const activeProperty = propOverride !== undefined ? propOverride : property;
    const activeUser = userOverride !== undefined ? userOverride : userProfile;
    const validation = validateAdvisoryInputs(activeProperty, activeUser);
    if (!validation.valid) {
      customStressGuardRef.current.cancel();
      setIsLoadingStress(false);
      setStressError(validation.message);
      if (validation.reason === 'missing-income') {
        setShowProfileDrawer(true);
      }
      return;
    }
    const validProperty = activeProperty as PropertyFinancialProfile;
    const requestFingerprint = buildAdvisorContextFingerprint(validProperty, activeUser);

    lastSubmittedStressParamsRef.current = customParams ?? null;
    const { seq, signal } = customStressGuardRef.current.begin();
    setIsLoadingStress(true);
    setStressError(null);
    try {
      const res = await financeService.executeStressTest(
        {
          property: validProperty,
          userProfile: activeUser,
          ...(customParams
            ? {
                customIncomeReductionPercentage: customParams.incomeReduction,
                customRentEscalationPercentage: customParams.rentEscalation,
                customUtilityCommuteInflationPercentage: customParams.expenseInflation,
              }
            : {}),
        },
        { signal }
      );
      const latestFingerprint = buildAdvisorContextFingerprint(
        latestPropertyRef.current,
        latestUserProfileRef.current
      );
      if (
        signal.aborted ||
        !customStressGuardRef.current.isCurrent(seq) ||
        requestFingerprint !== latestFingerprint
      ) {
        return;
      }
      setSession((prev) => {
        const sessionFingerprint = buildAdvisorContextFingerprint(
          prev.property,
          latestUserProfileRef.current
        );
        if (requestFingerprint !== sessionFingerprint) {
          return prev;
        }
        return {
          ...prev,
          stressTest: res,
          stressTestFingerprint: requestFingerprint,
          stressError: null,
          lastSubmittedStressParams: customParams ?? null,
        };
      });
    } catch (err: any) {
      if (isAbortError(err) || !customStressGuardRef.current.isCurrent(seq)) {
        return;
      }
      setStressError(err?.message || 'Stress test simulation failed.');
    } finally {
      if (customStressGuardRef.current.isCurrent(seq)) {
        setIsLoadingStress(false);
      }
    }
  };

  const handleRefineDiagnosis = (focusArea?: string) => {
    runDiagnosisRequest(property, userProfile, focusArea);
  };

  const validPropertyRent = hasValidPropertyRent(property);
  const validUserIncome = hasValidUserIncome(userProfile);
  const isReady = isAdvisoryReady(property, userProfile);

  return (
    <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8 py-8 space-y-8 animate-fadeIn">
      {/* Top Banner / Hero */}
      <div className="flex flex-col md:flex-row md:items-center justify-between gap-4 border-b border-rf-border pb-6">
        <div>
          <div className="inline-flex items-center gap-2 px-3 py-1 rounded-full text-xs font-mono bg-purple-950/40 text-purple-300 border border-purple-700/50 mb-3 shadow-subtle">
            <Sparkles className="w-3.5 h-3.5 text-purple-400" />
            <span>RentFair 2.0 • AI Financial Advisor & Macro Stress Engine</span>
          </div>
          <h1 className="text-3xl font-bold font-mono tracking-tight text-white">
            AI Financial Advisor & Stress Test
          </h1>
          <p className="text-sm text-slate-400 mt-1 max-w-2xl">
            Deterministic financial stress simulation (-15% income, +10% rent, +20% inflation, compound crisis)
            coupled with LLM-grounded lease negotiation intelligence.
          </p>
        </div>

        {/* Quick Actions & Budget Profile Drawer Toggle */}
        <div className="flex items-center gap-3">
          <button
            onClick={() => setShowProfileDrawer(!showProfileDrawer)}
            className="inline-flex items-center gap-2 px-3.5 py-2 text-xs font-mono font-medium rounded-xl bg-rf-bg-secondary hover:bg-slate-800 text-slate-200 border border-rf-border transition-all"
          >
            <Wallet className="w-4 h-4 text-rf-teal" />
            <span>Tenant Budget Profile</span>
            <span className="text-[10px] text-rf-teal font-bold bg-rf-teal/10 px-1.5 py-0.5 rounded border border-rf-teal/30">
              {validUserIncome ? `${formatInr(userProfile.monthlyIncome)}/mo` : 'Set Income'}
            </span>
          </button>

          <button
            onClick={() => loadAllAdvisoryData(property, userProfile)}
            disabled={isLoadingDiagnosis || isLoadingStress || !isReady}
            className="p-2 text-slate-400 hover:text-white rounded-xl bg-rf-bg-secondary border border-rf-border hover:bg-slate-800 transition-all disabled:opacity-50"
            title="Refresh Analysis"
          >
            <RefreshCw className={`w-4 h-4 ${isLoadingDiagnosis || isLoadingStress ? 'animate-spin' : ''}`} />
          </button>
        </div>
      </div>

      {/* Tenant Budget Profile Drawer (Collapsible) */}
      {showProfileDrawer && (
        <div className="p-5 rounded-2xl bg-rf-bg-secondary/90 border border-rf-border shadow-xl space-y-4">
          <div className="flex items-center justify-between border-b border-slate-800 pb-3">
            <h3 className="text-sm font-mono font-bold text-slate-200 uppercase tracking-wider flex items-center gap-2">
              <Wallet className="w-4 h-4 text-rf-teal" />
              <span>Active Tenant Financial Profile</span>
            </h3>
            <span className="text-xs text-slate-400 font-mono">
              Synchronized with Smart Housing Budget
            </span>
          </div>

          <div className="grid grid-cols-2 sm:grid-cols-4 gap-4">
            <div>
              <label className="text-[11px] font-mono text-slate-400 block mb-1">
                Monthly Net Income <span className="text-rose-400">*</span>
              </label>
              <input
                type="number"
                min="1"
                step="any"
                placeholder="e.g. 95000"
                value={userProfile.monthlyIncome || ''}
                onChange={(e) => {
                  invalidateAnalysis();
                  setUserProfile((prev) => ({
                    ...prev,
                    monthlyIncome: e.target.value === '' ? 0 : Number(e.target.value),
                  }));
                }}
                className="w-full px-3 py-2 text-xs font-mono bg-slate-900 text-slate-100 border border-slate-700 rounded-xl focus:border-rf-teal focus:outline-none"
              />
            </div>
            <div>
              <label className="text-[11px] font-mono text-slate-400 block mb-1">Living Expenses (₹)</label>
              <input
                type="number"
                min="0"
                step="any"
                placeholder="e.g. 40000"
                value={userProfile.nonHousingLivingExpenses ?? ''}
                onChange={(e) => {
                  invalidateAnalysis();
                  setUserProfile((prev) => ({
                    ...prev,
                    nonHousingLivingExpenses: e.target.value === '' ? undefined : Number(e.target.value),
                  }));
                }}
                className="w-full px-3 py-2 text-xs font-mono bg-slate-900 text-slate-100 border border-slate-700 rounded-xl focus:border-rf-teal focus:outline-none"
              />
            </div>
            <div>
              <label className="text-[11px] font-mono text-slate-400 block mb-1">Target Savings (₹)</label>
              <input
                type="number"
                min="0"
                step="any"
                placeholder="e.g. 25000"
                value={userProfile.monthlySavingsTarget ?? ''}
                onChange={(e) => {
                  invalidateAnalysis();
                  setUserProfile((prev) => ({
                    ...prev,
                    monthlySavingsTarget: e.target.value === '' ? undefined : Number(e.target.value),
                  }));
                }}
                className="w-full px-3 py-2 text-xs font-mono bg-slate-900 text-slate-100 border border-slate-700 rounded-xl focus:border-rf-teal focus:outline-none"
              />
            </div>
            <div>
              <label className="text-[11px] font-mono text-slate-400 block mb-1">Liquid Savings (₹)</label>
              <input
                type="number"
                min="0"
                step="any"
                placeholder="e.g. 220000"
                value={userProfile.currentSavings ?? ''}
                onChange={(e) => {
                  invalidateAnalysis();
                  setUserProfile((prev) => ({
                    ...prev,
                    currentSavings: e.target.value === '' ? undefined : Number(e.target.value),
                  }));
                }}
                className="w-full px-3 py-2 text-xs font-mono bg-slate-900 text-slate-100 border border-slate-700 rounded-xl focus:border-rf-teal focus:outline-none"
              />
            </div>
          </div>

          <div className="flex flex-wrap items-center justify-between gap-3 pt-3 border-t border-slate-800">
            <div className="flex flex-wrap items-center gap-2">
              <span className="text-[10px] font-mono text-slate-400">Sample Profiles:</span>
              <button
                type="button"
                onClick={() => {
                  invalidateAnalysis();
                  setUserProfile({
                    monthlyIncome: 95000,
                    nonHousingLivingExpenses: 40000,
                    monthlySavingsTarget: 25000,
                    currentSavings: 220000,
                    customHousingRatioPercentage: 30,
                  });
                }}
                className="text-[11px] font-mono px-2.5 py-1 rounded-lg bg-slate-800 hover:bg-slate-700 text-slate-200 border border-slate-700 transition"
              >
                Bangalore Tech (₹95k/mo)
              </button>
              <button
                type="button"
                onClick={() => {
                  invalidateAnalysis();
                  setUserProfile({
                    monthlyIncome: 45000,
                    nonHousingLivingExpenses: 23000,
                    monthlySavingsTarget: 10000,
                    currentSavings: 60000,
                    customHousingRatioPercentage: 25,
                  });
                }}
                className="text-[11px] font-mono px-2.5 py-1 rounded-lg bg-slate-800 hover:bg-slate-700 text-slate-200 border border-slate-700 transition"
              >
                Early Career (₹45k/mo)
              </button>
              <button
                type="button"
                onClick={() => {
                  invalidateAnalysis();
                  setUserProfile(EMPTY_USER_PROFILE);
                }}
                className="text-[11px] font-mono px-2.5 py-1 rounded-lg bg-slate-900 hover:bg-slate-800 text-slate-400 border border-slate-800 transition"
              >
                Clear Profile
              </button>
            </div>

            <button
              onClick={() => {
                setShowProfileDrawer(false);
                if (isAdvisoryReady(property, userProfile)) {
                  loadAllAdvisoryData(property, userProfile);
                }
              }}
              className="px-4 py-2 text-xs font-mono font-medium rounded-xl bg-rf-teal hover:bg-rf-teal-bright text-slate-950 font-bold transition-all ml-auto"
            >
              Apply Profile
            </button>
          </div>
        </div>
      )}

      {/* Property Selector Bar */}
      <div className="p-4 rounded-2xl bg-rf-bg-secondary/40 border border-rf-border flex flex-col md:flex-row items-start md:items-center justify-between gap-4">
        <div className="flex items-center gap-3">
          <div className="p-2.5 rounded-xl bg-slate-900 border border-slate-800 text-cyan-400">
            <Building2 className="w-5 h-5" />
          </div>
          <div>
            <span className="text-[10px] font-mono uppercase tracking-wider text-slate-400 block">
              Active Evaluation Property
            </span>
            <div className="text-sm font-bold font-mono text-white flex items-center gap-2">
              {property ? (
                <>
                  <span>{property.propertyTitle}</span>
                  <span className="text-xs text-rf-teal font-normal">({property.locality})</span>
                  <button
                    type="button"
                    onClick={handleClearProperty}
                    className="p-1 rounded-lg bg-slate-800/80 hover:bg-rose-950/60 text-slate-400 hover:text-rose-300 border border-slate-700 hover:border-rose-700 transition ml-1"
                    title="Clear property selection"
                  >
                    <X className="w-3.5 h-3.5" />
                  </button>
                </>
              ) : (
                <span className="text-slate-400 font-normal italic text-xs">No property selected</span>
              )}
            </div>
          </div>
        </div>

        <div className="flex items-center gap-2 flex-wrap">
          <span className="text-xs font-mono text-slate-400 mr-1 hidden sm:inline">Try Sample:</span>
          {SAMPLE_PROPERTIES.map((samp) => (
            <button
              key={samp.propertyId}
              onClick={() => handleSelectSample(samp)}
              className={`px-3 py-1.5 rounded-lg text-xs font-mono transition-all border ${property?.propertyId === samp.propertyId
                ? 'bg-slate-800 text-white border-rf-teal shadow-sm'
                : 'bg-slate-900/60 text-slate-400 border-slate-800 hover:text-slate-200'
                }`}
            >
              {samp.locality} ({formatInr(samp.monthlyRent)}/mo)
            </button>
          ))}
          <button
            onClick={() => onNavigateTab('explore')}
            className="px-3 py-1.5 rounded-lg text-xs font-mono text-rf-teal hover:text-rf-teal-bright transition-all flex items-center gap-1 ml-1"
          >
            <span>Explore Listings</span>
            <ArrowRight className="w-3.5 h-3.5" />
          </button>
        </div>
      </div>

      {/* Main Advisory & Stress Test Navigation Tabs */}
      <div className="flex border-b border-rf-border">
        <button
          onClick={() => setActiveTab('diagnosis')}
          className={`flex items-center gap-2 px-5 py-3 text-xs font-mono font-medium border-b-2 transition-all ${activeTab === 'diagnosis'
            ? 'border-rf-teal text-white bg-rf-teal/5'
            : 'border-transparent text-slate-400 hover:text-slate-200'
            }`}
        >
          <Sparkles className="w-4 h-4 text-purple-400" />
          <span>AI Financial Diagnosis</span>
          {diagnosisError && (
            <span className="px-1.5 py-0.5 rounded text-[10px] font-mono bg-rose-950/70 text-rose-300 border border-rose-700/60">
              Error
            </span>
          )}
        </button>

        <button
          onClick={() => setActiveTab('stress')}
          className={`flex items-center gap-2 px-5 py-3 text-xs font-mono font-medium border-b-2 transition-all ${activeTab === 'stress'
            ? 'border-rf-teal text-white bg-rf-teal/5'
            : 'border-transparent text-slate-400 hover:text-slate-200'
            }`}
        >
          <Activity className="w-4 h-4 text-rose-400" />
          <span>Housing Stress Testing (4 Shocks)</span>
          {stressError && (
            <span className="px-1.5 py-0.5 rounded text-[10px] font-mono bg-amber-950/70 text-amber-300 border border-amber-700/60">
              Error
            </span>
          )}
        </button>

        <button
          onClick={() => setActiveTab('qna')}
          className={`flex items-center gap-2 px-5 py-3 text-xs font-mono font-medium border-b-2 transition-all ${activeTab === 'qna'
            ? 'border-rf-teal text-white bg-rf-teal/5'
            : 'border-transparent text-slate-400 hover:text-slate-200'
            }`}
        >
          <MessageSquare className="w-4 h-4 text-cyan-400" />
          <span>Interactive Q&A Engine</span>
        </button>
      </div>

      {/* Independent Operation Error Displays */}
      {diagnosisError && (
        <div className="p-4 rounded-xl bg-rose-950/40 border border-rose-800 text-rose-300 text-xs flex items-center gap-2.5">
          <AlertTriangle className="w-5 h-5 shrink-0 text-rose-400" />
          <div className="flex-1">
            <span className="font-bold">AI Diagnosis Notice: </span>
            <span>{diagnosisError}</span>
          </div>
          {isReady && (
            <button
              type="button"
              onClick={() => runDiagnosisRequest(property, userProfile, lastDiagnosisFocusRef.current)}
              disabled={isLoadingDiagnosis}
              className="px-3 py-1 bg-rose-900/60 hover:bg-rose-900 rounded-lg text-white font-mono text-[11px] disabled:opacity-50"
            >
              {isLoadingDiagnosis ? 'Retrying...' : 'Retry Diagnosis'}
            </button>
          )}
        </div>
      )}

      {stressError && (
        <div className="p-4 rounded-xl bg-amber-950/40 border border-amber-800 text-amber-200 text-xs flex items-center gap-2.5">
          <AlertTriangle className="w-5 h-5 shrink-0 text-amber-400" />
          <div className="flex-1">
            <span className="font-bold">Stress Simulation Notice: </span>
            <span>{stressError}</span>
          </div>
          {isReady && (
            <button
              type="button"
              onClick={() => handleRerunCustomStress(lastSubmittedStressParamsRef.current ?? undefined)}
              disabled={isLoadingStress}
              className="px-3 py-1 bg-amber-900/60 hover:bg-amber-900 rounded-lg text-white font-mono text-[11px] disabled:opacity-50"
            >
              {isLoadingStress ? 'Retrying...' : 'Retry Stress Test'}
            </button>
          )}
        </div>
      )}

      {/* Content Rendering: Setup/Empty State vs Persistent Active Tabs */}
      {!isReady ? (
        <div className="rounded-2xl bg-rf-bg-secondary/40 border border-rf-border p-8 sm:p-12 text-center flex flex-col items-center justify-center min-h-[440px] space-y-5">
          <div className="w-16 h-16 rounded-2xl bg-purple-950/40 border border-purple-700/50 flex items-center justify-center">
            <Sparkles className="w-8 h-8 text-purple-400" />
          </div>
          <div className="max-w-lg">
            <h2 className="text-lg font-bold font-mono text-white">AI Financial Advisor & Stress Simulation</h2>
            <p className="text-xs text-slate-300 mt-2 leading-relaxed font-sans">
              Get LLM-grounded lease negotiation tactics and simulate 4 macroeconomic shocks against verified mathematical proofs. To begin, configure a rental property with a valid monthly rent greater than ₹0 and your monthly income.
            </p>
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-2 gap-4 max-w-xl w-full text-left pt-2">
            <div className={`p-4 rounded-xl border ${validPropertyRent ? 'bg-emerald-950/20 border-emerald-500/30' : 'bg-slate-900/80 border-slate-800'}`}>
              <div className="flex items-center justify-between mb-1.5">
                <span className="text-[11px] font-mono font-bold uppercase text-slate-300 flex items-center gap-1.5">
                  <Building2 className="w-4 h-4 text-cyan-400" /> 1. Rental Property
                </span>
                {validPropertyRent ? (
                  <span className="text-[10px] text-emerald-300 font-mono">Configured</span>
                ) : property ? (
                  <span className="text-[10px] text-rose-400 font-mono">Invalid Rent</span>
                ) : (
                  <span className="text-[10px] text-amber-400 font-mono">Required</span>
                )}
              </div>
              <p className="text-[11px] text-slate-400 leading-snug mb-3 font-sans">
                {validPropertyRent && property
                  ? `${property.propertyTitle} (${formatInr(property.monthlyRent)}/mo)`
                  : property
                  ? `Selected property "${property.propertyTitle || property.locality || 'Current Selection'}" does not have a valid monthly rent greater than ₹0. Select a priced sample below or choose another listing.`
                  : 'Select an optional sample property above or choose an active listing from Explore Rentals.'}
              </p>
              {!validPropertyRent && (
                <div className="flex flex-wrap gap-1.5">
                  {SAMPLE_PROPERTIES.map((samp) => (
                    <button
                      key={samp.propertyId}
                      type="button"
                      onClick={() => handleSelectSample(samp)}
                      className="text-[10px] font-mono px-2 py-1 rounded bg-slate-800 hover:bg-slate-700 text-slate-200 border border-slate-700"
                    >
                      {samp.locality} ({formatInr(samp.monthlyRent)}/mo)
                    </button>
                  ))}
                </div>
              )}
            </div>

            <div className={`p-4 rounded-xl border ${validUserIncome ? 'bg-emerald-950/20 border-emerald-500/30' : 'bg-slate-900/80 border-slate-800'}`}>
              <div className="flex items-center justify-between mb-1.5">
                <span className="text-[11px] font-mono font-bold uppercase text-slate-300 flex items-center gap-1.5">
                  <Wallet className="w-4 h-4 text-rf-teal" /> 2. Tenant Net Income
                </span>
                {validUserIncome ? (
                  <span className="text-[10px] text-emerald-300 font-mono">Configured</span>
                ) : (
                  <span className="text-[10px] text-amber-400 font-mono">Required</span>
                )}
              </div>
              <p className="text-[11px] text-slate-400 leading-snug mb-3 font-sans">
                {validUserIncome
                  ? `${formatInr(userProfile.monthlyIncome)}/mo take-home pay`
                  : 'Your post-tax monthly earnings (> ₹0) are required to compute sustainable rent ratios and downside reserves.'}
              </p>
              <button
                type="button"
                onClick={() => setShowProfileDrawer(true)}
                className="text-[10px] font-mono px-3 py-1.5 rounded-lg bg-rf-teal/20 text-rf-teal border border-rf-teal/40 hover:bg-rf-teal/30 transition flex items-center gap-1"
              >
                <Sliders className="w-3 h-3" />
                <span>Configure Tenant Profile</span>
              </button>
            </div>
          </div>
        </div>
      ) : (
        <>
          {/* Tab 1: AI Financial Diagnosis Panel (kept mounted to preserve focus draft & drawer state) */}
          <div className={activeTab === 'diagnosis' ? 'block' : 'hidden'} hidden={activeTab !== 'diagnosis'}>
            {isLoadingDiagnosis && !diagnosis ? (
              <div className="p-16 text-center rounded-2xl bg-rf-bg-secondary/30 border border-slate-800 space-y-3">
                <div className="w-8 h-8 border-2 border-rf-teal border-t-transparent rounded-full animate-spin mx-auto" />
                <div className="text-sm font-mono text-slate-300">Synthesizing Grounded Financial Diagnosis...</div>
                <p className="text-xs text-slate-400 max-w-sm mx-auto font-sans">
                  Running deterministic Java calculations and grounding the AI advisor in verified mathematical proof.
                </p>
              </div>
            ) : diagnosis ? (
              <AiFinancialAdvisorPanel
                diagnosis={diagnosis}
                onRefreshDiagnosis={handleRefineDiagnosis}
                isLoading={isLoadingDiagnosis}
                showCalculationProof={showCalculationProof}
                onToggleCalculationProof={() =>
                  setSession((prev) => ({
                    ...prev,
                    showCalculationProof: !prev.showCalculationProof,
                  }))
                }
                customFocusArea={customFocusArea}
                onCustomFocusAreaChange={(val) =>
                  setSession((prev) => ({ ...prev, customFocusArea: val }))
                }
              />
            ) : !diagnosisError ? (
              <div className="rounded-2xl bg-gradient-to-r from-purple-950/50 to-slate-900 border border-purple-500/40 p-8 text-center flex flex-col items-center justify-center space-y-4 shadow-xl">
                <div className="w-12 h-12 rounded-xl bg-purple-900/40 border border-purple-600/40 flex items-center justify-center">
                  <Sparkles className="w-6 h-6 text-purple-300" />
                </div>
                <div className="max-w-md">
                  <h3 className="text-base font-bold font-mono text-white">Ready to Run Financial Analysis</h3>
                  <p className="text-xs text-slate-300 mt-1 font-sans">
                    Evaluating <strong className="text-cyan-300">{property?.propertyTitle}</strong> against a monthly net income of{' '}
                    <strong className="text-rf-teal">{formatInr(userProfile.monthlyIncome)}/mo</strong>.
                  </p>
                </div>
                <button
                  type="button"
                  onClick={() => loadAllAdvisoryData(property, userProfile)}
                  className="px-6 py-2.5 rounded-xl bg-purple-500 hover:bg-purple-400 text-slate-950 font-bold font-mono text-xs flex items-center gap-2 transition shadow-lg shadow-purple-500/20"
                >
                  <Sparkles className="w-4 h-4" />
                  <span>Generate AI Diagnosis & Stress Simulation</span>
                </button>
              </div>
            ) : null}
          </div>

          {/* Tab 2: Housing Stress Testing Dashboard (kept mounted + lifted custom shock state) */}
          <div className={activeTab === 'stress' ? 'block' : 'hidden'} hidden={activeTab !== 'stress'}>
            {isLoadingStress && !stressTest ? (
              <div className="p-16 text-center rounded-2xl bg-rf-bg-secondary/30 border border-slate-800 space-y-3">
                <div className="w-8 h-8 border-2 border-rose-500 border-t-transparent rounded-full animate-spin mx-auto" />
                <div className="text-sm font-mono text-slate-300">Simulating Multi-Vector Financial Shocks...</div>
                <p className="text-xs text-slate-400 max-w-sm mx-auto font-sans">
                  Executing -15% income shock, +10% rent escalation, +20% utility inflation, and compound crisis models.
                </p>
              </div>
            ) : stressTest ? (
              <HousingStressTestDashboard
                data={stressTest}
                onRerunStressTest={(params) => handleRerunCustomStress(params)}
                isLoading={isLoadingStress}
                selectedScenarioId={selectedStressScenarioId}
                onSelectScenarioId={setSelectedStressScenarioId}
                showCustomControls={showCustomStressControls}
                onToggleCustomControls={() => setShowCustomStressControls((prev) => !prev)}
                customParams={customStressParams}
                onCustomParamsChange={setCustomStressParams}
              />
            ) : !stressError ? (
              <div className="rounded-2xl bg-rf-bg-secondary/50 border border-slate-800 p-8 text-center flex flex-col items-center justify-center space-y-4">
                <div className="w-12 h-12 rounded-xl bg-rose-950/40 border border-rose-700/40 flex items-center justify-center">
                  <Activity className="w-6 h-6 text-rose-400" />
                </div>
                <div className="max-w-md">
                  <h3 className="text-base font-bold font-mono text-white">Ready to Simulate Stress Shocks</h3>
                  <p className="text-xs text-slate-300 mt-1 font-sans">
                    Run deterministic 4-vector financial stress scenarios for <strong className="text-cyan-300">{property?.propertyTitle}</strong>.
                  </p>
                </div>
                <button
                  type="button"
                  onClick={() =>
                    diagnosis
                      ? handleRerunCustomStress(lastSubmittedStressParamsRef.current ?? undefined)
                      : loadAllAdvisoryData(property, userProfile)
                  }
                  className="px-6 py-2.5 rounded-xl bg-rf-teal hover:bg-rf-teal-bright text-slate-950 font-bold font-mono text-xs flex items-center gap-2 transition"
                >
                  <Activity className="w-4 h-4" />
                  <span>{diagnosis ? 'Run Stress Simulation' : 'Generate AI Diagnosis & Stress Simulation'}</span>
                </button>
              </div>
            ) : null}
          </div>

          {/* Tab 3: Interactive Q&A (kept mounted while ready to preserve Q&A history and drafts across tab switches) */}
          <div className={activeTab === 'qna' ? 'block' : 'hidden'} hidden={activeTab !== 'qna'}>
            <AiAdvisorQna
              property={property}
              userProfile={userProfile}
              history={qnaHistory}
              contextFingerprint={qnaContextFingerprint}
              onHistoryChange={(nextHistory, fp) =>
                setSession((prev) => ({
                  ...prev,
                  qnaHistory: nextHistory,
                  qnaContextFingerprint: fp,
                }))
              }
              question={qnaDraft}
              onQuestionChange={(nextQuestion) =>
                setSession((prev) => ({ ...prev, qnaDraft: nextQuestion }))
              }
            />
          </div>
        </>
      )}
    </div>
  );
};
