import React, { useState, useEffect } from 'react';
import { Navbar, NavTab } from './components/layout/Navbar';
import { Footer } from './components/layout/Footer';
import { OverviewPage } from './pages/OverviewPage';
import { HousingBudgetPage } from './pages/HousingBudgetPage';
import { RentalAffordabilityPage } from './pages/RentalAffordabilityPage';
import { AiAdvisorPage } from './pages/AiAdvisorPage';
import { ExploreRentalsPage } from './pages/ExploreRentalsPage';
import { ComparePage } from './pages/ComparePage';
import { MarketComparePage } from './pages/MarketComparePage';
import { SavedPage } from './pages/SavedPage';
import { InsightsPage } from './pages/InsightsPage';
import { AboutPage } from './pages/AboutPage';
import { rentalService } from './services/rentalService';
import { RentalListing, MarketBaseline, SearchFilterParams } from './types/rental';
import { MOCK_RENTAL_LISTINGS, MOCK_WHITEFIELD_BASELINE } from './data/mockRentalData';
import { loadSavedListingsFromStorage, SAVED_LISTINGS_STORAGE_KEY } from './utils/savedListings';
import { sortRentalListings } from './utils/listingSort';
import { buildTabPath, resolveTabFromLocation } from './utils/routing';
import { isAbortError } from './utils/requestLifecycle';
import { resolveBudgetToSearchPlan } from './utils/budgetNavigation';
import {
  applyBudgetFormChange,
  applyUserProfileChange,
  createInitialAdvisorSession,
  createInitialAffordabilitySession,
  createInitialFinancialSession,
  createInitialMarketCompareSession,
  invalidateAffordabilityResults,
  reconcileAdvisorSessionForContext,
  type AdvisorSessionState,
  type AffordabilitySessionState,
  type FinancialSessionState,
  type MarketCompareSessionState,
} from './utils/financialSync';
import {
  HousingBudgetRequest,
  HousingBudgetResponse,
  UserFinancialContext,
} from './types/finance';
import { Check, X, AlertTriangle, Info, Sparkles } from 'lucide-react';

const createEmptyBaseline = (location: string = '', bhk?: string | number | null): MarketBaseline => {
  const parts = location ? location.split(',') : [];
  const cleanLocality = parts[0]?.trim() || '';
  const cleanCity = parts.length > 1 && parts[parts.length - 1].trim().toLowerCase() !== cleanLocality.toLowerCase()
    ? parts[parts.length - 1].trim()
    : '';
  const numericBhk = bhk && bhk !== 'all' && !isNaN(Number(bhk)) ? Number(bhk) : 0;

  return {
    locality: cleanLocality,
    city: cleanCity,
    bhk: numericBhk,
    sampleSize: 0,
    medianRent: null,
    averageRent: null,
    medianPricePerSqft: null,
    rentIqr: null,
    priceDistribution: [],
    generatedAt: '',
    isPrototypeBaseline: false,
  };
};

export const App: React.FC = () => {
  const getTabFromBrowserLocation = (): NavTab => {
    if (typeof window === 'undefined') return 'overview';
    return resolveTabFromLocation(window.location.pathname, window.location.hash);
  };

  const [currentTab, setCurrentTab] = useState<NavTab>(getTabFromBrowserLocation);

  useEffect(() => {
    const syncTabFromLocation = () => {
      setCurrentTab(getTabFromBrowserLocation());
    };
    window.addEventListener('hashchange', syncTabFromLocation);
    window.addEventListener('popstate', syncTabFromLocation);
    return () => {
      window.removeEventListener('hashchange', syncTabFromLocation);
      window.removeEventListener('popstate', syncTabFromLocation);
    };
  }, []);

  const handleSelectTab = (tab: NavTab) => {
    setCurrentTab(tab);
    if (typeof window !== 'undefined') {
      const nextPath = buildTabPath(tab);
      const resolvedCurrent = resolveTabFromLocation(window.location.pathname, window.location.hash);
      if (resolvedCurrent !== tab) {
        window.history.pushState({ tab }, '', nextPath);
      } else if (window.location.pathname !== nextPath || window.location.hash !== '') {
        window.history.replaceState({ tab }, '', nextPath);
      }
    }
  };

  const [listings, setListings] = useState<RentalListing[]>([]);
  const [baseline, setBaseline] = useState<MarketBaseline>(createEmptyBaseline('', null));
  const [isLoading, setIsLoading] = useState<boolean>(false);
  const [error, setError] = useState<string | null>(null);
  const [baselineError, setBaselineError] = useState<string | null>(null);
  const [isRetryingBaseline, setIsRetryingBaseline] = useState<boolean>(false);
  const [isDemoMode, setIsDemoMode] = useState<boolean>(false);

  // Search sequence and abort tracking to prevent race conditions
  const searchSeqRef = React.useRef<number>(0);
  const abortControllerRef = React.useRef<AbortController | null>(null);

  // Search parameters
  const [searchParams, setSearchParams] = useState<SearchFilterParams>({
    location: '',
    bhk: 'all',
    propertyType: 'all',
    maxRent: 80000,
    furnishing: 'all',
    sortBy: 'fairness',
  });

  // Compare tray
  const [compareListings, setCompareListings] = useState<RentalListing[]>([]);

  // Saved / Bookmarked properties (persisted in localStorage with full objects)
  const [savedListings, setSavedListings] = useState<RentalListing[]>(() =>
    loadSavedListingsFromStorage(
      typeof localStorage !== 'undefined' ? localStorage : null,
      SAVED_LISTINGS_STORAGE_KEY
    )
  );
  const hasUserMutatedSavedRef = React.useRef<boolean>(false);

  const savedIds = savedListings.map((s) => s.id);

  // Favourite Localities (persisted in localStorage with zero default prepopulation)
  const FAVORITES_STORAGE_KEY = 'rentfair_favorite_localities';

  const normalizeLocality = (loc: string): string => loc.trim().toLowerCase();

  const loadStoredFavorites = (): string[] => {
    try {
      const raw = localStorage.getItem(FAVORITES_STORAGE_KEY);
      if (!raw) return []; // First-time users start with an empty favourites list
      const parsed = JSON.parse(raw);
      if (!Array.isArray(parsed)) return [];
      const seen = new Set<string>();
      const cleaned: string[] = [];
      for (const item of parsed) {
        if (typeof item === 'string' && item.trim().length > 0) {
          const norm = normalizeLocality(item);
          if (!seen.has(norm)) {
            seen.add(norm);
            cleaned.push(item.trim());
          }
        }
      }
      return cleaned;
    } catch {
      return [];
    }
  };

  const [favoriteLocalities, setFavoriteLocalities] = useState<string[]>(loadStoredFavorites);

  useEffect(() => {
    try {
      localStorage.setItem(FAVORITES_STORAGE_KEY, JSON.stringify(favoriteLocalities));
    } catch {
      // ignore
    }
  }, [favoriteLocalities]);

  const handleToggleFavoriteLocality = (locality: string) => {
    const trimmed = locality.trim();
    if (!trimmed) return;
    const norm = normalizeLocality(trimmed);
    const exists = favoriteLocalities.some((fav) => normalizeLocality(fav) === norm);
    if (exists) {
      setFavoriteLocalities((prev) => prev.filter((fav) => normalizeLocality(fav) !== norm));
      showToast(`Removed "${trimmed}" from favourite localities`, 'info');
    } else {
      setFavoriteLocalities((prev) => [trimmed, ...prev]);
      showToast(`Saved "${trimmed}" to favourite localities`, 'success');
    }
  };

  const handleRemoveFavoriteLocality = (locality: string) => {
    const norm = normalizeLocality(locality);
    setFavoriteLocalities((prev) => prev.filter((fav) => normalizeLocality(fav) !== norm));
    showToast(`Removed "${locality.trim()}" from favourite localities`, 'info');
  };

  // Selected listing for inspection modal
  const [selectedListing, setSelectedListing] = useState<RentalListing | null>(null);

  // Listing piped into Rental Affordability Analyzer
  const [affordabilityListing, setAffordabilityListing] = useState<RentalListing | null>(null);

  // Listing piped into AI Financial Advisor & Stress Test
  const [advisorListing, setAdvisorListing] = useState<RentalListing | null>(null);

  // Shared cross-page financial & session state (in-memory only; fresh loads start empty)
  const [financialSession, setFinancialSession] = useState<FinancialSessionState>(
    createInitialFinancialSession
  );
  const financialSessionRef = React.useRef<FinancialSessionState>(financialSession);
  financialSessionRef.current = financialSession;

  const [advisorSession, setAdvisorSession] = useState<AdvisorSessionState>(
    createInitialAdvisorSession
  );
  const [affordabilitySession, setAffordabilitySession] = useState<AffordabilitySessionState>(
    createInitialAffordabilitySession
  );
  const [marketCompareSession, setMarketCompareSession] = useState<MarketCompareSessionState>(
    createInitialMarketCompareSession
  );

  const haveUserProfilesChanged = (a: UserFinancialContext, b: UserFinancialContext): boolean =>
    a.monthlyIncome !== b.monthlyIncome ||
    a.nonHousingLivingExpenses !== b.nonHousingLivingExpenses ||
    a.monthlySavingsTarget !== b.monthlySavingsTarget ||
    a.currentSavings !== b.currentSavings ||
    a.customHousingRatioPercentage !== b.customHousingRatioPercentage;

  const handleBudgetFormChange = (nextForm: HousingBudgetRequest) => {
    const prev = financialSessionRef.current;
    const next = applyBudgetFormChange(prev, nextForm, null);
    financialSessionRef.current = next;
    setFinancialSession(next);

    if (haveUserProfilesChanged(prev.userProfile, next.userProfile)) {
      setAdvisorSession((adv) =>
        reconcileAdvisorSessionForContext(adv, adv.property, next.userProfile)
      );
      setAffordabilitySession(invalidateAffordabilityResults);
    }
  };

  const handleBudgetResultChange = (nextResult: HousingBudgetResponse | null) => {
    const next: FinancialSessionState = {
      ...financialSessionRef.current,
      budgetResult: nextResult,
    };
    financialSessionRef.current = next;
    setFinancialSession(next);
  };

  const handleSharedUserProfileChange = (
    nextUserProfile: UserFinancialContext,
    source: 'affordability' | 'advisor'
  ) => {
    const prev = financialSessionRef.current;
    const next = applyUserProfileChange(prev, nextUserProfile);
    financialSessionRef.current = next;
    setFinancialSession(next);

    setAdvisorSession((adv) =>
      reconcileAdvisorSessionForContext(adv, adv.property, nextUserProfile)
    );
    if (source !== 'affordability' && haveUserProfilesChanged(prev.userProfile, nextUserProfile)) {
      setAffordabilitySession(invalidateAffordabilityResults);
    }
  };

  const handleTestAffordability = (listing: RentalListing) => {
    setAffordabilityListing(listing);
    handleSelectTab('affordability');
  };

  const handleOpenAdvisor = (listing: RentalListing) => {
    setAdvisorListing(listing);
    handleSelectTab('advisor');
    showToast(`Loaded "${listing.title}" into AI Financial Advisor`, 'info');
  };

  // Toast feedback state
  const [toast, setToast] = useState<{ type: 'success' | 'error' | 'warning' | 'info'; message: string } | null>(null);
  const toastTimeoutRef = React.useRef<ReturnType<typeof setTimeout> | null>(null);

  const showToast = (message: string, type: 'success' | 'error' | 'warning' | 'info' = 'success') => {
    if (toastTimeoutRef.current !== null) {
      clearTimeout(toastTimeoutRef.current);
      toastTimeoutRef.current = null;
    }
    setToast({ type, message });
    toastTimeoutRef.current = setTimeout(() => {
      toastTimeoutRef.current = null;
      setToast((prev) => (prev?.message === message ? null : prev));
    }, 2800);
  };

  useEffect(() => {
    return () => {
      searchSeqRef.current += 1;
      abortControllerRef.current?.abort();
      abortControllerRef.current = null;
      if (toastTimeoutRef.current !== null) {
        clearTimeout(toastTimeoutRef.current);
        toastTimeoutRef.current = null;
      }
    };
  }, []);

  // Sync savedListings to localStorage only after user-triggered changes
  useEffect(() => {
    if (!hasUserMutatedSavedRef.current) {
      return;
    }
    try {
      localStorage.setItem(SAVED_LISTINGS_STORAGE_KEY, JSON.stringify(savedListings));
      localStorage.setItem('rentfair_saved_ids', JSON.stringify(savedListings.map((s) => s.id)));
    } catch {
      // ignore
    }
  }, [savedListings]);

  // Load search data with race condition protection
  const loadData = async (params: Partial<SearchFilterParams> = {}): Promise<boolean> => {
    const targetLocation = (params.location !== undefined ? params.location : searchParams.location).trim();
    if (!targetLocation) {
      showToast('Please enter a locality to analyze', 'info');
      return false;
    }

    // 1. Abort previous in-flight search
    if (abortControllerRef.current) {
      abortControllerRef.current.abort();
    }
    const abortController = new AbortController();
    abortControllerRef.current = abortController;

    const currentSeq = ++searchSeqRef.current;

    const targetBhk = params.bhk && params.bhk !== 'all' && !isNaN(Number(params.bhk))
      ? Number(params.bhk)
      : null;

    setIsLoading(true);
    setError(null);
    setBaselineError(null);
    setIsRetryingBaseline(false);

    try {
      // Execute live search via Spring Boot backend
      const fetchedListings = await rentalService.searchListings({
        ...searchParams,
        ...params,
        location: targetLocation,
      }, {
        signal: abortController.signal,
      });

      // Discard if aborted or a newer search was initiated
      if (abortController.signal.aborted || currentSeq !== searchSeqRef.current) return false;

      // Fetch freshly computed baseline for the same locality & BHK (handle partial failure safely)
      let fetchedBaseline: MarketBaseline;
      try {
        fetchedBaseline = await rentalService.getMarketBaseline(
          targetLocation,
          targetBhk,
          { signal: abortController.signal }
        );
        if (abortController.signal.aborted || currentSeq !== searchSeqRef.current) return false;
      } catch (baselineErr: any) {
        if (isAbortError(baselineErr) || abortController.signal.aborted || currentSeq !== searchSeqRef.current) {
          return false;
        }
        fetchedBaseline = createEmptyBaseline(targetLocation, targetBhk);
        setBaselineError(
          baselineErr?.message || 'Market baseline statistics are temporarily unavailable for this search.'
        );
      }

      // Atomically commit matching listings and baseline
      setListings(fetchedListings);
      setBaseline(fetchedBaseline);
      setIsDemoMode(false);
      return true;
    } catch (err: any) {
      if (isAbortError(err) || currentSeq !== searchSeqRef.current) {
        // Ignored: aborted cleanly by a newer query or unmount
        return false;
      }
      setError(err?.message || 'Failed to communicate with rental baseline engine');
      return false;
    } finally {
      if (currentSeq === searchSeqRef.current) {
        setIsLoading(false);
      }
    }
  };

  const handleRetryBaseline = async () => {
    const targetLocation = (searchParams.location || baseline.locality).trim();
    if (!targetLocation) return;

    const targetBhk = searchParams.bhk && searchParams.bhk !== 'all' && !isNaN(Number(searchParams.bhk))
      ? Number(searchParams.bhk)
      : null;

    if (abortControllerRef.current) {
      abortControllerRef.current.abort();
    }
    const abortController = new AbortController();
    abortControllerRef.current = abortController;
    const currentSeq = ++searchSeqRef.current;

    setIsRetryingBaseline(true);
    setBaselineError(null);

    try {
      const fetchedBaseline = await rentalService.getMarketBaseline(
        targetLocation,
        targetBhk,
        { signal: abortController.signal }
      );
      if (abortController.signal.aborted || currentSeq !== searchSeqRef.current) return;
      setBaseline(fetchedBaseline);
    } catch (err: any) {
      if (isAbortError(err) || currentSeq !== searchSeqRef.current) return;
      setBaselineError(err?.message || 'Market baseline statistics are temporarily unavailable.');
    } finally {
      if (currentSeq === searchSeqRef.current) {
        setIsRetryingBaseline(false);
      }
    }
  };

  // Note: No automatic forced search on mount! Users land cleanly on the homepage.

  // Handlers
  const handleSearch = (newParams: SearchFilterParams) => {
    setIsDemoMode(false);
    setError(null);
    setBaselineError(null);
    setSearchParams(newParams);
    void loadData(newParams);
  };

  const handleDismissSearchError = () => {
    setError(null);
    if (listings.length === 0 && !baseline.generatedAt && baseline.medianRent === null) {
      setBaseline(createEmptyBaseline('', null));
    }
  };

  const handleApplyBudgetToSearch = async (maxRent: number) => {
    const plan = resolveBudgetToSearchPlan({
      maxRent,
      isDemoMode,
      searchParams,
      demoListings: MOCK_RENTAL_LISTINGS,
    });

    setSearchParams(plan.updatedParams);

    if (plan.mode === 'demo') {
      setListings(plan.filteredListings);
      setBaseline(MOCK_WHITEFIELD_BASELINE);
      setError(null);
      showToast(plan.toast.message, plan.toast.type);
      return;
    }

    if (plan.mode === 'empty-location') {
      setError(null);
      showToast(plan.toast.message, plan.toast.type);
      return;
    }

    const succeeded = await loadData(plan.updatedParams);
    if (succeeded) {
      showToast(plan.successMessage, 'success');
    }
  };

  const handleUseDemoData = () => {
    searchSeqRef.current += 1;
    abortControllerRef.current?.abort();
    abortControllerRef.current = null;
    setIsDemoMode(true);
    setListings(sortRentalListings(MOCK_RENTAL_LISTINGS, 'fairness'));
    setBaseline(MOCK_WHITEFIELD_BASELINE);
    setSearchParams({
      location: 'Whitefield, Bangalore',
      bhk: '2',
      propertyType: 'all',
      maxRent: 80000,
      furnishing: 'all',
      sortBy: 'fairness',
    });
    setError(null);
    setBaselineError(null);
    setIsRetryingBaseline(false);
    setIsLoading(false);
    showToast('Loaded Verified Bangalore Prototype Dataset (Demo Mode)', 'info');
  };

  const handleDemoSort = (sortBy: SearchFilterParams['sortBy']) => {
    setSearchParams((prev) => ({ ...prev, sortBy }));
    setListings((prev) => sortRentalListings(prev, sortBy));
  };

  const handleSwitchToLive = () => {
    searchSeqRef.current += 1;
    abortControllerRef.current?.abort();
    abortControllerRef.current = null;
    setIsDemoMode(false);
    setListings([]);
    setBaseline(createEmptyBaseline('', null));
    setSearchParams((prev) => ({ ...prev, location: '' }));
    setError(null);
    setBaselineError(null);
    setIsRetryingBaseline(false);
    setIsLoading(false);
    showToast('Switched to Live Search. Enter your locality above.', 'info');
  };

  const handleToggleDemoMode = () => {
    if (isDemoMode) {
      handleSwitchToLive();
    } else {
      handleUseDemoData();
    }
  };

  const handleToggleCompare = (listing: RentalListing) => {
    if (compareListings.some((item) => item.id === listing.id)) {
      setCompareListings((prev) => prev.filter((item) => item.id !== listing.id));
      showToast('Removed from Compare', 'info');
    } else {
      if (compareListings.length >= 4) {
        showToast('Unable to add to comparison (maximum 4 properties)', 'error');
        return;
      }
      setCompareListings((prev) => [...prev, listing]);
      showToast('Added to Compare', 'success');
    }
  };

  const handleRemoveFromCompare = (id: string) => {
    setCompareListings((prev) => prev.filter((item) => item.id !== id));
    showToast('Removed from Compare', 'info');
  };

  const handleClearCompare = () => {
    setCompareListings([]);
    showToast('Cleared comparison tray', 'info');
  };

  const handleToggleSave = (listing: RentalListing) => {
    hasUserMutatedSavedRef.current = true;
    setSavedListings((prev) => {
      const exists = prev.some((item) => item.id === listing.id);
      if (exists) {
        showToast('Removed from Saved Watchlist', 'info');
        return prev.filter((item) => item.id !== listing.id);
      } else {
        showToast('Added to Saved Watchlist', 'success');
        return [...prev, listing];
      }
    });
  };

  const handleClearSaved = () => {
    hasUserMutatedSavedRef.current = true;
    setSavedListings([]);
    showToast('Cleared Saved Watchlist', 'info');
  };

  return (
    <div className="min-h-screen flex flex-col bg-[#06090e] text-slate-100 selection:bg-teal-500/20 selection:text-teal-300">
      {/* Top Navbar */}
      <Navbar
        currentTab={currentTab}
        onSelectTab={(tab) => {
          handleSelectTab(tab);
          window.scrollTo({ top: 0, behavior: 'smooth' });
        }}
        compareCount={compareListings.length}
        savedCount={savedListings.length}
        isDemoMode={isDemoMode}
        onToggleDemoMode={handleToggleDemoMode}
      />

      {/* Demo Mode Top Notification Pill if in demo mode */}
      {isDemoMode && (
        <div className="bg-amber-950/80 border-b border-amber-700/70 px-4 py-2.5 text-xs text-amber-200 flex items-center justify-between gap-3 shadow-md sticky top-16 z-30 backdrop-blur-md">
          <div className="flex items-center gap-2.5 max-w-7xl mx-auto w-full">
            <Sparkles className="w-4 h-4 text-amber-400 shrink-0" aria-hidden="true" />
            <div className="flex-1">
              <strong className="text-amber-100 font-semibold">Demo Prototype Dataset Active:</strong>{' '}
              <span>Exploring 6 sample rental listings & baseline for Bangalore. Sample properties are labeled.</span>
            </div>
            <button
              type="button"
              onClick={handleToggleDemoMode}
              className="px-3 py-1 rounded-lg bg-amber-900/60 hover:bg-amber-850 text-amber-100 hover:text-white border border-amber-600/60 font-semibold transition-all shrink-0"
            >
              Switch to Live Search ⇄
            </button>
          </div>
        </div>
      )}

      {/* Toast Notification */}
      {toast && (
        <div
          role="status"
          aria-live="polite"
          className={`fixed top-20 right-6 z-50 rounded-xl px-4 py-2.5 shadow-2xl text-xs font-semibold flex items-center gap-2 animate-in fade-in slide-in-from-top-3 duration-200 border ${
            toast.type === 'success'
              ? 'bg-slate-900/95 border-emerald-500/40 text-emerald-300'
              : toast.type === 'error'
              ? 'bg-slate-900/95 border-rose-500/40 text-rose-300'
              : toast.type === 'warning'
              ? 'bg-slate-900/95 border-amber-500/40 text-amber-300'
              : 'bg-slate-900/95 border-sky-500/40 text-sky-300'
          }`}
        >
          {toast.type === 'success' ? (
            <Check className="w-4 h-4 text-emerald-400 shrink-0" aria-hidden="true" />
          ) : toast.type === 'error' ? (
            <X className="w-4 h-4 text-rose-400 shrink-0" aria-hidden="true" />
          ) : toast.type === 'warning' ? (
            <AlertTriangle className="w-4 h-4 text-amber-400 shrink-0" aria-hidden="true" />
          ) : (
            <Info className="w-4 h-4 text-sky-400 shrink-0" aria-hidden="true" />
          )}
          <span>{toast.message}</span>
        </div>
      )}

      {/* Main Content Area */}
      <main className="flex-1 animate-in fade-in duration-150">
        {currentTab === 'overview' && (
          <OverviewPage
            listings={listings}
            baseline={baseline}
            onSearch={handleSearch}
            isSearching={isLoading}
            searchError={error}
            baselineError={baselineError}
            onRetrySearch={() => loadData(searchParams)}
            onRetryBaseline={handleRetryBaseline}
            isRetryingBaseline={isRetryingBaseline}
            onDismissError={handleDismissSearchError}
            currentParams={searchParams}
            onInspect={(listing) => setSelectedListing(listing)}
            selectedListing={selectedListing}
            onCloseInspect={() => setSelectedListing(null)}
            onToggleCompare={handleToggleCompare}
            compareListings={compareListings}
            onToggleSave={handleToggleSave}
            savedIds={savedIds}
            onNavigateTab={handleSelectTab}
            onTestAffordability={handleTestAffordability}
            onOpenAdvisor={handleOpenAdvisor}
            onUseDemoData={handleUseDemoData}
            isDemoMode={isDemoMode}
            favoriteLocalities={favoriteLocalities}
            onToggleFavoriteLocality={handleToggleFavoriteLocality}
            onRemoveFavoriteLocality={handleRemoveFavoriteLocality}
          />
        )}

        {currentTab === 'budget' && (
          <HousingBudgetPage
            onNavigateTab={handleSelectTab}
            onApplyBudgetToSearch={handleApplyBudgetToSearch}
            form={financialSession.budgetForm}
            result={financialSession.budgetResult}
            onFormChange={handleBudgetFormChange}
            onResultChange={handleBudgetResultChange}
          />
        )}

        {currentTab === 'affordability' && (
          <RentalAffordabilityPage
            onNavigateTab={handleSelectTab}
            pipedListing={affordabilityListing}
            onClearPipedListing={() => setAffordabilityListing(null)}
            userProfile={financialSession.userProfile}
            onUserProfileChange={(nextUser) =>
              handleSharedUserProfileChange(nextUser, 'affordability')
            }
            sessionState={affordabilitySession}
            onSessionStateChange={setAffordabilitySession}
          />
        )}

        {currentTab === 'advisor' && (
          <AiAdvisorPage
            onNavigateTab={handleSelectTab}
            pipedListing={advisorListing}
            onClearPipedListing={() => setAdvisorListing(null)}
            userProfile={financialSession.userProfile}
            onUserProfileChange={(nextUser) =>
              handleSharedUserProfileChange(nextUser, 'advisor')
            }
            sessionState={advisorSession}
            onSessionStateChange={setAdvisorSession}
          />
        )}

        {currentTab === 'explore' && (
          <ExploreRentalsPage
            listings={listings}
            baseline={baseline}
            onSearch={handleSearch}
            isSearching={isLoading}
            searchError={error}
            onRetrySearch={() => loadData(searchParams)}
            onDismissError={handleDismissSearchError}
            onInspect={(listing) => setSelectedListing(listing)}
            selectedListing={selectedListing}
            onCloseInspect={() => setSelectedListing(null)}
            onToggleCompare={handleToggleCompare}
            compareListings={compareListings}
            onToggleSave={handleToggleSave}
            savedIds={savedIds}
            onNavigateTab={handleSelectTab}
            currentParams={searchParams}
            onTestAffordability={handleTestAffordability}
            onOpenAdvisor={handleOpenAdvisor}
            onUseDemoData={handleUseDemoData}
            onSwitchToLive={handleSwitchToLive}
            onDemoSort={handleDemoSort}
            isDemoMode={isDemoMode}
            favoriteLocalities={favoriteLocalities}
            onToggleFavoriteLocality={handleToggleFavoriteLocality}
            onRemoveFavoriteLocality={handleRemoveFavoriteLocality}
          />
        )}

        {currentTab === 'compare' && (
          <ComparePage
            compareListings={compareListings}
            allListings={listings}
            baseline={baseline}
            onRemoveFromCompare={handleRemoveFromCompare}
            onAddToCompare={handleToggleCompare}
            onClearCompare={handleClearCompare}
            onInspect={(listing) => setSelectedListing(listing)}
            selectedListing={selectedListing}
            onCloseInspect={() => setSelectedListing(null)}
            onNavigateTab={handleSelectTab}
            onToggleSave={handleToggleSave}
            savedIds={savedIds}
            onTestAffordability={handleTestAffordability}
            onOpenAdvisor={handleOpenAdvisor}
          />
        )}

        {currentTab === 'market-compare' && (
          <MarketComparePage
            sessionState={marketCompareSession}
            onSessionStateChange={setMarketCompareSession}
          />
        )}

        {currentTab === 'saved' && (
          <SavedPage
            savedListings={savedListings}
            allListings={listings}
            baseline={baseline}
            onToggleSave={handleToggleSave}
            onClearSaved={handleClearSaved}
            onInspect={(listing) => setSelectedListing(listing)}
            selectedListing={selectedListing}
            onCloseInspect={() => setSelectedListing(null)}
            onToggleCompare={handleToggleCompare}
            compareListings={compareListings}
            onNavigateTab={handleSelectTab}
            onTestAffordability={handleTestAffordability}
            onOpenAdvisor={handleOpenAdvisor}
          />
        )}

        {currentTab === 'insights' && (
          <InsightsPage
            baseline={baseline}
            listings={listings}
          />
        )}

        {currentTab === 'about' && <AboutPage />}
      </main>

      {/* Footer */}
      <Footer onSelectTab={handleSelectTab} />
    </div>
  );
};

export default App;
