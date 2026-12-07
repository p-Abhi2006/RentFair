package com.rentfair;

import com.rentfair.dto.RentalListingDto;
import com.rentfair.model.RentalListingEntity;
import com.rentfair.repository.RentalListingRepository;
import com.rentfair.service.RentalListingPersistenceService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.lang.reflect.Proxy;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class RentalListingDuplicateAndConcurrencyTest {

    @Autowired
    private RentalListingPersistenceService persistenceService;

    @Autowired
    private RentalListingRepository rentalListingRepository;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private RentalListingDto buildListing(String id, String title, String locality, int rentAmount,
                                          Integer fairnessScore, String fairnessCategory) {
        RentalListingDto dto = new RentalListingDto();
        dto.setId(id);
        dto.setTitle(title);
        dto.setLocality(locality);
        dto.setCity("Bengaluru");
        dto.setSourcePlatform("NoBroker");
        dto.setSourceUrl("https://www.nobroker.in/property/" + id);
        dto.setRentAmount(rentAmount);
        dto.setBhk(2);
        dto.setCarpetAreaSqft(1100);
        dto.setFairnessScore(fairnessScore);
        dto.setFairnessCategory(fairnessCategory);
        return dto;
    }

    @Test
    void testDuplicateBatchAndUpdatePreservesCreatedAtAndFairness() {
        String id = "rf-serp-abfa7461-dup";

        RentalListingDto firstInBatch = buildListing(id, "2 BHK Initial Title", "Indiranagar", 35000, 82, "FAIR");
        RentalListingDto duplicateInBatch = buildListing(id, "2 BHK Updated Title", "Indiranagar", 36000, 85, "FAIR");

        persistenceService.upsertListings(List.of(firstInBatch, duplicateInBatch));

        RentalListingEntity saved = rentalListingRepository.findById(id).orElseThrow();
        Instant initialCreatedAt = saved.getCreatedAt();
        assertNotNull(initialCreatedAt);
        assertEquals("2 BHK Initial Title", saved.getTitle(), "Intra-batch deduplication keeps first encountered listing");
        assertEquals(35000, saved.getRentAmount());
        assertEquals(82, saved.getFairnessScore());
        assertEquals("FAIR", saved.getFairnessCategory());

        // Subsequent raw SERP pass without fairness columns must not clobber existing fairness or createdAt
        RentalListingDto rawRefresh = buildListing(id, "2 BHK Refreshed Title", "HSR Layout", 37000, null, null);
        persistenceService.upsertListings(List.of(rawRefresh));

        RentalListingEntity updated = rentalListingRepository.findById(id).orElseThrow();
        assertEquals(initialCreatedAt, updated.getCreatedAt(), "Upsert update must preserve createdAt");
        assertEquals("2 BHK Refreshed Title", updated.getTitle());
        assertEquals("HSR Layout", updated.getLocality());
        assertEquals(37000, updated.getRentAmount());
        assertEquals(82, updated.getFairnessScore(), "Existing fairnessScore must be preserved when omitted");
        assertEquals("FAIR", updated.getFairnessCategory(), "Existing fairnessCategory must be preserved when omitted");
    }

    @Test
    void testConcurrentUpsertAcrossOverlappingLocalitiesSucceedsWithoutPrimaryKeyViolation() throws Exception {
        String sharedIdOne = "rf-serp-abfa7461-race-1";
        String sharedIdTwo = "rf-serp-abfa7461-race-2";

        int threadCount = 8;
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        CountDownLatch ready = new CountDownLatch(threadCount);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Void>> futures = new ArrayList<>();

        try {
            for (int i = 0; i < threadCount; i++) {
                final int workerIndex = i;
                final String locality = (i % 2 == 0) ? "HSR Layout" : "Indiranagar";
                final String uniqueId = "rf-serp-abfa7461-worker-" + workerIndex;

                Callable<Void> task = () -> {
                    ready.countDown();
                    assertTrue(start.await(5, TimeUnit.SECONDS));

                    List<RentalListingDto> batch = List.of(
                            buildListing(sharedIdOne, "2 BHK Shared Listing 1", locality, 35000 + workerIndex * 100, 78, "FAIR"),
                            buildListing(sharedIdTwo, "2 BHK Shared Listing 2", locality, 40000 + workerIndex * 100, 64, "SLIGHTLY_HIGH"),
                            buildListing(uniqueId, "2 BHK Locality Specific", locality, 32000, 80, "FAIR")
                    );
                    persistenceService.upsertListings(batch);
                    return null;
                };
                futures.add(executor.submit(task));
            }

            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();

            for (Future<Void> future : futures) {
                future.get(15, TimeUnit.SECONDS);
            }
        } finally {
            executor.shutdownNow();
        }

        assertTrue(rentalListingRepository.findById(sharedIdOne).isPresent());
        assertTrue(rentalListingRepository.findById(sharedIdTwo).isPresent());
        for (int i = 0; i < threadCount; i++) {
            assertTrue(rentalListingRepository.findById("rf-serp-abfa7461-worker-" + i).isPresent());
        }
    }

    @Test
    void testNonDuplicateConstraintViolationIsPropagatedNotSwallowed() {
        String invalidId = "rf-serp-null-title-err";
        RentalListingDto invalid = buildListing(invalidId, null, "Indiranagar", 30000, null, null);

        assertThrows(DataIntegrityViolationException.class,
                () -> persistenceService.upsertListings(List.of(invalid)),
                "Non-duplicate constraint violations must be logged and propagated");

        assertTrue(rentalListingRepository.findById(invalidId).isEmpty());
    }

    @Test
    void testConcurrentExternalInsertRaceTriggersRecoveryUpdateOnRealUniqueConstraint() {
        String raceId = "rf-serp-external-race-1";
        rentalListingRepository.deleteById(raceId);

        TransactionTemplate txTemplate = new TransactionTemplate(transactionManager);
        txTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        AtomicInteger findCalls = new AtomicInteger(0);
        AtomicInteger saveAndFlushCalls = new AtomicInteger(0);
        RentalListingRepository interceptingRepo = (RentalListingRepository) Proxy.newProxyInstance(
                RentalListingRepository.class.getClassLoader(),
                new Class<?>[]{RentalListingRepository.class},
                (proxy, method, args) -> {
                    if ("findById".equals(method.getName()) && args != null && args.length == 1 && raceId.equals(args[0])) {
                        findCalls.incrementAndGet();
                    }
                    if ("saveAndFlush".equals(method.getName()) && args != null && args.length == 1
                            && args[0] instanceof RentalListingEntity entity && raceId.equals(entity.getId())) {
                        if (saveAndFlushCalls.getAndIncrement() == 0) {
                            // Simulate another writer committing the same PK after our check/merge and before INSERT flush completes
                            txTemplate.executeWithoutResult(status -> {
                                RentalListingEntity external = new RentalListingEntity();
                                external.setId(raceId);
                                external.setTitle("External Writer Initial Title");
                                external.setLocality("Whitefield");
                                external.setRentAmount(31000);
                                external.setCreatedAt(Instant.now());
                                rentalListingRepository.saveAndFlush(external);
                            });
                            throw new DataIntegrityViolationException(
                                    "Unique key conflict on concurrent insert",
                                    new java.sql.SQLException("Unique index or primary key violation", "23505")
                            );
                        }
                    }
                    try {
                        return method.invoke(rentalListingRepository, args);
                    } catch (java.lang.reflect.InvocationTargetException ite) {
                        throw ite.getCause();
                    }
                }
        );

        RentalListingPersistenceService raceService = new RentalListingPersistenceService(interceptingRepo, transactionManager);
        RentalListingDto incoming = buildListing(raceId, "Recovered Update Title", "Whitefield", 36000, 88, "FAIR");
        assertDoesNotThrow(() -> raceService.upsertListings(List.of(incoming)));

        RentalListingEntity finalEntity = rentalListingRepository.findById(raceId).orElseThrow();
        assertEquals("Recovered Update Title", finalEntity.getTitle());
        assertEquals(36000, finalEntity.getRentAmount());
        assertEquals(88, finalEntity.getFairnessScore());
        // Initial insert attempt + retry update attempt after REQUIRES_NEW rollback
        assertEquals(2, saveAndFlushCalls.get());
        assertEquals(2, findCalls.get());
    }

    @Test
    void testNonUniqueInsertFailureDoesNotInvokeUpdateRetry() {
        String badId = "rf-serp-non-unique-fail";
        rentalListingRepository.deleteById(badId);

        AtomicInteger findCalls = new AtomicInteger(0);
        RentalListingRepository countingRepo = (RentalListingRepository) Proxy.newProxyInstance(
                RentalListingRepository.class.getClassLoader(),
                new Class<?>[]{RentalListingRepository.class},
                (proxy, method, args) -> {
                    if ("findById".equals(method.getName()) && args != null && args.length == 1 && badId.equals(args[0])) {
                        findCalls.incrementAndGet();
                    }
                    try {
                        return method.invoke(rentalListingRepository, args);
                    } catch (java.lang.reflect.InvocationTargetException ite) {
                        throw ite.getCause();
                    }
                }
        );

        RentalListingPersistenceService isolatedService = new RentalListingPersistenceService(countingRepo, transactionManager);

        // Null title triggers SQLState 23502 (NOT NULL constraint) on insert, NOT 23505 (unique violation)
        RentalListingDto invalid = buildListing(badId, null, "Indiranagar", 30000, null, null);
        assertThrows(DataIntegrityViolationException.class,
                () -> isolatedService.upsertListings(List.of(invalid)));

        // Must fail fast after the single initial attempt without entering the retry findById branch
        assertEquals(1, findCalls.get());
    }
}
