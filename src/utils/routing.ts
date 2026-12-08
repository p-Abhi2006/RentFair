import type { NavTab } from '../components/layout/Navbar';

/**
 * All supported top-level application tabs in RentFair.
 */
export const VALID_NAV_TABS: readonly NavTab[] = [
  'overview',
  'budget',
  'affordability',
  'advisor',
  'explore',
  'compare',
  'market-compare',
  'saved',
  'insights',
  'about',
] as const;

const VALID_TAB_SET = new Set<string>(VALID_NAV_TABS);

function isValidNavTab(candidate: string): candidate is NavTab {
  return VALID_TAB_SET.has(candidate);
}

function normalizeSegment(raw: string): string {
  const withoutFragmentOrQuery = raw.trim().split(/[?#]/)[0] ?? '';
  return withoutFragmentOrQuery.replace(/^\/+|\/+$/g, '').toLowerCase();
}

/**
 * Resolves the active navigation tab from a browser pathname and hash.
 *
 * Precedence:
 * 1. Valid explicit hash routes (e.g. `#explore`, `#/market-compare`) for backward compatibility.
 * 2. Clean pathnames (e.g. `/explore`, `/market-compare`, `/`).
 * 3. Fallback to `'overview'` for root `/`, empty inputs, or unknown routes/hashes.
 */
export function resolveTabFromLocation(pathname: string = '/', hash: string = ''): NavTab {
  if (typeof hash === 'string' && hash.trim().length > 0) {
    const cleanHash = normalizeSegment(hash.replace(/^#/, ''));
    if (isValidNavTab(cleanHash)) {
      return cleanHash;
    }
  }

  if (typeof pathname === 'string' && pathname.trim().length > 0) {
    const cleanPath = normalizeSegment(pathname);
    if (!cleanPath) {
      return 'overview';
    }
    if (isValidNavTab(cleanPath)) {
      return cleanPath;
    }
  }

  return 'overview';
}

/**
 * Returns the canonical clean URL path for a given navigation tab.
 */
export function buildTabPath(tab: NavTab): string {
  return tab === 'overview' ? '/' : `/${tab}`;
}
