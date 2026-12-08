import React, { useState, useEffect, useRef } from 'react';
import {
  PropertyFinancialProfile,
  UserFinancialContext,
  SingleAffordabilityResponse,
  MultiPropertyComparisonResponse,
} from '../types/finance';
import {
  financeService,
  DEFAULT_DEMO_USER_CONTEXT,
} from '../services/financeService';
import { formatInr } from '../utils/formatters';
import { createDebouncedTask, createRequestGuard, isAbortError } from '../utils/requestLifecycle';
import {
  findInvalidOptionalUserField,
  isPositiveFinite,
  shouldScheduleSingleDebounce,
  validateComparisonInputs,
  validateSingleAffordabilityInputs,
} from '../utils/affordabilityState';
import {
  createInitialAffordabilitySession,
  type AffordabilitySessionState,
} from '../utils/financialSync';
import { useUnmountCleanup } from '../hooks/useUnmountCleanup';
import { NavTab } from '../components/layout/Navbar';
import { RentalListing } from '../types/rental';
import {
  Scale,
  ShieldCheck,
  ShieldAlert,
  AlertTriangle,
  CheckCircle2,
  Building2,
  Wallet,
  ArrowRight,
  TrendingUp,
  Percent,
  RefreshCw,
  Plus,
  Trash2,
  Sparkles,
  Sliders,
  Award,
} from 'lucide-react';

interface RentalAffordabilityPageProps {
  onNavigateTab: (tab: NavTab) => void;
  pipedListing?: RentalListing | null;
  onClearPipedListing?: () => void;
  userProfile?: UserFinancialContext;
  onUserProfileChange?: (nextUser: UserFinancialContext) => void;
  sessionState?: AffordabilitySessionState;
  onSessionStateChange?: React.Dispatch<React.SetStateAction<AffordabilitySessionState>>;
}

const EMPTY_USER_PROFILE: UserFinancialContext = {
  monthlyIncome: 0,
  nonHousingLivingExpenses: undefined,
  monthlySavingsTarget: undefined,
  currentSavings: undefined,
  customHousingRatioPercentage: 30,
};

const EMPTY_SINGLE_PROPERTY: PropertyFinancialProfile = {
  propertyId: 'prop-custom',
  propertyTitle: '',
  locality: '',
  monthlyRent: 0,
  maintenanceCharges: undefined,
  utilityExpenses: undefined,
  commuteExpenses: undefined,
  otherHousingExpenses: undefined,
  securityDeposit: undefined,
  brokerageFee: undefined,
  movingAndSetupCosts: undefined,
};

const DEMO_SINGLE_PROPERTY: PropertyFinancialProfile = {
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

const DEMO_COMPARISON_PROPERTIES: PropertyFinancialProfile[] = [
  {
    propertyId: 'comp-1',
    propertyTitle: '2 BHK Whitefield Gated Society',
    locality: 'Whitefield',
    monthlyRent: 26000,
    maintenanceCharges: 3000,
    utilityExpenses: 2000,
    commuteExpenses: 1500,
    otherHousingExpenses: 0,
    securityDeposit: 78000,
    brokerageFee: 0,
    movingAndSetupCosts: 5000,
  },
  {
    propertyId: 'comp-2',
    propertyTitle: '2 BHK Marathahalli Near Tech Park',
    locality: 'Marathahalli',
    monthlyRent: 31000,
    maintenanceCharges: 3500,
    utilityExpenses: 2500,
    commuteExpenses: 800,
    otherHousingExpenses: 0,
    securityDeposit: 93000,
    brokerageFee: 15000,
    movingAndSetupCosts: 5000,
  },
  {
    propertyId: 'comp-3',
    propertyTitle: '3 BHK Indiranagar Premium',
    locality: 'Indiranagar',
    monthlyRent: 48000,
    maintenanceCharges: 5000,
    utilityExpenses: 3500,
    commuteExpenses: 2500,
    otherHousingExpenses: 0,
    securityDeposit: 150000,
    brokerageFee: 48000,
    movingAndSetupCosts: 10000,
  },
];

export const RentalAffordabilityPage: React.FC<RentalAffordabilityPageProps> = (props) => {
  const [comparisonProperties] = useState<PropertyFinancialProfile[]>([]);
  return (
    <RentalAffordabilityPageContent
      {...props}
      initialComparisonProperties={comparisonProperties}
    />
  );
};

const RentalAffordabilityPageContent: React.FC<
  RentalAffordabilityPageProps & { initialComparisonProperties: PropertyFinancialProfile[] }
> = ({
  onNavigateTab,
  pipedListing,
  onClearPipedListing,
  userProfile: controlledUserProfile,
  onUserProfileChange,
  sessionState: controlledSession,
  onSessionStateChange,
  initialComparisonProperties,
}) => {
  const [localUserProfile, setLocalUserProfile] = useState<UserFinancialContext>({ ...EMPTY_USER_PROFILE });
  const [localSession, setLocalSession] = useState<AffordabilitySessionState>(() => ({
    ...createInitialAffordabilitySession(),
    comparisonProperties: initialComparisonProperties,
  }));
  const [showProfileDrawer, setShowProfileDrawer] = useState<boolean>(false);

  const userProfile = controlledUserProfile ?? localUserProfile;
  const setUserProfile = (nextUser: UserFinancialContext) => {
    if (onUserProfileChange) {
      onUserProfileChange(nextUser);
    } else {
      setLocalUserProfile(nextUser);
    }
  };

  const session = controlledSession ?? localSession;
  const setSession = onSessionStateChange ?? setLocalSession;

  const {
    activeMode,
    singleProperty,
    singleResult,
    singleError,
    comparisonProperties,
    comparisonResult,
    comparisonError,
  } = session;

  const setSessionField = <K extends keyof AffordabilitySessionState>(
    key: K,
    nextOrUpdater:
      | AffordabilitySessionState[K]
      | ((prev: AffordabilitySessionState[K]) => AffordabilitySessionState[K])
  ) => {
    setSession((prev) => ({
      ...prev,
      [key]:
        typeof nextOrUpdater === 'function'
          ? (
              nextOrUpdater as (
                p: AffordabilitySessionState[K]
              ) => AffordabilitySessionState[K]
            )(prev[key])
          : nextOrUpdater,
    }));
  };

  const setActiveMode = (mode: 'single' | 'compare') => setSessionField('activeMode', mode);
  const setSingleProperty = (
    next: PropertyFinancialProfile | ((prev: PropertyFinancialProfile) => PropertyFinancialProfile)
  ) => setSessionField('singleProperty', next);
  const setSingleResult = (next: SingleAffordabilityResponse | null) =>
    setSessionField('singleResult', next);
  const setSingleError = (next: string | null) => setSessionField('singleError', next);
  const setComparisonProperties = (
    next:
      | PropertyFinancialProfile[]
      | ((prev: PropertyFinancialProfile[]) => PropertyFinancialProfile[])
  ) => setSessionField('comparisonProperties', next);
  const setComparisonResult = (next: MultiPropertyComparisonResponse | null) =>
    setSessionField('comparisonResult', next);
  const setComparisonError = (next: string | null) =>
    setSessionField('comparisonError', next);

  // Loading flags remain component-local so unmount cancellation never leaves a stuck spinner
  const [isEvaluatingSingle, setIsEvaluatingSingle] = useState<boolean>(false);
  const [isEvaluatingComparison, setIsEvaluatingComparison] = useState<boolean>(false);

  const singleGuardRef = useRef(createRequestGuard());
  const comparisonGuardRef = useRef(createRequestGuard());
  const autoRecalculateSingleRef = useRef<boolean>(false);
  const singleEvaluateDebounceRef = useRef(
    createDebouncedTask((prop: PropertyFinancialProfile, user: UserFinancialContext) => {
      void handleEvaluateSingle(prop, user);
    }, 300)
  );

  useUnmountCleanup(() => {
    singleEvaluateDebounceRef.current.cancel();
    singleGuardRef.current.cancel();
    comparisonGuardRef.current.cancel();
    autoRecalculateSingleRef.current = false;
  });

  const scheduleDebouncedSingleEvaluation = (
    prop: PropertyFinancialProfile,
    user: UserFinancialContext
  ) => {
    singleEvaluateDebounceRef.current.schedule(prop, user);
  };

  const invalidateComparisonState = (clearError: boolean = true) => {
    comparisonGuardRef.current.cancel();
    setIsEvaluatingComparison(false);
    setComparisonResult(null);
    if (clearError) {
      setComparisonError(null);
    }
  };

  const invalidateSingleState = (
    clearError: boolean = true,
    disableAutoRecalc: boolean = true
  ) => {
    singleEvaluateDebounceRef.current.cancel();
    singleGuardRef.current.cancel();
    setIsEvaluatingSingle(false);
    setSingleResult(null);
    if (clearError) {
      setSingleError(null);
    }
    if (disableAutoRecalc) {
      autoRecalculateSingleRef.current = false;
    }
  };

  const handleSelectMode = (mode: 'single' | 'compare') => {
    if (mode === 'compare' && singleEvaluateDebounceRef.current.isPending()) {
      singleEvaluateDebounceRef.current.cancel();
      autoRecalculateSingleRef.current = false;
    }
    setActiveMode(mode);
  };

  const handleProfileFieldChange = (updated: UserFinancialContext) => {
    setUserProfile(updated);
    invalidateComparisonState();

    if (!isPositiveFinite(updated.monthlyIncome)) {
      invalidateSingleState();
      return;
    }

    const invalidOptionalMsg = findInvalidOptionalUserField(updated);
    if (invalidOptionalMsg) {
      singleEvaluateDebounceRef.current.cancel();
      singleGuardRef.current.cancel();
      setIsEvaluatingSingle(false);
      setSingleResult(null);
      setSingleError(invalidOptionalMsg);
      return;
    }

    if (
      shouldScheduleSingleDebounce({
        activeMode,
        hasSingleEvaluation: singleResult !== null || autoRecalculateSingleRef.current,
        propertyRent: singleProperty.monthlyRent,
        userProfile: updated,
      })
    ) {
      // Clear stale singleResult immediately while preserving autoRecalculateSingleRef for debounce
      invalidateSingleState(true, false);
      scheduleDebouncedSingleEvaluation(singleProperty, updated);
    } else {
      singleEvaluateDebounceRef.current.cancel();
      setSingleError(null);
    }
  };

  const updateSinglePropertyField = <K extends keyof PropertyFinancialProfile>(
    field: K,
    value: PropertyFinancialProfile[K]
  ) => {
    invalidateSingleState();
    setSingleProperty((prev) => ({ ...prev, [field]: value }));
  };

  // If a listing is piped in from rental search cards, populate single property and consume once
  useEffect(() => {
    if (pipedListing) {
      const rent = pipedListing.rentAmount ?? 0;
      const newProp: PropertyFinancialProfile = {
        propertyId: pipedListing.id,
        propertyTitle: pipedListing.title || pipedListing.locality,
        locality: pipedListing.locality,
        monthlyRent: rent,
        maintenanceCharges: undefined,
        utilityExpenses: undefined,
        commuteExpenses: undefined,
        otherHousingExpenses: undefined,
        securityDeposit: pipedListing.depositAmount || undefined,
        brokerageFee: undefined,
        movingAndSetupCosts: undefined,
      };
      setSingleProperty(newProp);
      setActiveMode('single');
      if (isPositiveFinite(userProfile.monthlyIncome) && isPositiveFinite(rent)) {
        void handleEvaluateSingle(newProp, userProfile);
      } else {
        invalidateSingleState();
      }
      onClearPipedListing?.();
    }
  }, [pipedListing]);

  // Demo Profile & Property actions
  const handleLoadDemoProfile = () => {
    setUserProfile({ ...DEFAULT_DEMO_USER_CONTEXT });
    invalidateComparisonState();
    if (activeMode === 'single' && isPositiveFinite(singleProperty.monthlyRent)) {
      handleEvaluateSingle(singleProperty, DEFAULT_DEMO_USER_CONTEXT);
    } else {
      invalidateSingleState();
    }
  };

  const handleLoadDemoSingle = () => {
    setSingleProperty({ ...DEMO_SINGLE_PROPERTY });
    const userToUse = isPositiveFinite(userProfile.monthlyIncome)
      ? userProfile
      : DEFAULT_DEMO_USER_CONTEXT;
    if (!isPositiveFinite(userProfile.monthlyIncome)) {
      setUserProfile({ ...DEFAULT_DEMO_USER_CONTEXT });
      invalidateComparisonState();
    }
    handleEvaluateSingle(DEMO_SINGLE_PROPERTY, userToUse);
  };

  const handleResetSingle = () => {
    invalidateSingleState();
    setSingleProperty({ ...EMPTY_SINGLE_PROPERTY });
    if (onClearPipedListing) onClearPipedListing();
  };

  const handleLoadDemoComparison = async () => {
    setComparisonProperties([...DEMO_COMPARISON_PROPERTIES]);
    const userToUse = isPositiveFinite(userProfile.monthlyIncome)
      ? userProfile
      : DEFAULT_DEMO_USER_CONTEXT;
    if (!isPositiveFinite(userProfile.monthlyIncome)) {
      setUserProfile({ ...DEFAULT_DEMO_USER_CONTEXT });
      invalidateSingleState();
    }
    const { seq, signal } = comparisonGuardRef.current.begin();
    setIsEvaluatingComparison(true);
    setComparisonResult(null);
    setComparisonError(null);
    try {
      const data = await financeService.comparePropertiesAffordability(
        {
          properties: DEMO_COMPARISON_PROPERTIES,
          userProfile: userToUse,
        },
        { signal }
      );
      if (signal.aborted || !comparisonGuardRef.current.isCurrent(seq)) {
        return;
      }
      setComparisonResult(data);
    } catch (err: any) {
      if (isAbortError(err) || !comparisonGuardRef.current.isCurrent(seq)) {
        return;
      }
      setComparisonError(err?.message || 'Failed to compare sample properties.');
    } finally {
      if (comparisonGuardRef.current.isCurrent(seq)) {
        setIsEvaluatingComparison(false);
      }
    }
  };

  const handleEvaluateSingle = async (
    propToUse?: PropertyFinancialProfile,
    userToUse?: UserFinancialContext
  ) => {
    singleEvaluateDebounceRef.current.cancel();
    const prop = propToUse || singleProperty;
    const user = userToUse || userProfile;

    const validation = validateSingleAffordabilityInputs(prop, user);
    if (!validation.valid) {
      invalidateSingleState(false);
      setSingleError(validation.message);
      if (validation.reason === 'missing-income') {
        setShowProfileDrawer(true);
      }
      return;
    }

    const { seq, signal } = singleGuardRef.current.begin();
    setIsEvaluatingSingle(true);
    setSingleResult(null);
    setSingleError(null);

    try {
      const data = await financeService.evaluateAffordability(
        {
          property: prop,
          userProfile: user,
        },
        { signal }
      );
      if (signal.aborted || !singleGuardRef.current.isCurrent(seq)) {
        return;
      }
      autoRecalculateSingleRef.current = true;
      setSingleResult(data);
    } catch (err: any) {
      if (isAbortError(err) || !singleGuardRef.current.isCurrent(seq)) {
        return;
      }
      autoRecalculateSingleRef.current = false;
      setSingleResult(null);
      setSingleError(err?.message || 'Failed to evaluate property affordability.');
    } finally {
      if (singleGuardRef.current.isCurrent(seq)) {
        setIsEvaluatingSingle(false);
      }
    }
  };

  const handleRunComparison = async () => {
    const validation = validateComparisonInputs(comparisonProperties, userProfile);
    if (!validation.valid) {
      invalidateComparisonState(false);
      setComparisonError(validation.message);
      if (validation.reason === 'missing-income') {
        setShowProfileDrawer(true);
      }
      return;
    }

    const { seq, signal } = comparisonGuardRef.current.begin();
    setIsEvaluatingComparison(true);
    setComparisonResult(null);
    setComparisonError(null);

    try {
      const data = await financeService.comparePropertiesAffordability(
        {
          properties: comparisonProperties,
          userProfile,
        },
        { signal }
      );
      if (signal.aborted || !comparisonGuardRef.current.isCurrent(seq)) {
        return;
      }
      setComparisonResult(data);
    } catch (err: any) {
      if (isAbortError(err) || !comparisonGuardRef.current.isCurrent(seq)) {
        return;
      }
      setComparisonResult(null);
      setComparisonError(err?.message || 'Failed to compare properties.');
    } finally {
      if (comparisonGuardRef.current.isCurrent(seq)) {
        setIsEvaluatingComparison(false);
      }
    }
  };

  const handleAddComparisonProperty = () => {
    if (comparisonProperties.length >= 4) return;
    invalidateComparisonState();
    const newIdx = comparisonProperties.length + 1;
    setComparisonProperties((prev) => [
      ...prev,
      {
        propertyId: `prop-custom-${Date.now()}`,
        propertyTitle: `Property ${newIdx}`,
        locality: '',
        monthlyRent: 0,
        maintenanceCharges: 0,
        utilityExpenses: 0,
        commuteExpenses: 0,
        otherHousingExpenses: 0,
        securityDeposit: 0,
        brokerageFee: 0,
        movingAndSetupCosts: 0,
      },
    ]);
  };

  const handleRemoveComparisonProperty = (index: number) => {
    invalidateComparisonState();
    setComparisonProperties((prev) => prev.filter((_, i) => i !== index));
  };

  const handleComparisonPropertyChange = (
    index: number,
    field: keyof PropertyFinancialProfile,
    value: any
  ) => {
    invalidateComparisonState();
    setComparisonProperties((prev) => {
      const updated = [...prev];
      updated[index] = {
        ...updated[index],
        [field]: value,
      };
      return updated;
    });
  };

  const getVerdictStyle = (verdict: string) => {
    switch (verdict) {
      case 'RECOMMENDED':
        return {
          bg: 'bg-emerald-950/60 border-emerald-500/40 text-emerald-300',
          badge: 'bg-emerald-500/20 text-emerald-300 border-emerald-500/30',
          icon: ShieldCheck,
        };
      case 'PROCEED_WITH_CAUTION':
        return {
          bg: 'bg-amber-950/60 border-amber-500/40 text-amber-300',
          badge: 'bg-amber-500/20 text-amber-300 border-amber-500/30',
          icon: AlertTriangle,
        };
      case 'HIGH_RISK':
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
      {/* Header */}
      <div className="mb-6">
        <div className="flex items-center gap-2 mb-2">
          <span className="px-2.5 py-0.5 rounded-full text-xs font-semibold uppercase tracking-wider bg-teal-500/10 text-teal-400 border border-teal-500/20">
            Module 2: Property Financial Intelligence
          </span>
          <span className="text-xs text-slate-400">Two-Dimensional Affordability Engine</span>
        </div>
        <h1 className="text-2xl sm:text-3xl font-bold text-white tracking-tight flex items-center gap-3">
          <Scale className="w-8 h-8 text-teal-400" />
          Rental Affordability Analyzer & Property Comparison
        </h1>
        <p className="text-sm text-slate-300 max-w-3xl mt-2 leading-relaxed">
          Evaluate whether a lease fits your real cash flow. We distinguish{' '}
          <strong className="text-teal-300">recurring monthly housing expenses</strong> from{' '}
          <strong className="text-amber-300">one-time move-in capital drain</strong> against your liquid savings.
        </p>
      </div>

      {/* User Financial Context Summary Bar */}
      <div className="mb-6 rounded-2xl bg-slate-900/90 border border-slate-800 p-4 shadow-xl flex flex-col md:flex-row md:items-center justify-between gap-4">
        <div className="flex flex-wrap items-center gap-4 text-xs font-mono">
          <div className="flex items-center gap-2">
            <Wallet className="w-4 h-4 text-teal-400 shrink-0" />
            <span className="text-slate-400">Net Income:</span>
            <span className="font-bold text-white">
              {userProfile.monthlyIncome > 0 ? `${formatInr(userProfile.monthlyIncome)}/mo` : 'Not configured'}
            </span>
          </div>
          <div className="hidden sm:block text-slate-700">|</div>
          <div>
            <span className="text-slate-400">Living Overhead:</span>{' '}
            <span className="font-bold text-slate-200">
              {(userProfile.nonHousingLivingExpenses ?? 0) > 0 ? `${formatInr(userProfile.nonHousingLivingExpenses!)}/mo` : '₹0/mo'}
            </span>
          </div>
          <div className="hidden sm:block text-slate-700">|</div>
          <div>
            <span className="text-slate-400">Liquid Savings:</span>{' '}
            <span className="font-bold text-amber-300">
              {(userProfile.currentSavings ?? 0) > 0 ? formatInr(userProfile.currentSavings!) : 'Not specified'}
            </span>
          </div>
          <div className="hidden sm:block text-slate-700">|</div>
          <div>
            <span className="text-slate-400">Monthly Savings Target:</span>{' '}
            <span className="font-bold text-emerald-300">
              {(userProfile.monthlySavingsTarget ?? 0) > 0 ? `${formatInr(userProfile.monthlySavingsTarget!)}/mo` : 'Not specified'}
            </span>
          </div>
        </div>

        <div className="flex flex-wrap items-center gap-2 shrink-0">
          <button
            type="button"
            onClick={handleLoadDemoProfile}
            className="text-xs px-2.5 py-1.5 rounded-lg bg-slate-800 hover:bg-slate-700 text-slate-300 border border-slate-700 transition flex items-center gap-1 font-medium"
            title="Load demonstration user profile"
          >
            <Sparkles className="w-3.5 h-3.5 text-teal-400" />
            Sample Profile
          </button>
          <button
            type="button"
            onClick={() => setShowProfileDrawer(!showProfileDrawer)}
            className="text-xs px-3 py-1.5 rounded-lg bg-slate-800 hover:bg-slate-700 text-teal-300 border border-slate-700 transition flex items-center gap-1.5"
          >
            <Sliders className="w-3.5 h-3.5" />
            {showProfileDrawer ? 'Hide Profile Editor' : 'Edit Financial Profile'}
          </button>
          <button
            type="button"
            onClick={() => onNavigateTab('budget')}
            className="text-xs px-3 py-1.5 rounded-lg bg-teal-500/10 hover:bg-teal-500/20 text-teal-400 border border-teal-500/30 transition flex items-center gap-1"
          >
            Full Budget Planner <ArrowRight className="w-3 h-3" />
          </button>
        </div>
      </div>

      {/* Expandable Profile Editor */}
      {showProfileDrawer && (
        <div className="mb-6 rounded-2xl bg-slate-950 border border-teal-500/30 p-5 animate-in fade-in slide-in-from-top-2 duration-150">
          <h3 className="text-xs font-bold uppercase tracking-wider text-teal-400 mb-3 flex items-center gap-2">
            <Sliders className="w-3.5 h-3.5" /> Quick Financial Profile Adjustment
          </h3>
          <div className="grid grid-cols-1 sm:grid-cols-4 gap-3 text-xs">
            <div>
              <label className="text-slate-400 block mb-1">Monthly Income (₹)</label>
              <input
                type="number"
                min="0"
                step="any"
                value={userProfile.monthlyIncome || ''}
                placeholder="e.g. 95000"
                onChange={(e) => {
                  const val = e.target.value === '' ? 0 : Number(e.target.value);
                  handleProfileFieldChange({ ...userProfile, monthlyIncome: val });
                }}
                className="w-full px-3 py-1.5 rounded-lg bg-slate-900 border border-slate-700 text-white font-mono"
              />
            </div>
            <div>
              <label className="text-slate-400 block mb-1">Living Expenses (₹)</label>
              <input
                type="number"
                min="0"
                step="any"
                value={userProfile.nonHousingLivingExpenses ?? ''}
                placeholder="e.g. 40000"
                onChange={(e) => {
                  const val = e.target.value === '' ? undefined : Number(e.target.value);
                  handleProfileFieldChange({ ...userProfile, nonHousingLivingExpenses: val });
                }}
                className="w-full px-3 py-1.5 rounded-lg bg-slate-900 border border-slate-700 text-white font-mono"
              />
            </div>
            <div>
              <label className="text-slate-400 block mb-1">Liquid Savings (₹)</label>
              <input
                type="number"
                min="0"
                step="any"
                value={userProfile.currentSavings ?? ''}
                placeholder="e.g. 200000"
                onChange={(e) => {
                  const val = e.target.value === '' ? undefined : Number(e.target.value);
                  handleProfileFieldChange({ ...userProfile, currentSavings: val });
                }}
                className="w-full px-3 py-1.5 rounded-lg bg-slate-900 border border-slate-700 text-white font-mono"
              />
            </div>
            <div>
              <label className="text-slate-400 block mb-1">Monthly Savings Goal (₹)</label>
              <input
                type="number"
                min="0"
                step="any"
                value={userProfile.monthlySavingsTarget ?? ''}
                placeholder="e.g. 25000"
                onChange={(e) => {
                  const val = e.target.value === '' ? undefined : Number(e.target.value);
                  handleProfileFieldChange({ ...userProfile, monthlySavingsTarget: val });
                }}
                className="w-full px-3 py-1.5 rounded-lg bg-slate-900 border border-slate-700 text-white font-mono"
              />
            </div>
          </div>
        </div>
      )}

      {/* Mode Switcher */}
      <div className="flex border-b border-slate-800 mb-8">
        <button
          type="button"
          onClick={() => handleSelectMode('single')}
          className={`pb-3 px-5 text-sm font-bold border-b-2 transition flex items-center gap-2 ${
            activeMode === 'single'
              ? 'border-teal-400 text-teal-300'
              : 'border-transparent text-slate-400 hover:text-slate-200'
          }`}
        >
          <Building2 className="w-4 h-4" />
          Single Property Evaluation
          {pipedListing && (
            <span className="text-[10px] bg-teal-500/20 text-teal-300 px-2 py-0.5 rounded-full font-normal">
              Active Listing
            </span>
          )}
        </button>

        <button
          type="button"
          onClick={() => handleSelectMode('compare')}
          className={`pb-3 px-5 text-sm font-bold border-b-2 transition flex items-center gap-2 ${
            activeMode === 'compare'
              ? 'border-teal-400 text-teal-300'
              : 'border-transparent text-slate-400 hover:text-slate-200'
          }`}
        >
          <Scale className="w-4 h-4" />
          Multi-Property Comparison ({comparisonProperties.length})
        </button>
      </div>

      {/* =========================================================================
          MODE 1: SINGLE PROPERTY AFFORDABILITY
         ========================================================================= */}
      {activeMode === 'single' && (
        <div className="grid grid-cols-1 lg:grid-cols-12 gap-8">
          {/* Left Form: Property Cost Inputs (5 Cols) */}
          <div className="lg:col-span-5 space-y-5">
            <form
              onSubmit={(e) => {
                e.preventDefault();
                handleEvaluateSingle();
              }}
              className="rounded-2xl bg-slate-900/90 border border-slate-800 p-6 shadow-xl space-y-4"
            >
              <div className="flex items-center justify-between border-b border-slate-800 pb-3">
                <h2 className="text-sm font-bold uppercase tracking-wider text-slate-200 flex items-center gap-2">
                  <Building2 className="w-4 h-4 text-teal-400" />
                  Property Cost Profile
                </h2>
                <div className="flex items-center gap-2">
                  <button
                    type="button"
                    onClick={handleLoadDemoSingle}
                    className="text-xs text-teal-400 hover:text-teal-300 flex items-center gap-1 font-medium"
                    title="Load verified sample property"
                  >
                    <Sparkles className="w-3 h-3 text-teal-400" />
                    Load Sample Property
                  </button>
                  {(singleProperty.monthlyRent > 0 || singleProperty.propertyTitle) && (
                    <button
                      type="button"
                      onClick={handleResetSingle}
                      className="text-xs text-slate-400 hover:text-rose-300"
                    >
                      Clear
                    </button>
                  )}
                  {pipedListing && onClearPipedListing && (
                    <button
                      type="button"
                      onClick={onClearPipedListing}
                      className="text-xs text-slate-400 hover:text-rose-300"
                    >
                      Clear Piped Listing
                    </button>
                  )}
                </div>
              </div>

              <div>
                <label className="block text-xs font-semibold text-slate-300 mb-1">
                  Property Title / Identifier
                </label>
                <input
                  type="text"
                  value={singleProperty.propertyTitle || ''}
                  onChange={(e) => updateSinglePropertyField('propertyTitle', e.target.value)}
                  className="w-full px-3 py-2 rounded-xl bg-slate-950 border border-slate-700 text-white text-xs focus:border-teal-400 focus:outline-none"
                  placeholder="e.g. 2 BHK Brigade Meadows"
                />
              </div>

              {/* Monthly Costs */}
              <div className="border-t border-slate-800/80 pt-3 space-y-3">
                <h3 className="text-xs font-bold text-teal-400 uppercase tracking-wider">
                  Recurring Monthly Outflow
                </h3>

                <div className="grid grid-cols-2 gap-3">
                  <div>
                    <label className="block text-xs text-slate-300 mb-1">
                      Monthly Rent (₹) <span className="text-rose-400">*</span>
                    </label>
                    <input
                      type="number"
                      min="1"
                      step="any"
                      required
                      value={singleProperty.monthlyRent || ''}
                      onChange={(e) =>
                        updateSinglePropertyField(
                          'monthlyRent',
                          e.target.value === '' ? 0 : Number(e.target.value)
                        )
                      }
                      className="w-full px-3 py-2 rounded-lg bg-slate-950 border border-slate-700 text-white text-xs font-mono font-bold focus:border-teal-400 focus:outline-none"
                      placeholder="e.g. 28000"
                    />
                  </div>

                  <div>
                    <label className="block text-xs text-slate-300 mb-1">Maintenance Charges (₹)</label>
                    <input
                      type="number"
                      min="0"
                      step="any"
                      value={singleProperty.maintenanceCharges ?? ''}
                      onChange={(e) =>
                        updateSinglePropertyField(
                          'maintenanceCharges',
                          e.target.value === '' ? undefined : Number(e.target.value)
                        )
                      }
                      className="w-full px-3 py-2 rounded-lg bg-slate-950 border border-slate-700 text-white text-xs font-mono focus:border-teal-400 focus:outline-none"
                      placeholder="e.g. 3500"
                    />
                  </div>

                  <div>
                    <label className="block text-xs text-slate-300 mb-1">Utilities (Power/Wi-Fi) (₹)</label>
                    <input
                      type="number"
                      min="0"
                      step="any"
                      value={singleProperty.utilityExpenses ?? ''}
                      onChange={(e) =>
                        updateSinglePropertyField(
                          'utilityExpenses',
                          e.target.value === '' ? undefined : Number(e.target.value)
                        )
                      }
                      className="w-full px-3 py-2 rounded-lg bg-slate-950 border border-slate-700 text-white text-xs font-mono focus:border-teal-400 focus:outline-none"
                      placeholder="e.g. 2500"
                    />
                  </div>

                  <div>
                    <label className="block text-xs text-slate-300 mb-1">Commute to Work (₹)</label>
                    <input
                      type="number"
                      min="0"
                      step="any"
                      value={singleProperty.commuteExpenses ?? ''}
                      onChange={(e) =>
                        updateSinglePropertyField(
                          'commuteExpenses',
                          e.target.value === '' ? undefined : Number(e.target.value)
                        )
                      }
                      className="w-full px-3 py-2 rounded-lg bg-slate-950 border border-slate-700 text-white text-xs font-mono focus:border-teal-400 focus:outline-none"
                      placeholder="e.g. 1500"
                    />
                  </div>
                </div>
              </div>

              {/* Upfront Costs */}
              <div className="border-t border-slate-800/80 pt-3 space-y-3">
                <h3 className="text-xs font-bold text-amber-400 uppercase tracking-wider">
                  Upfront Move-In Capital Requirements
                </h3>

                <div className="grid grid-cols-2 gap-3">
                  <div>
                    <label className="block text-xs text-slate-300 mb-1">
                      Security Deposit (₹)
                      <span className="ml-1 text-[10px] text-slate-400 font-normal">(Defaults to 3× rent estimate if blank)</span>
                    </label>
                    <input
                      type="number"
                      min="0"
                      step="any"
                      value={singleProperty.securityDeposit ?? ''}
                      onChange={(e) =>
                        updateSinglePropertyField(
                          'securityDeposit',
                          e.target.value === '' ? undefined : Number(e.target.value)
                        )
                      }
                      className="w-full px-3 py-2 rounded-lg bg-slate-950 border border-slate-700 text-white text-xs font-mono focus:border-teal-400 focus:outline-none"
                      placeholder="e.g. 84000 (or leave blank for 3x estimate)"
                    />
                  </div>

                  <div>
                    <label className="block text-xs text-slate-300 mb-1">Brokerage Fee (₹)</label>
                    <input
                      type="number"
                      min="0"
                      step="any"
                      value={singleProperty.brokerageFee ?? ''}
                      onChange={(e) =>
                        updateSinglePropertyField(
                          'brokerageFee',
                          e.target.value === '' ? undefined : Number(e.target.value)
                        )
                      }
                      className="w-full px-3 py-2 rounded-lg bg-slate-950 border border-slate-700 text-white text-xs font-mono focus:border-teal-400 focus:outline-none"
                      placeholder="e.g. 0"
                    />
                  </div>
                </div>

                <div>
                  <label className="block text-xs text-slate-300 mb-1">Moving & Initial Setup (₹)</label>
                  <input
                    type="number"
                    min="0"
                    step="any"
                    value={singleProperty.movingAndSetupCosts ?? ''}
                    onChange={(e) =>
                      updateSinglePropertyField(
                        'movingAndSetupCosts',
                        e.target.value === '' ? undefined : Number(e.target.value)
                      )
                    }
                    className="w-full px-3 py-2 rounded-lg bg-slate-950 border border-slate-700 text-white text-xs font-mono focus:border-teal-400 focus:outline-none"
                    placeholder="e.g. 5000"
                  />
                </div>
              </div>

              {singleError && (
                <div className="rounded-xl bg-rose-950/60 border border-rose-500/40 p-3 text-xs text-rose-300">
                  {singleError}
                </div>
              )}

              <button
                type="submit"
                disabled={isEvaluatingSingle}
                className="w-full py-3 rounded-xl bg-teal-500 hover:bg-teal-400 text-slate-950 font-bold text-xs tracking-wide transition shadow-lg shadow-teal-500/20 flex items-center justify-center gap-2"
              >
                {isEvaluatingSingle ? (
                  <>
                    <RefreshCw className="w-4 h-4 animate-spin" /> Evaluating Affordability...
                  </>
                ) : (
                  <>
                    <TrendingUp className="w-4 h-4" /> Evaluate Lease Affordability
                  </>
                )}
              </button>
            </form>
          </div>

          {/* Right Results: Two-Dimensional Breakdown (7 Cols) */}
          <div className="lg:col-span-7 space-y-6">
            {singleResult ? (
              <>
                {/* Overall Synthesized Diagnosis */}
                {(() => {
                  const style = getVerdictStyle(singleResult.overallVerdict);
                  const Icon = style.icon;
                  return (
                    <div className={`rounded-2xl border p-5 sm:p-6 ${style.bg} shadow-xl`}>
                      <div className="flex items-center justify-between gap-3 mb-2">
                        <div className="flex items-center gap-2.5">
                          <Icon className="w-6 h-6 shrink-0" />
                          <div>
                            <span className="text-[10px] uppercase tracking-wider font-semibold opacity-80">
                              Financial Verdict
                            </span>
                            <h3 className="text-lg font-bold">
                              {singleResult.overallVerdict.replace(/_/g, ' ')}
                            </h3>
                          </div>
                        </div>
                        <span className={`px-3 py-1 rounded-full text-xs font-bold border ${style.badge}`}>
                          {singleResult.housingCostRatio}% Housing Burden
                        </span>
                      </div>
                      <p className="text-xs sm:text-sm mt-2 opacity-95 leading-relaxed">
                        {singleResult.verdictSummary}
                      </p>
                    </div>
                  );
                })()}

                {/* Dimension 1: Monthly Cash Flow */}
                <div className="rounded-2xl bg-slate-900/90 border border-slate-800 p-5 sm:p-6 shadow-xl space-y-4">
                  <div className="flex items-center justify-between border-b border-slate-800 pb-3">
                    <h3 className="text-xs font-bold uppercase tracking-wider text-teal-400 flex items-center gap-2">
                      <Percent className="w-4 h-4" /> Dimension 1: Monthly Cash Flow & Overhead
                    </h3>
                    <span className="text-xs font-mono font-bold text-teal-300 bg-teal-500/10 px-2 py-0.5 rounded border border-teal-500/20">
                      Status: {singleResult.monthlyAffordabilityStatus}
                    </span>
                  </div>

                  <div className="grid grid-cols-2 sm:grid-cols-4 gap-3">
                    <div className="rounded-xl bg-slate-950 p-3.5 border border-slate-800">
                      <span className="text-[10px] uppercase text-slate-400 block mb-0.5">
                        Total Housing Outflow
                      </span>
                      <div className="text-base sm:text-lg font-bold font-mono text-teal-300">
                        {formatInr(singleResult.totalMonthlyHousingOutflow)}
                      </div>
                      <span className="text-[10px] text-slate-400 font-mono">Rent + Maint + Utilities</span>
                    </div>

                    <div className="rounded-xl bg-slate-950 p-3.5 border border-slate-800">
                      <span className="text-[10px] uppercase text-slate-400 block mb-0.5">
                        Total Monthly Outflow
                      </span>
                      <div className="text-base sm:text-lg font-bold font-mono text-slate-200">
                        {formatInr(singleResult.totalMonthlyExpenses)}
                      </div>
                      <span className="text-[10px] text-slate-400 font-mono">
                        {singleResult.totalExpenseRatio}% of income
                      </span>
                    </div>

                    <div className="rounded-xl bg-slate-950 p-3.5 border border-slate-800">
                      <span className="text-[10px] uppercase text-slate-400 block mb-0.5">
                        Remaining Cash Flow
                      </span>
                      <div
                        className={`text-base sm:text-lg font-bold font-mono ${
                          singleResult.remainingDisposableCash >= 0 ? 'text-emerald-300' : 'text-rose-400'
                        }`}
                      >
                        {formatInr(singleResult.remainingDisposableCash)}
                      </div>
                      <span className="text-[10px] text-slate-400 font-mono">After all expenses</span>
                    </div>

                    <div className="rounded-xl bg-slate-950 p-3.5 border border-slate-800">
                      <span className="text-[10px] uppercase text-slate-400 block mb-0.5">
                        Savings Goal Delta
                      </span>
                      <div
                        className={`text-base sm:text-lg font-bold font-mono ${
                          singleResult.monthlySavingsDelta >= 0 ? 'text-emerald-300' : 'text-amber-400'
                        }`}
                      >
                        {singleResult.monthlySavingsDelta >= 0 ? '+' : ''}
                        {formatInr(singleResult.monthlySavingsDelta)}
                      </div>
                      <span className="text-[10px] text-slate-400 font-mono">vs ₹{userProfile.monthlySavingsTarget} goal</span>
                    </div>
                  </div>

                  <p className="text-xs text-slate-300 bg-slate-950/60 p-3 rounded-xl border border-slate-800/80">
                    {singleResult.monthlyStatusSummary}
                  </p>
                </div>

                {/* Dimension 2: Upfront Move-In Capital Drain */}
                <div className="rounded-2xl bg-slate-900/90 border border-slate-800 p-5 sm:p-6 shadow-xl space-y-4">
                  <div className="flex items-center justify-between border-b border-slate-800 pb-3">
                    <h3 className="text-xs font-bold uppercase tracking-wider text-amber-400 flex items-center gap-2">
                      <Wallet className="w-4 h-4" /> Dimension 2: Upfront Move-In Capital Drain
                    </h3>
                    <span className="text-xs font-mono font-bold text-amber-300 bg-amber-500/10 px-2 py-0.5 rounded border border-amber-500/20">
                      Status: {singleResult.moveInAffordabilityStatus.replace(/_/g, ' ')}
                    </span>
                  </div>

                  <div className="grid grid-cols-2 sm:grid-cols-4 gap-3">
                    <div className="rounded-xl bg-slate-950 p-3.5 border border-slate-800">
                      <span className="text-[10px] uppercase text-slate-400 block mb-0.5">
                        Total Move-In Cash
                      </span>
                      <div className="text-base sm:text-lg font-bold font-mono text-amber-300">
                        {formatInr(singleResult.totalMoveInCost)}
                      </div>
                      <span className="text-[10px] text-slate-400 font-mono">
                        {singleProperty.securityDeposit == null
                          ? 'Est. 3x Deposit + 1st Mo + Move'
                          : 'Deposit + 1st Mo + Move'}
                      </span>
                    </div>

                    <div className="rounded-xl bg-slate-950 p-3.5 border border-slate-800">
                      <span className="text-[10px] uppercase text-slate-400 block mb-0.5">
                        Liquid Savings Drain
                      </span>
                      <div className="text-base sm:text-lg font-bold font-mono text-white">
                        {singleResult.moveInDrainPercentage != null ? `${singleResult.moveInDrainPercentage}%` : 'Unavailable'}
                      </div>
                      <span className="text-[10px] text-slate-400 font-mono">
                        {userProfile.currentSavings != null ? `of ${formatInr(userProfile.currentSavings)} savings` : 'savings unspecified'}
                      </span>
                    </div>

                    <div className="rounded-xl bg-slate-950 p-3.5 border border-slate-800">
                      <span className="text-[10px] uppercase text-slate-400 block mb-0.5">
                        Remaining Savings
                      </span>
                      <div
                        className={`text-base sm:text-lg font-bold font-mono ${
                          singleResult.remainingSavingsAfterMoveIn != null
                            ? singleResult.remainingSavingsAfterMoveIn >= 0
                              ? 'text-slate-200'
                              : 'text-rose-400'
                            : 'text-slate-400'
                        }`}
                      >
                        {singleResult.remainingSavingsAfterMoveIn != null
                          ? formatInr(singleResult.remainingSavingsAfterMoveIn)
                          : 'Unavailable'}
                      </div>
                      <span className="text-[10px] text-slate-400 font-mono">Reserve after moving</span>
                    </div>

                    <div className="rounded-xl bg-slate-950 p-3.5 border border-slate-800">
                      <span className="text-[10px] uppercase text-slate-400 block mb-0.5">
                        Emergency Runway
                      </span>
                      <div className="text-base sm:text-lg font-bold font-mono text-teal-300">
                        {singleResult.postMoveInEmergencyRunwayMonths != null
                          ? `${singleResult.postMoveInEmergencyRunwayMonths} mo`
                          : 'Unavailable'}
                      </div>
                      <span className="text-[10px] text-slate-400 font-mono">Expense coverage</span>
                    </div>
                  </div>

                  <p className="text-xs text-slate-300 bg-slate-950/60 p-3 rounded-xl border border-slate-800/80">
                    {singleResult.moveInStatusSummary}
                  </p>

                  {singleProperty.securityDeposit == null && (
                    <p className="text-[11px] text-teal-300/90 bg-teal-950/40 px-3 py-2 rounded-lg border border-teal-800/40 mt-3 flex items-center gap-1.5 font-sans">
                      <Sparkles className="w-3.5 h-3.5 text-teal-400 shrink-0" />
                      <span>Security deposit was estimated at 3× monthly rent standard ({formatInr(singleResult.securityDeposit)}). Enter an exact deposit to refine upfront move-in capital.</span>
                    </p>
                  )}
                </div>

                {/* Specific Insights */}
                {singleResult.actionableInsights && singleResult.actionableInsights.length > 0 && (
                  <div className="rounded-2xl bg-slate-900/90 border border-slate-800 p-5 shadow-xl">
                    <h3 className="text-xs font-bold uppercase tracking-wider text-slate-200 mb-3 flex items-center gap-2">
                      <CheckCircle2 className="w-4 h-4 text-teal-400" />
                      Key Financial Observations
                    </h3>
                    <ul className="space-y-2">
                      {singleResult.actionableInsights.map((insight, idx) => (
                        <li key={idx} className="text-xs text-slate-300 flex items-start gap-2">
                          <span className="w-1.5 h-1.5 rounded-full bg-teal-400 shrink-0 mt-1.5" />
                          <span>{insight}</span>
                        </li>
                      ))}
                    </ul>
                  </div>
                )}

                {/* AI Financial Advisor & Stress Test Bridge */}
                <div className="rounded-2xl bg-gradient-to-r from-purple-950/60 to-slate-900 border border-purple-500/40 p-5 shadow-xl flex flex-col sm:flex-row sm:items-center justify-between gap-4">
                  <div>
                    <div className="inline-flex items-center gap-1.5 px-2.5 py-0.5 rounded-full text-[10px] font-mono bg-purple-900/60 text-purple-200 border border-purple-700/60 mb-1.5">
                      <Sparkles className="w-3 h-3 text-purple-400" />
                      <span>AI Diagnosis & Macro Stress Testing</span>
                    </div>
                    <h4 className="text-sm font-bold text-white">
                      Ready for AI-Powered Lease Negotiation & Shock Simulation?
                    </h4>
                    <p className="text-xs text-slate-300 mt-0.5">
                      Simulate 4 stress scenarios and get Gemini/Rule-Based lease negotiation tactics tailored to this exact property.
                    </p>
                  </div>
                  <button
                    type="button"
                    onClick={() => onNavigateTab('advisor')}
                    className="px-4 py-2.5 rounded-xl bg-purple-500 hover:bg-purple-400 text-slate-950 font-bold text-xs flex items-center gap-2 transition shrink-0 shadow-lg shadow-purple-500/20"
                  >
                    <span>Launch AI Advisor</span>
                    <ArrowRight className="w-4 h-4" />
                  </button>
                </div>
              </>
            ) : (
              <div className="rounded-2xl bg-slate-900/60 border border-slate-800 p-8 sm:p-12 text-center text-slate-400">
                <div className="w-12 h-12 rounded-2xl bg-teal-950/60 border border-teal-800/60 flex items-center justify-center mx-auto mb-3 text-teal-400">
                  <Scale className="w-6 h-6" />
                </div>
                <h3 className="text-base font-semibold text-slate-200">Enter Your Financial Details</h3>
                <p className="text-xs max-w-md mx-auto mt-1.5 text-slate-400 leading-relaxed">
                  Enter your monthly income and property rent to check rental affordability. RentFair evaluates both your recurring monthly cash flow and upfront move-in capital drain.
                </p>
                <div className="mt-5 flex flex-wrap items-center justify-center gap-3">
                  <button
                    type="button"
                    onClick={handleLoadDemoSingle}
                    className="px-4 py-2 rounded-xl bg-slate-800 hover:bg-slate-700 text-teal-300 border border-teal-500/30 text-xs font-semibold flex items-center gap-1.5 transition"
                  >
                    <Sparkles className="w-3.5 h-3.5 text-teal-400" />
                    Load Sample Property & Profile
                  </button>
                </div>
              </div>
            )}
          </div>
        </div>
      )}

      {/* =========================================================================
          MODE 2: MULTI-PROPERTY COMPARISON (UP TO 4 PROPERTIES)
         ========================================================================= */}
      {activeMode === 'compare' && (
        <div className="space-y-6">
          <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3 bg-slate-900/90 border border-slate-800 p-5 rounded-2xl">
            <div>
              <h2 className="text-base font-bold text-white flex items-center gap-2">
                <Scale className="w-5 h-5 text-teal-400" />
                Multi-Property Financial Benchmark
              </h2>
              <p className="text-xs text-slate-300 mt-1">
                {comparisonProperties.length > 0 ? (
                  <>
                    Comparing {comparisonProperties.length} {comparisonProperties.length === 1 ? 'property' : 'properties'} against your{' '}
                    {userProfile.monthlyIncome > 0 ? `₹${userProfile.monthlyIncome.toLocaleString('en-IN')}/mo` : 'configured'} net take-home pay.
                  </>
                ) : (
                  'Add up to 4 properties to compare their monthly housing burden and upfront move-in capital drain.'
                )}
              </p>
            </div>
            <div className="flex flex-wrap items-center gap-2">
              <button
                type="button"
                onClick={handleLoadDemoComparison}
                className="px-3 py-1.5 rounded-lg bg-slate-800 hover:bg-slate-700 text-teal-300 text-xs font-medium border border-teal-500/30 flex items-center gap-1"
                title="Load sample 3-property comparison set"
              >
                <Sparkles className="w-3.5 h-3.5 text-teal-400" /> Sample Properties
              </button>
              {comparisonProperties.length < 4 && (
                <button
                  type="button"
                  onClick={handleAddComparisonProperty}
                  className="px-3 py-1.5 rounded-lg bg-slate-800 hover:bg-slate-700 text-slate-200 text-xs font-semibold border border-slate-700 flex items-center gap-1.5"
                >
                  <Plus className="w-3.5 h-3.5" /> Add Property ({comparisonProperties.length}/4)
                </button>
              )}
              {comparisonProperties.length > 0 && (
                <button
                  type="button"
                  onClick={handleRunComparison}
                  disabled={isEvaluatingComparison}
                  className="px-4 py-2 rounded-xl bg-teal-500 hover:bg-teal-400 text-slate-950 font-bold text-xs flex items-center gap-2 shadow-lg shadow-teal-500/20"
                >
                  {isEvaluatingComparison ? (
                    <>
                      <RefreshCw className="w-3.5 h-3.5 animate-spin" /> Comparing...
                    </>
                  ) : (
                    <>
                      <RefreshCw className="w-3.5 h-3.5" /> Calculate Comparison
                    </>
                  )}
                </button>
              )}
            </div>
          </div>

          {comparisonError && (
            <div className="rounded-xl bg-rose-950/60 border border-rose-500/40 p-3 text-xs text-rose-300">
              {comparisonError}
            </div>
          )}

          {/* Best Choice Highlight Callout */}
          {comparisonResult && (
            <div className="rounded-2xl bg-gradient-to-r from-teal-950/80 via-slate-900 to-slate-900 border border-teal-500/40 p-6 shadow-xl">
              <div className="flex items-center gap-2 text-xs font-bold uppercase tracking-wider text-teal-400 mb-2">
                <Award className="w-4 h-4" /> Top Recommendation
              </div>
              <h3 className="text-lg font-bold text-white mb-2">
                Optimal Financial Choice: {comparisonResult.bestChoicePropertyTitle}
              </h3>
              <p className="text-xs text-slate-300 leading-relaxed mb-4">
                {comparisonResult.bestChoiceRationale}
              </p>

              {comparisonResult.comparativeInsights.length > 0 && (
                <div className="pt-3 border-t border-slate-800/80 space-y-1.5">
                  {comparisonResult.comparativeInsights.map((insight, idx) => (
                    <div key={idx} className="text-xs text-teal-300/90 flex items-center gap-2">
                      <Sparkles className="w-3.5 h-3.5 text-amber-400 shrink-0" />
                      <span>{insight}</span>
                    </div>
                  ))}
                </div>
              )}
            </div>
          )}

          {/* Properties Grid Comparison or Empty State */}
          {comparisonProperties.length === 0 ? (
            <div className="rounded-2xl bg-slate-900/60 border border-slate-800 p-12 text-center text-slate-400">
              <Scale className="w-12 h-12 text-slate-600 mx-auto mb-3" />
              <h3 className="text-base font-semibold text-slate-300">No Properties Added For Comparison</h3>
              <p className="text-xs max-w-sm mx-auto mt-1 text-slate-400">
                Add up to 4 properties to compare their monthly housing burden, move-in capital drain, and find the optimal financial choice.
              </p>
              <div className="mt-5 flex flex-wrap items-center justify-center gap-3">
                <button
                  type="button"
                  onClick={handleAddComparisonProperty}
                  className="px-4 py-2 rounded-xl bg-teal-500 hover:bg-teal-400 text-slate-950 font-bold text-xs flex items-center gap-1.5 shadow-lg shadow-teal-500/20"
                >
                  <Plus className="w-4 h-4" /> Add Property
                </button>
                <button
                  type="button"
                  onClick={handleLoadDemoComparison}
                  className="px-4 py-2 rounded-xl bg-slate-800 hover:bg-slate-700 text-teal-300 border border-teal-500/30 text-xs font-semibold flex items-center gap-1.5"
                >
                  <Sparkles className="w-3.5 h-3.5 text-teal-400" /> Load Sample Comparison Set
                </button>
              </div>
            </div>
          ) : (
            <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-5">
              {comparisonProperties.map((prop, idx) => {
                const propId = prop.propertyId?.trim();
                const hasAlignedList =
                  comparisonResult?.evaluatedProperties.length === comparisonProperties.length;
                const evaluated = propId
                  ? comparisonResult?.evaluatedProperties.find(
                      (p) => p.property.propertyId?.trim() === propId
                    )
                  : hasAlignedList
                  ? comparisonResult?.evaluatedProperties[idx]
                  : undefined;
                const bestId = comparisonResult?.bestChoicePropertyId?.trim();
                const evaluatedId = evaluated?.property.propertyId?.trim();
                const isBest = Boolean(
                  bestId &&
                    evaluatedId &&
                    bestId === evaluatedId &&
                    (!propId || propId === evaluatedId)
                );

                return (
                  <div
                    key={prop.propertyId || idx}
                    className={`rounded-2xl p-5 border transition flex flex-col justify-between ${
                      isBest
                        ? 'bg-slate-900/95 border-teal-500/60 shadow-xl ring-1 ring-teal-500/40'
                        : 'bg-slate-900/80 border-slate-800'
                    }`}
                  >
                    <div className="space-y-4">
                      {/* Card Header */}
                      <div className="flex items-start justify-between gap-2 border-b border-slate-800 pb-3">
                        <div>
                          <div className="flex items-center gap-1.5">
                            {isBest && (
                              <span className="text-[10px] font-bold text-teal-300 bg-teal-500/20 px-2 py-0.5 rounded-full uppercase tracking-wider">
                                Best Choice
                              </span>
                            )}
                            <span className="text-[10px] text-slate-400 font-mono">Property #{idx + 1}</span>
                          </div>
                          <input
                            type="text"
                            value={prop.propertyTitle || ''}
                            onChange={(e) =>
                              handleComparisonPropertyChange(idx, 'propertyTitle', e.target.value)
                            }
                            placeholder={`e.g. Property ${idx + 1}`}
                            className="font-bold text-sm text-white bg-transparent border-b border-dashed border-slate-700 hover:border-teal-400 focus:outline-none w-full mt-1"
                          />
                        </div>

                        <button
                          type="button"
                          onClick={() => handleRemoveComparisonProperty(idx)}
                          className="text-slate-500 hover:text-rose-400 p-1"
                          title="Remove property"
                        >
                          <Trash2 className="w-4 h-4" />
                        </button>
                      </div>

                      {/* Inputs Quick Grid */}
                      <div className="grid grid-cols-2 gap-2.5 text-xs">
                        <div>
                          <label className="text-[10px] text-slate-400 block mb-0.5">Rent (₹/mo)</label>
                          <input
                            type="number"
                            min="0"
                            step="any"
                            value={prop.monthlyRent || ''}
                            onChange={(e) =>
                              handleComparisonPropertyChange(
                                idx,
                                'monthlyRent',
                                e.target.value === '' ? 0 : Number(e.target.value)
                              )
                            }
                            placeholder="e.g. 26000"
                            className="w-full px-2.5 py-1.5 rounded-lg bg-slate-950 border border-slate-700 font-mono text-white text-xs font-bold"
                          />
                        </div>

                        <div>
                          <label className="text-[10px] text-slate-400 block mb-0.5">Maintenance (₹)</label>
                          <input
                            type="number"
                            min="0"
                            step="any"
                            value={prop.maintenanceCharges ?? ''}
                            onChange={(e) =>
                              handleComparisonPropertyChange(
                                idx,
                                'maintenanceCharges',
                                e.target.value === '' ? undefined : Number(e.target.value)
                              )
                            }
                            placeholder="e.g. 3000"
                            className="w-full px-2.5 py-1.5 rounded-lg bg-slate-950 border border-slate-700 font-mono text-white text-xs"
                          />
                        </div>

                        <div>
                          <label className="text-[10px] text-slate-400 block mb-0.5">
                            Deposit (₹) <span className="text-[9px] text-slate-500">(3× est. if blank)</span>
                          </label>
                          <input
                            type="number"
                            min="0"
                            step="any"
                            value={prop.securityDeposit ?? ''}
                            onChange={(e) =>
                              handleComparisonPropertyChange(
                                idx,
                                'securityDeposit',
                                e.target.value === '' ? undefined : Number(e.target.value)
                              )
                            }
                            placeholder="e.g. 78000 (or 3x est.)"
                            className="w-full px-2.5 py-1.5 rounded-lg bg-slate-950 border border-slate-700 font-mono text-white text-xs"
                          />
                        </div>

                        <div>
                          <label className="text-[10px] text-slate-400 block mb-0.5">Brokerage (₹)</label>
                          <input
                            type="number"
                            min="0"
                            step="any"
                            value={prop.brokerageFee ?? ''}
                            onChange={(e) =>
                              handleComparisonPropertyChange(
                                idx,
                                'brokerageFee',
                                e.target.value === '' ? undefined : Number(e.target.value)
                              )
                            }
                            placeholder="e.g. 0"
                            className="w-full px-2.5 py-1.5 rounded-lg bg-slate-950 border border-slate-700 font-mono text-white text-xs"
                          />
                        </div>
                      </div>

                    {/* Evaluation Output Metrics */}
                    {evaluated && (
                      <div className="pt-3 border-t border-slate-800 space-y-2 text-xs">
                        <div className="flex justify-between items-center">
                          <span className="text-slate-400">Total Monthly Housing:</span>
                          <span className="font-mono font-bold text-teal-300">
                            {formatInr(evaluated.totalMonthlyHousingOutflow)}
                          </span>
                        </div>

                        <div className="flex justify-between items-center">
                          <span className="text-slate-400">Upfront Move-In Cost:</span>
                          <span className="font-mono font-bold text-amber-300">
                            {formatInr(evaluated.totalMoveInCost)}
                            {prop.securityDeposit == null && (
                              <span className="text-[9px] font-sans font-normal text-teal-400 ml-1">(est. 3×)</span>
                            )}
                          </span>
                        </div>

                        <div className="flex justify-between items-center">
                          <span className="text-slate-400">Monthly Disposable Cash:</span>
                          <span
                            className={`font-mono font-bold ${
                              evaluated.remainingDisposableCash >= 0 ? 'text-emerald-300' : 'text-rose-400'
                            }`}
                          >
                            {formatInr(evaluated.remainingDisposableCash)}
                          </span>
                        </div>

                        <div className="flex justify-between items-center">
                          <span className="text-slate-400">Post-Move Runway:</span>
                          <span className="font-mono text-slate-200">
                            {evaluated.postMoveInEmergencyRunwayMonths != null
                              ? `${evaluated.postMoveInEmergencyRunwayMonths} months`
                              : 'Unavailable'}
                          </span>
                        </div>

                        <div className="pt-2 flex justify-between items-center">
                          <span className="text-slate-400">Verdict:</span>
                          <span
                            className={`px-2 py-0.5 rounded text-[10px] font-bold ${
                              evaluated.overallVerdict === 'RECOMMENDED'
                                ? 'bg-emerald-500/20 text-emerald-300'
                                : evaluated.overallVerdict === 'PROCEED_WITH_CAUTION'
                                ? 'bg-amber-500/20 text-amber-300'
                                : 'bg-rose-500/20 text-rose-300'
                            }`}
                          >
                            {evaluated.overallVerdict.replace(/_/g, ' ')}
                          </span>
                        </div>
                      </div>
                    )}
                  </div>

                  <div className="mt-4 pt-3 border-t border-slate-800/80">
                    <button
                      type="button"
                      onClick={() => {
                        setSingleProperty(prop);
                        setActiveMode('single');
                        handleEvaluateSingle(prop, userProfile);
                      }}
                      className="w-full py-1.5 rounded-lg bg-slate-800 hover:bg-slate-700 text-teal-300 text-xs font-semibold flex items-center justify-center gap-1.5 transition"
                    >
                      Inspect Details <ArrowRight className="w-3.5 h-3.5" />
                    </button>
                  </div>
                </div>
              );
            })}
          </div>
          )}
        </div>
      )}
    </div>
  );
};

