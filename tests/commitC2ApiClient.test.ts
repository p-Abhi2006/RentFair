import { describe, it, afterEach } from 'node:test';
import assert from 'node:assert/strict';

import {
  ApiConnectionError,
  ApiHttpError,
  ApiRateLimitError,
  formatBackendErrorMessage,
  isHtmlContentType,
  isJsonContentType,
  parseApiResponse,
  parseRetryAfterSeconds,
  resolveApiBaseUrl,
} from '../src/utils/apiClient.ts';
import {
  rentalService,
  ApiConnectionError as ReexportedConnectionError,
  ApiRateLimitError as ReexportedRateLimitError,
} from '../src/services/rentalService.ts';
import { financeService } from '../src/services/financeService.ts';
import type {
  HousingBudgetRequest,
  SingleAffordabilityRequest,
  MultiPropertyComparisonRequest,
  HousingStressTestRequest,
  AiDiagnosisRequest,
  AiQnaRequest,
} from '../src/types/finance.ts';

const originalFetch = globalThis.fetch;

afterEach(() => {
  globalThis.fetch = originalFetch;
});

function mockResponse(
  body: string,
  init: { status?: number; statusText?: string; headers?: Record<string, string> } = {}
): Response {
  return new Response(body, {
    status: init.status ?? 200,
    statusText: init.statusText ?? '',
    headers: init.headers,
  });
}

function withMockFetch(
  impl: (input: RequestInfo | URL, init?: RequestInit) => Promise<Response>
): void {
  globalThis.fetch = impl as typeof fetch;
}

const sampleBudgetReq: HousingBudgetRequest = {
  monthlyIncome: 95000,
  customHousingRatioPercentage: 30,
};

const sampleProperty = {
  propertyId: 'prop-1',
  propertyTitle: '2 BHK Whitefield',
  locality: 'Whitefield',
  monthlyRent: 28000,
};

const sampleUser = {
  monthlyIncome: 95000,
  customHousingRatioPercentage: 30,
};

const sampleSingleReq: SingleAffordabilityRequest = {
  property: sampleProperty,
  userProfile: sampleUser,
};

const sampleCompareReq: MultiPropertyComparisonRequest = {
  properties: [sampleProperty],
  userProfile: sampleUser,
};

const sampleStressReq: HousingStressTestRequest = {
  property: sampleProperty,
  userProfile: sampleUser,
};

const sampleDiagReq: AiDiagnosisRequest = {
  property: sampleProperty,
  userProfile: sampleUser,
};

const sampleQnaReq: AiQnaRequest = {
  property: sampleProperty,
  userProfile: sampleUser,
  question: 'Can I afford this?',
};

describe('Phase 2B Commit C2A — Shared API Client, Error Handling & HTML Fallback', () => {
  describe('URL & Error Class Compatibility', () => {
    it('resolveApiBaseUrl preserves Vite DEV, production same-origin empty string, and trims explicit URLs', () => {
      assert.equal(resolveApiBaseUrl({ DEV: true }), 'http://localhost:8080');
      assert.equal(resolveApiBaseUrl({ DEV: false }), '');
      assert.equal(resolveApiBaseUrl({ DEV: false, VITE_API_BASE_URL: '' }), '');
      assert.equal(
        resolveApiBaseUrl({ DEV: false, VITE_API_BASE_URL: 'https://api.rentfair.app///' }),
        'https://api.rentfair.app'
      );
      assert.equal(resolveApiBaseUrl(undefined), '');
    });

    it('preserves exported ApiConnectionError and ApiRateLimitError signatures and constructors', () => {
      assert.equal(ReexportedConnectionError, ApiConnectionError);
      assert.equal(ReexportedRateLimitError, ApiRateLimitError);

      const connErr = new ReexportedConnectionError('Cannot connect to server');
      assert.ok(connErr instanceof Error);
      assert.ok(connErr instanceof ApiConnectionError);
      assert.equal(connErr.name, 'ApiConnectionError');
      assert.equal(connErr.message, 'Cannot connect to server');
      assert.equal(connErr.isHtmlFallback, false);

      const rateErr = new ReexportedRateLimitError('Rate limit exceeded');
      assert.ok(rateErr instanceof Error);
      assert.ok(rateErr instanceof ApiRateLimitError);
      assert.equal(rateErr.name, 'ApiRateLimitError');
      assert.equal(rateErr.status, 429);
      assert.equal(rateErr.message, 'Rate limit exceeded');
    });
  });

  describe('Response Parsing & HTML Fallback Detection (F-08)', () => {
    it('parses successful application/json and application/problem+json responses cleanly', async () => {
      assert.equal(isJsonContentType('application/json'), true);
      assert.equal(isJsonContentType('application/json; charset=utf-8'), true);
      assert.equal(isJsonContentType('application/problem+json'), true);
      assert.equal(isJsonContentType('application/vnd.rentfair+json; charset=utf-8'), true);
      assert.equal(isJsonContentType('text/html; charset=utf-8'), false);
      assert.equal(isHtmlContentType('text/html; charset=utf-8'), true);

      const okJson = await parseApiResponse<{ ok: boolean }>(
        mockResponse(JSON.stringify({ ok: true }), {
          status: 200,
          headers: { 'content-type': 'application/json; charset=utf-8' },
        })
      );
      assert.deepEqual(okJson, { ok: true });

      const okProblemJson = await parseApiResponse<{ status: string }>(
        mockResponse(JSON.stringify({ status: 'healthy' }), {
          status: 200,
          headers: { 'content-type': 'application/problem+json' },
        })
      );
      assert.deepEqual(okProblemJson, { status: 'healthy' });
    });

    it('detects HTML SPA fallback on HTTP 200 and HTML on HTTP errors as ApiConnectionError', async () => {
      const spaHtml = '<!doctype html><html><head><title>RentFair</title></head><body><div id="root"></div></body></html>';

      await assert.rejects(
        () =>
          parseApiResponse(
            mockResponse(spaHtml, {
              status: 200,
              headers: { 'content-type': 'text/html; charset=utf-8' },
            }),
            { baseUrl: '', serviceLabel: 'Spring Boot backend' }
          ),
        (err: unknown) => {
          assert.ok(err instanceof ApiConnectionError);
          assert.equal(err.isHtmlFallback, true);
          assert.equal(err.status, 200);
          assert.match(err.message, /connect/i);
          assert.match(err.message, /VITE_API_BASE_URL/);
          return true;
        }
      );

      // HTML payload even without Content-Type header on 502 error page
      await assert.rejects(
        () =>
          parseApiResponse(
            mockResponse('<html><body><h1>502 Bad Gateway</h1></body></html>', {
              status: 502,
              statusText: 'Bad Gateway',
            }),
            { baseUrl: 'https://api.example.com' }
          ),
        (err: unknown) => {
          assert.ok(err instanceof ApiConnectionError);
          assert.equal(err.isHtmlFallback, true);
          assert.equal(err.status, 502);
          return true;
        }
      );
    });

    it('rejects missing or non-JSON content types, malformed JSON, and empty 200 bodies', async () => {
      // Missing content type on HTTP 200
      await assert.rejects(
        () => parseApiResponse(new Response('{"ok":true}', { status: 200, headers: {} })),
        (err: unknown) => {
          assert.ok(err instanceof Error);
          assert.equal(err instanceof ApiConnectionError, false);
          assert.match(err.message, /non-JSON/i);
          return true;
        }
      );

      // Incorrect content type (text/plain) on HTTP 200
      await assert.rejects(
        () =>
          parseApiResponse(
            mockResponse('plain text body', {
              status: 200,
              headers: { 'content-type': 'text/plain' },
            })
          ),
        /non-JSON/i
      );

      // Malformed JSON
      await assert.rejects(
        () =>
          parseApiResponse(
            mockResponse('{not valid json', {
              status: 200,
              headers: { 'content-type': 'application/json' },
            })
          ),
        /Malformed JSON/i
      );

      // Empty 200 JSON body
      await assert.rejects(
        () =>
          parseApiResponse(
            mockResponse('   ', {
              status: 200,
              headers: { 'content-type': 'application/json' },
            })
          ),
        /Empty response body/i
      );
    });
  });

  describe('HTTP Error Normalization, 429 Retry-After & details[] (F-17.4)', () => {
    it('preserves backend message and details[] on HTTP 400 and HTTP 500 without turning them into ApiConnectionError', async () => {
      const payload400 = {
        status: 400,
        error: 'VALIDATION_FAILED',
        message: 'Invalid request parameters',
        details: ['location: must not be blank', 'maxRent: must be positive'],
      };

      await assert.rejects(
        () =>
          parseApiResponse(
            mockResponse(JSON.stringify(payload400), {
              status: 400,
              headers: { 'content-type': 'application/problem+json' },
            }),
            { errorPrefix: 'Spring Boot backend error' }
          ),
        (err: unknown) => {
          assert.ok(err instanceof ApiHttpError);
          assert.equal(err instanceof ApiConnectionError, false);
          assert.equal(err.status, 400);
          assert.deepEqual(err.details, ['location: must not be blank', 'maxRent: must be positive']);
          assert.match(err.message, /Invalid request parameters/);
          assert.match(err.message, /location: must not be blank; maxRent: must be positive/);
          return true;
        }
      );

      const payload500 = {
        status: 500,
        error: 'INTERNAL_SERVER_ERROR',
        message: 'Database query failed',
        details: ['Timeout waiting for connection'],
      };
      await assert.rejects(
        () =>
          parseApiResponse(
            mockResponse(JSON.stringify(payload500), {
              status: 500,
              headers: { 'content-type': 'application/json' },
            }),
            { errorPrefix: 'Market comparison failed' }
          ),
        (err: unknown) => {
          assert.ok(err instanceof ApiHttpError);
          assert.equal(err instanceof ApiConnectionError, false);
          assert.equal(err.status, 500);
          assert.match(err.message, /Database query failed \(Timeout waiting for connection\)/);
          return true;
        }
      );

      assert.equal(formatBackendErrorMessage(null, 'Fallback'), 'Fallback');
    });

    it('handles HTTP 429 with Retry-After seconds, HTTP-date, and backend-specific message + details[]', async () => {
      assert.equal(parseRetryAfterSeconds('45'), 45);
      const futureIso = new Date(Date.now() + 15000).toUTCString();
      const parsedDateRetry = parseRetryAfterSeconds(futureIso);
      assert.ok(parsedDateRetry !== undefined && parsedDateRetry >= 10 && parsedDateRetry <= 20);
      assert.equal(parseRetryAfterSeconds('invalid'), undefined);

      // Case 1: Backend RateLimitingFilter 429 JSON with Retry-After header
      await assert.rejects(
        () =>
          parseApiResponse(
            mockResponse(
              JSON.stringify({
                status: 429,
                error: 'RATE_LIMIT_EXCEEDED',
                message: 'Market comparison rate limit exceeded. Required 4 tokens.',
                details: ['Retry after 37 seconds'],
              }),
              {
                status: 429,
                headers: {
                  'content-type': 'application/json',
                  'Retry-After': '37',
                },
              }
            )
          ),
        (err: unknown) => {
          assert.ok(err instanceof ApiRateLimitError);
          assert.equal(err.retryAfterSeconds, 37);
          assert.deepEqual(err.details, ['Retry after 37 seconds']);
          assert.match(err.message, /Market comparison rate limit exceeded\. Required 4 tokens\./);
          assert.match(err.message, /37/);
          assert.match(err.message, /rate limit/i);
          return true;
        }
      );

      // Case 2: 429 message lacking 'rate limit'/'quota' still preserves Retry-After and rate-limit phrasing
      await assert.rejects(
        () =>
          parseApiResponse(
            mockResponse(
              JSON.stringify({ message: 'Too many requests for advisor' }),
              {
                status: 429,
                headers: {
                  'content-type': 'application/json',
                  'Retry-After': '19',
                },
              }
            )
          ),
        (err: unknown) => {
          assert.ok(err instanceof ApiRateLimitError);
          assert.equal(err.retryAfterSeconds, 19);
          assert.match(err.message, /rate limit/i);
          assert.match(err.message, /Too many requests for advisor/);
          assert.match(err.message, /19s/);
          return true;
        }
      );
    });
  });

  describe('Service Integration — All 5 rentalService & All 6 financeService Methods', () => {
    const rentalCalls: Array<{ name: string; invoke: (signal?: AbortSignal) => Promise<unknown> }> = [
      {
        name: 'rentalService.searchListings',
        invoke: (signal) => rentalService.searchListings({ location: 'Whitefield' }, { signal }),
      },
      {
        name: 'rentalService.getMarketBaseline',
        invoke: (signal) => rentalService.getMarketBaseline('Whitefield', 2, { signal }),
      },
      {
        name: 'rentalService.getListingById',
        invoke: (signal) => rentalService.getListingById('rf-123', { signal }),
      },
      {
        name: 'rentalService.getComparisonListings',
        invoke: (signal) => rentalService.getComparisonListings(['rf-1', 'rf-2'], { signal }),
      },
      {
        name: 'rentalService.compareMarkets',
        invoke: (signal) => rentalService.compareMarkets({ locations: ['Whitefield', 'Indiranagar'] }, { signal }),
      },
    ];

    const financeCalls: Array<{ name: string; invoke: (signal?: AbortSignal) => Promise<unknown> }> = [
      {
        name: 'financeService.calculateBudget',
        invoke: (signal) => financeService.calculateBudget(sampleBudgetReq, { signal }),
      },
      {
        name: 'financeService.evaluateAffordability',
        invoke: (signal) => financeService.evaluateAffordability(sampleSingleReq, { signal }),
      },
      {
        name: 'financeService.comparePropertiesAffordability',
        invoke: (signal) => financeService.comparePropertiesAffordability(sampleCompareReq, { signal }),
      },
      {
        name: 'financeService.executeStressTest',
        invoke: (signal) => financeService.executeStressTest(sampleStressReq, { signal }),
      },
      {
        name: 'financeService.diagnoseHousing',
        invoke: (signal) => financeService.diagnoseHousing(sampleDiagReq, { signal }),
      },
      {
        name: 'financeService.askAdvisor',
        invoke: (signal) => financeService.askAdvisor(sampleQnaReq, { signal }),
      },
    ];

    const allServiceCalls = [...rentalCalls, ...financeCalls];

    it('detects HTML 200 fallback across all 11 service methods', async () => {
      for (const entry of allServiceCalls) {
        withMockFetch(async () =>
          mockResponse('<!doctype html><html><body>SPA</body></html>', {
            status: 200,
            headers: { 'content-type': 'text/html' },
          })
        );

        await assert.rejects(
          () => entry.invoke(),
          (err: unknown) => {
            assert.ok(err instanceof ApiConnectionError, `${entry.name} must throw ApiConnectionError on HTML`);
            assert.equal(err.isHtmlFallback, true, `${entry.name} must mark isHtmlFallback`);
            assert.match(err.message, /VITE_API_BASE_URL/, `${entry.name} must mention VITE_API_BASE_URL`);
            return true;
          }
        );
      }
    });

    it('throws ApiRateLimitError with Retry-After and backend message across all 11 service methods', async () => {
      for (const entry of allServiceCalls) {
        withMockFetch(async () =>
          mockResponse(
            JSON.stringify({
              status: 429,
              message: `Throttled on ${entry.name}`,
              details: ['Retry after 24 seconds'],
            }),
            {
              status: 429,
              headers: {
                'content-type': 'application/json',
                'Retry-After': '24',
              },
            }
          )
        );

        await assert.rejects(
          () => entry.invoke(),
          (err: unknown) => {
            assert.ok(err instanceof ApiRateLimitError, `${entry.name} must throw ApiRateLimitError on HTTP 429`);
            assert.equal(err.retryAfterSeconds, 24, `${entry.name} must preserve Retry-After seconds`);
            assert.match(err.message, /Throttled on/, `${entry.name} must preserve backend message`);
            assert.match(err.message, /Retry after 24 seconds/, `${entry.name} must preserve details`);
            return true;
          }
        );
      }
    });

    it('preserves HTTP error details[] without swallowing or wrapping HTTP errors across all 11 methods', async () => {
      for (const entry of allServiceCalls) {
        withMockFetch(async () =>
          mockResponse(
            JSON.stringify({
              status: 400,
              message: 'Validation failed',
              details: ['fieldX: must be valid'],
            }),
            {
              status: 400,
              headers: { 'content-type': 'application/json' },
            }
          )
        );

        await assert.rejects(
          () => entry.invoke(),
          (err: unknown) => {
            assert.ok(err instanceof ApiHttpError, `${entry.name} must throw ApiHttpError (never swallow HTTP errors)`);
            assert.equal(err instanceof ApiConnectionError, false, `${entry.name} must not convert HTTP 400 to ApiConnectionError`);
            assert.equal(err.status, 400);
            assert.match(err.message, /Validation failed \(fieldX: must be valid\)/);
            return true;
          }
        );
      }

      // Empty IDs short-circuit cleanly without network call
      let called = false;
      withMockFetch(async () => {
        called = true;
        return mockResponse('[]', { headers: { 'content-type': 'application/json' } });
      });
      assert.deepEqual(await rentalService.getComparisonListings([]), []);
      assert.equal(called, false);
    });

    it('propagates AbortError unmodified and wraps genuine network failures as ApiConnectionError', async () => {
      for (const entry of allServiceCalls) {
        withMockFetch(async () => {
          throw new DOMException('The operation was aborted.', 'AbortError');
        });

        const controller = new AbortController();
        controller.abort();

        await assert.rejects(
          () => entry.invoke(controller.signal),
          (err: unknown) => {
            assert.equal((err as { name?: string })?.name, 'AbortError', `${entry.name} must propagate AbortError`);
            assert.equal(err instanceof ApiConnectionError, false);
            return true;
          }
        );
      }

      withMockFetch(async () => {
        throw new TypeError('Failed to fetch');
      });
      await assert.rejects(
        () => financeService.calculateBudget(sampleBudgetReq),
        (err: unknown) => {
          assert.ok(err instanceof ApiConnectionError);
          assert.match(err.message, /Cannot connect/i);
          return true;
        }
      );
    });

    it('rethrows AbortError unchanged when response.text() fails due to abort', async () => {
      const abortErr = new DOMException('The operation was aborted.', 'AbortError');
      const abortingResponse = {
        ok: true,
        status: 200,
        statusText: 'OK',
        headers: new Headers({ 'content-type': 'application/json' }),
        text: async () => {
          throw abortErr;
        },
      } as unknown as Response;

      await assert.rejects(
        () => parseApiResponse(abortingResponse, { errorPrefix: 'Failed to load' }),
        (err: unknown) => err === abortErr
      );
    });

    it('handles non-abort stream read error on HTTP 500 without losing HTTP status', async () => {
      const brokenErrorResponse = {
        ok: false,
        status: 500,
        statusText: 'Internal Server Error',
        headers: new Headers({ 'content-type': 'application/json' }),
        text: async () => {
          throw new Error('stream closed prematurely');
        },
      } as unknown as Response;

      await assert.rejects(
        () => parseApiResponse(brokenErrorResponse, { errorPrefix: 'Server failure' }),
        (err: unknown) => {
          assert.ok(err instanceof ApiHttpError);
          assert.equal(err.status, 500);
          assert.match(err.message, /Server failure \(500\): Internal Server Error/);
          return true;
        }
      );
    });

    it('treats Retry-After: 0 and past HTTP-dates consistently without "Please wait 0s"', async () => {
      assert.equal(parseRetryAfterSeconds('0'), 0);
      assert.equal(parseRetryAfterSeconds('-5'), undefined);
      const pastDate = new Date(Date.now() - 30_000).toUTCString();
      assert.equal(parseRetryAfterSeconds(pastDate), 0);

      for (const headerValue of ['0', pastDate]) {
        const res = mockResponse('', {
          status: 429,
          headers: { 'Retry-After': headerValue },
        });
        await assert.rejects(
          () => parseApiResponse(res, { rateLimitContext: 'Search rate limit reached' }),
          (err: unknown) => {
            assert.ok(err instanceof ApiRateLimitError);
            assert.equal(err.retryAfterSeconds, 0);
            assert.doesNotMatch(err.message, /Please wait 0s/i);
            assert.match(err.message, /Search rate limit reached \(429\)\. Please retry shortly\./);
            return true;
          }
        );
      }

      const missingHeaderRes = mockResponse(JSON.stringify({ message: 'Slow down' }), {
        status: 429,
        headers: { 'content-type': 'application/json' },
      });
      await assert.rejects(
        () => parseApiResponse(missingHeaderRes),
        (err: unknown) => {
          assert.ok(err instanceof ApiRateLimitError);
          assert.equal(err.retryAfterSeconds, undefined);
          assert.equal(err.message, 'Rate limit exceeded: Slow down');
          return true;
        }
      );

      const emptyMissingHeaderRes = mockResponse('', { status: 429 });
      await assert.rejects(
        () => parseApiResponse(emptyMissingHeaderRes, { rateLimitContext: 'Quota hit' }),
        (err: unknown) => {
          assert.ok(err instanceof ApiRateLimitError);
          assert.equal(err.retryAfterSeconds, undefined);
          assert.equal(err.message, 'Quota hit (429). Please retry later.');
          return true;
        }
      );
    });

    it('appends wait delay when message contains unrelated numbers, and avoids duplicating explicit retry delays', async () => {
      for (const retrySeconds of ['1', '10']) {
        const res = mockResponse(
          JSON.stringify({ message: 'Required 10 tokens for this market batch.' }),
          {
            status: 429,
            headers: {
              'content-type': 'application/json',
              'Retry-After': retrySeconds,
            },
          }
        );
        await assert.rejects(
          () => parseApiResponse(res),
          (err: unknown) => {
            assert.ok(err instanceof ApiRateLimitError);
            assert.equal(err.retryAfterSeconds, Number(retrySeconds));
            assert.match(
              err.message,
              new RegExp(`Rate limit exceeded: Required 10 tokens for this market batch\\. Please wait ${retrySeconds}s before retrying\\.`)
            );
            return true;
          }
        );
      }

      const explicitDelayRes = mockResponse(
        JSON.stringify({ message: 'Rate limit exceeded (Retry after 37 seconds)' }),
        {
          status: 429,
          headers: {
            'content-type': 'application/json',
            'Retry-After': '37',
          },
        }
      );
      await assert.rejects(
        () => parseApiResponse(explicitDelayRes),
        (err: unknown) => {
          assert.ok(err instanceof ApiRateLimitError);
          assert.equal(err.message, 'Rate limit exceeded (Retry after 37 seconds)');
          return true;
        }
      );
    });

    it('handles empty non-2xx body including HTTP 500 with empty statusText', async () => {
      const empty500 = mockResponse('', { status: 500, statusText: '' });
      await assert.rejects(
        () => parseApiResponse(empty500, { errorPrefix: 'Failed to calculate budget' }),
        (err: unknown) => {
          assert.ok(err instanceof ApiHttpError);
          assert.equal(err.status, 500);
          assert.equal(err.message, 'Failed to calculate budget (500): Request failed');
          return true;
        }
      );
    });

    it('throws ApiHttpError rather than ApiConnectionError or SyntaxError on malformed JSON HTTP 500', async () => {
      const broken500 = mockResponse('{"message": "Broken JSON', {
        status: 500,
        statusText: 'Internal Server Error',
        headers: { 'content-type': 'application/json' },
      });
      await assert.rejects(
        () => parseApiResponse(broken500, { errorPrefix: 'Backend error' }),
        (err: unknown) => {
          assert.ok(err instanceof ApiHttpError);
          assert.ok(!(err instanceof ApiConnectionError));
          assert.ok(!(err instanceof SyntaxError));
          assert.equal(err.status, 500);
          assert.match(err.message, /^Backend error \(500\):/);
          assert.doesNotMatch(err.message, /SyntaxError/i);
          return true;
        }
      );
    });

    it('formats JSON error payloads without message using filtered details[] (dropping non-strings and blanks)', async () => {
      const noMsgRes = mockResponse(
        JSON.stringify({
          details: ['  monthlyIncome: must be positive  ', 42, null, '', '   ', { nested: true }, 'city: required'],
        }),
        {
          status: 400,
          headers: { 'content-type': 'application/problem+json' },
        }
      );
      await assert.rejects(
        () => parseApiResponse(noMsgRes, { errorPrefix: 'Validation failed' }),
        (err: unknown) => {
          assert.ok(err instanceof ApiHttpError);
          assert.equal(err.status, 400);
          assert.deepEqual(err.details, ['monthlyIncome: must be positive', 'city: required']);
          assert.equal(
            err.message,
            'Validation failed (400): Request failed (monthlyIncome: must be positive; city: required)'
          );
          return true;
        }
      );
      assert.equal(
        formatBackendErrorMessage(
          { details: ['  monthlyIncome: must be positive  ', 42, null, '   ', 'city: required'] },
          ''
        ),
        'monthlyIncome: must be positive; city: required'
      );
    });

    it('parses valid HTTP 200 application/json payloads containing HTML strings without false fallback error', async () => {
      const htmlStringJson = mockResponse(JSON.stringify({ snippet: '<html>ok</html>' }), {
        status: 200,
        headers: { 'content-type': 'application/json; charset=utf-8' },
      });
      const parsed = await parseApiResponse<{ snippet: string }>(htmlStringJson);
      assert.deepEqual(parsed, { snippet: '<html>ok</html>' });
    });

    it('returns typed DTOs and passes expected request configuration on happy-path service calls', async () => {
      const capturedCalls: Array<{ url: string; method: string; headers: HeadersInit | undefined }> = [];
      withMockFetch(async (input, init) => {
        const url = String(input);
        capturedCalls.push({
          url,
          method: init?.method ?? 'GET',
          headers: init?.headers,
        });
        if (url.endsWith('/api/v1/finance/budget/calculate')) {
          return mockResponse(JSON.stringify({ maxAffordableRent: 28500 }), {
            status: 200,
            headers: { 'content-type': 'application/json' },
          });
        }
        return mockResponse(
          JSON.stringify({
            id: 'listing-42',
            title: '2 BHK Indiranagar',
            locality: 'Indiranagar',
          }),
          {
            status: 200,
            headers: { 'content-type': 'application/json' },
          }
        );
      });

      const budget = await financeService.calculateBudget(sampleBudgetReq);
      assert.deepEqual(budget, { maxAffordableRent: 28500 });

      const listing = await rentalService.getListingById('listing-42');
      assert.deepEqual(listing, {
        id: 'listing-42',
        title: '2 BHK Indiranagar',
        locality: 'Indiranagar',
      });

      assert.equal(capturedCalls.length, 2);
      assert.ok(capturedCalls[0].url.endsWith('/api/v1/finance/budget/calculate'));
      assert.equal(capturedCalls[0].method, 'POST');
      assert.ok(capturedCalls[1].url.endsWith('/api/v1/rentals/listing-42'));
      assert.equal(capturedCalls[1].method, 'GET');
    });
  });
});
