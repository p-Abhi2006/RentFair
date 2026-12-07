package com.rentfair.config;

import com.github.benmanes.caffeine.cache.Ticker;
import com.rentfair.client.SerpApiClient;
import com.rentfair.client.dto.SerpApiOrganicResult;
import com.rentfair.client.dto.SerpApiResponse;
import com.rentfair.dto.RentalListingDto;
import com.rentfair.dto.RentalSearchRequest;
import com.rentfair.exception.SerpApiNetworkException;
import com.rentfair.service.RentalSearchService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.cache.caffeine.CaffeineCache;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SpringBootTest
class AppConfigCacheTest {

    @Autowired
    private CacheManager cacheManager;

    @Autowired
    private RentalSearchService rentalSearchService;

    @MockBean
    private SerpApiClient serpApiClient;

    @Test
    @DisplayName("CacheManager creates bounded Caffeine caches preserving expected cache names")
    void cacheManagerCreatesBoundedCaffeineCaches() {
        assertThat(cacheManager.getCacheNames())
                .containsExactlyInAnyOrder(AppConfig.RENTAL_SEARCHES_CACHE, AppConfig.MARKET_BASELINES_CACHE);

        Cache rentalCache = cacheManager.getCache(AppConfig.RENTAL_SEARCHES_CACHE);
        Cache baselineCache = cacheManager.getCache(AppConfig.MARKET_BASELINES_CACHE);
        assertThat(rentalCache).isInstanceOf(CaffeineCache.class);
        assertThat(baselineCache).isInstanceOf(CaffeineCache.class);
        assertThat(cacheManager.getCache("unknownDynamicCache")).isNull();
    }

    @Test
    @DisplayName("Cache enforces configured maximumSize eviction and write TTL expiration deterministically")
    void cacheEnforcesMaxSizeAndExpiration() {
        AtomicLong fakeNanos = new AtomicLong(0L);
        Ticker fakeTicker = fakeNanos::get;

        AppConfig config = new AppConfig();
        CacheManager bounded = config.buildCacheManager(2, 15, 2, 30, fakeTicker);

        CaffeineCache rentalCache = (CaffeineCache) bounded.getCache(AppConfig.RENTAL_SEARCHES_CACHE);
        assertThat(rentalCache).isNotNull();

        rentalCache.put("k1", List.of("a"));
        rentalCache.put("k2", List.of("b"));
        rentalCache.put("k3", List.of("c"));
        rentalCache.getNativeCache().cleanUp();

        assertThat(rentalCache.getNativeCache().estimatedSize()).isLessThanOrEqualTo(2);

        // Entries valid before TTL (14 minutes)
        fakeNanos.addAndGet(Duration.ofMinutes(14).toNanos());
        assertThat(rentalCache.get("k3")).isNotNull();

        // Entries expire after write TTL (15+ minutes)
        fakeNanos.addAndGet(Duration.ofMinutes(2).toNanos());
        assertThat(rentalCache.get("k3")).isNull();
        assertThat(rentalCache.get("k2")).isNull();

        CaffeineCache baselineCache = (CaffeineCache) bounded.getCache(AppConfig.MARKET_BASELINES_CACHE);
        assertThat(baselineCache).isNotNull();
        baselineCache.put("wf-2", "baseline-data");
        fakeNanos.addAndGet(Duration.ofMinutes(29).toNanos());
        assertThat(baselineCache.get("wf-2")).isNotNull();
        fakeNanos.addAndGet(Duration.ofMinutes(2).toNanos());
        assertThat(baselineCache.get("wf-2")).isNull();
    }

    @Test
    @DisplayName("Rejects non-positive cache bounds cleanly")
    void rejectsInvalidCacheConfiguration() {
        AppConfig config = new AppConfig();
        assertThatThrownBy(() -> config.buildCacheManager(0, 15, 200, 30, Ticker.systemTicker()))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> config.buildCacheManager(200, 0, 200, 30, Ticker.systemTicker()))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName("RentalSearchService caches successful results and never caches SerpApi failures")
    void rentalSearchServiceCachesSuccessAndNotFailure() {
        Mockito.reset(serpApiClient);
        Cache cache = cacheManager.getCache(AppConfig.RENTAL_SEARCHES_CACHE);
        if (cache != null) {
            cache.clear();
        }

        RentalSearchRequest failThenSucceed = new RentalSearchRequest(
                "HSR Layout, Bangalore", "2", "APARTMENT", null, null, null, null, "all", "fairness"
        );

        when(serpApiClient.search(anyString()))
                .thenThrow(new SerpApiNetworkException("Simulated transient upstream failure"))
                .thenReturn(emptyOrSingleResponse("HSR Layout"));

        assertThatThrownBy(() -> rentalSearchService.search(failThenSucceed))
                .isInstanceOf(SerpApiNetworkException.class);

        // Second call must hit SerpApi again because failure was NOT cached
        List<RentalListingDto> firstSuccess = rentalSearchService.search(failThenSucceed);
        assertThat(firstSuccess).hasSize(1);

        // Third call with same key must be served from Caffeine cache without hitting SerpApi again
        List<RentalListingDto> cachedHit = rentalSearchService.search(failThenSucceed);
        assertThat(cachedHit).hasSize(1);

        verify(serpApiClient, times(2)).search(anyString());
    }

    private SerpApiResponse emptyOrSingleResponse(String locality) {
        SerpApiOrganicResult item = new SerpApiOrganicResult();
        item.setTitle("2 BHK Flat for rent in " + locality + " at ₹35,000/month");
        item.setLink("https://www.nobroker.in/property/hsr-cache-test-1");
        item.setSnippet("2 BHK 1100 sqft Semi Furnished Rs 35000 per month in " + locality);
        SerpApiResponse resp = new SerpApiResponse();
        resp.setOrganicResults(List.of(item));
        return resp;
    }
}
