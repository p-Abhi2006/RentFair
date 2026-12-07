package com.rentfair.service;

import com.rentfair.dto.RentalListingDto;
import com.rentfair.model.RentalListingEntity;
import com.rentfair.repository.RentalListingRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Thread-safe, idempotent persistence service for {@link RentalListingEntity}.
 * Eliminates check-then-insert primary-key race conditions under concurrent locality
 * searches while preserving strict primary-key database constraints and surfacing
 * genuine non-duplicate persistence errors.
 */
@Service
public class RentalListingPersistenceService {

    private static final Logger log = LoggerFactory.getLogger(RentalListingPersistenceService.class);
    private static final int STRIPE_COUNT = 128;

    private final RentalListingRepository rentalListingRepository;
    private final TransactionTemplate requiresNewTxTemplate;
    private final ReentrantLock[] lockStripes;

    public RentalListingPersistenceService(RentalListingRepository rentalListingRepository) {
        this(rentalListingRepository, null);
    }

    @Autowired
    public RentalListingPersistenceService(RentalListingRepository rentalListingRepository,
                                           PlatformTransactionManager transactionManager) {
        this.rentalListingRepository = rentalListingRepository;
        if (transactionManager != null) {
            TransactionTemplate template = new TransactionTemplate(transactionManager);
            template.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
            this.requiresNewTxTemplate = template;
        } else {
            this.requiresNewTxTemplate = null;
        }
        this.lockStripes = new ReentrantLock[STRIPE_COUNT];
        for (int i = 0; i < STRIPE_COUNT; i++) {
            this.lockStripes[i] = new ReentrantLock();
        }
    }

    /**
     * Deduplicates incoming DTOs by listing ID and persists or updates each row atomically.
     */
    public void upsertListings(List<RentalListingDto> listings) {
        if (listings == null || listings.isEmpty()) {
            return;
        }

        // Intra-batch deduplication: preserve encounter order per unique ID
        Map<String, RentalListingDto> uniqueById = new LinkedHashMap<>();
        for (RentalListingDto dto : listings) {
            if (dto == null || dto.getId() == null || dto.getId().trim().isEmpty()) {
                continue;
            }
            uniqueById.putIfAbsent(dto.getId().trim(), dto);
        }

        for (Map.Entry<String, RentalListingDto> entry : uniqueById.entrySet()) {
            upsertSingleListing(entry.getKey(), entry.getValue());
        }
    }

    private void upsertSingleListing(String id, RentalListingDto dto) {
        ReentrantLock stripeLock = lockStripes[Math.floorMod(id.hashCode(), STRIPE_COUNT)];
        stripeLock.lock();
        try {
            boolean wasInsertAttempt = false;
            try {
                wasInsertAttempt = executeUpsertInTx(id, dto);
            } catch (DataIntegrityViolationException ex) {
                // Only recover if an insert collided with a concurrent external writer committing the same primary key
                if (!wasInsertAttempt || !retryUpdateIfPresent(id, dto)) {
                    log.error("Persistence constraint error for listing id='{}': {}", id, ex.getMessage());
                    throw ex;
                }
            }
        } finally {
            stripeLock.unlock();
        }
    }

    private boolean executeUpsertInTx(String id, RentalListingDto dto) {
        if (requiresNewTxTemplate != null) {
            Boolean inserted = requiresNewTxTemplate.execute(status -> upsertRow(id, dto));
            return Boolean.TRUE.equals(inserted);
        }
        return upsertRow(id, dto);
    }

    private boolean retryUpdateIfPresent(String id, RentalListingDto dto) {
        if (requiresNewTxTemplate != null) {
            Boolean updated = requiresNewTxTemplate.execute(status -> updateExistingIfPresent(id, dto));
            return Boolean.TRUE.equals(updated);
        }
        return updateExistingIfPresent(id, dto);
    }

    private boolean updateExistingIfPresent(String id, RentalListingDto dto) {
        Optional<RentalListingEntity> existingOpt = rentalListingRepository.findById(id);
        if (existingOpt.isEmpty()) {
            return false;
        }
        RentalListingEntity entity = existingOpt.get();
        applyDtoToEntity(dto, entity, false);
        rentalListingRepository.saveAndFlush(entity);
        return true;
    }

    private boolean upsertRow(String id, RentalListingDto dto) {
        Optional<RentalListingEntity> existingOpt = rentalListingRepository.findById(id);
        if (existingOpt.isPresent()) {
            RentalListingEntity existing = existingOpt.get();
            applyDtoToEntity(dto, existing, false);
            rentalListingRepository.saveAndFlush(existing);
            return false;
        } else {
            RentalListingEntity created = new RentalListingEntity();
            created.setId(id);
            created.setCreatedAt(Instant.now());
            applyDtoToEntity(dto, created, true);
            rentalListingRepository.saveAndFlush(created);
            return true;
        }
    }

    private void applyDtoToEntity(RentalListingDto dto, RentalListingEntity entity, boolean isNew) {
        // Keep title assignment unconditional so database NOT NULL constraint remains enforced
        entity.setTitle(dto.getTitle());

        if (isNew || hasText(dto.getSourceUrl())) {
            entity.setSourceUrl(dto.getSourceUrl());
        }
        if (isNew || hasText(dto.getSnippet())) {
            entity.setSnippet(dto.getSnippet());
        }

        if (dto.getSourcePlatform() != null) {
            entity.setSourcePlatform(dto.getSourcePlatform());
        }
        if (dto.getLocality() != null) {
            entity.setLocality(dto.getLocality());
        }
        if (dto.getSubLocality() != null) {
            entity.setSubLocality(dto.getSubLocality());
        }
        if (dto.getCity() != null) {
            entity.setCity(dto.getCity());
        }
        if (dto.getRentAmount() != null) {
            entity.setRentAmount(dto.getRentAmount());
        }
        if (dto.getDepositAmount() != null) {
            entity.setDepositAmount(dto.getDepositAmount());
        }
        if (dto.getBhk() != null) {
            entity.setBhk(dto.getBhk());
        }
        if (dto.getPropertyType() != null) {
            entity.setPropertyType(dto.getPropertyType());
        }
        if (dto.getCarpetAreaSqft() != null) {
            entity.setCarpetAreaSqft(dto.getCarpetAreaSqft());
        }
        if (dto.getFurnishing() != null) {
            entity.setFurnishing(dto.getFurnishing());
        }
        if (dto.getBathrooms() != null) {
            entity.setBathrooms(dto.getBathrooms());
        }
        if (dto.getImageUrl() != null) {
            entity.setImageUrl(dto.getImageUrl());
        }

        applyPricePerSqft(dto, entity);
        applyExtractionProvenance(dto, entity, isNew);
        applyFairnessFields(dto, entity, isNew);
    }

    private void applyPricePerSqft(RentalListingDto dto, RentalListingEntity entity) {
        Integer effectiveRent = entity.getRentAmount();
        Integer effectiveArea = entity.getCarpetAreaSqft();
        if (effectiveRent != null && effectiveRent > 0 && effectiveArea != null && effectiveArea > 0) {
            double computedPps = ((double) effectiveRent) / effectiveArea;
            entity.setPricePerSqft(Math.round(computedPps * 100.0) / 100.0);
        } else if (dto.getPricePerSqft() != null) {
            entity.setPricePerSqft(dto.getPricePerSqft());
        }
    }

    private void applyExtractionProvenance(RentalListingDto dto, RentalListingEntity entity, boolean isNew) {
        if (dto.getRetrievalTimestamp() != null) {
            entity.setRetrievalTimestamp(dto.getRetrievalTimestamp());
        }

        if (isNew) {
            entity.setPriceExplicitlyExtracted(dto.getPriceExplicitlyExtracted());
            entity.setAreaExplicitlyExtracted(dto.getAreaExplicitlyExtracted());
            entity.setExtractionStatus(dto.getExtractionStatus());
            return;
        }

        // Preserve extraction flags for retained values; only update from explicit incoming values when supplied
        if (dto.getRentAmount() != null && dto.getPriceExplicitlyExtracted() != null) {
            entity.setPriceExplicitlyExtracted(dto.getPriceExplicitlyExtracted());
        } else if (entity.getPriceExplicitlyExtracted() == null && dto.getPriceExplicitlyExtracted() != null) {
            entity.setPriceExplicitlyExtracted(dto.getPriceExplicitlyExtracted());
        }

        if (dto.getCarpetAreaSqft() != null && dto.getAreaExplicitlyExtracted() != null) {
            entity.setAreaExplicitlyExtracted(dto.getAreaExplicitlyExtracted());
        } else if (entity.getAreaExplicitlyExtracted() == null && dto.getAreaExplicitlyExtracted() != null) {
            entity.setAreaExplicitlyExtracted(dto.getAreaExplicitlyExtracted());
        }

        if (entity.getExtractionStatus() != null || dto.getExtractionStatus() != null) {
            entity.setExtractionStatus(resolveExtractionStatus(
                    entity.getExtractionStatus(),
                    dto.getExtractionStatus(),
                    entity.getPriceExplicitlyExtracted(),
                    entity.getAreaExplicitlyExtracted()
            ));
        }
    }

    private String resolveExtractionStatus(String existingStatus,
                                           String incomingStatus,
                                           Boolean priceExplicit,
                                           Boolean areaExplicit) {
        String derivedFromExplicit = null;
        if (Boolean.TRUE.equals(priceExplicit) && Boolean.TRUE.equals(areaExplicit)) {
            derivedFromExplicit = "COMPLETE";
        } else if (Boolean.TRUE.equals(priceExplicit)) {
            derivedFromExplicit = "PARTIAL";
        }

        String best = higherExtractionStatus(existingStatus, incomingStatus);
        return higherExtractionStatus(best, derivedFromExplicit);
    }

    private String higherExtractionStatus(String first, String second) {
        return extractionStatusRank(second) > extractionStatusRank(first) ? second : first;
    }

    private int extractionStatusRank(String status) {
        if ("COMPLETE".equals(status)) return 3;
        if ("PARTIAL".equals(status)) return 2;
        if ("MINIMAL".equals(status)) return 1;
        return 0;
    }

    private void applyFairnessFields(RentalListingDto dto, RentalListingEntity entity, boolean isNew) {
        if (isNew) {
            if (dto.getFairnessScore() != null) entity.setFairnessScore(dto.getFairnessScore());
            if (dto.getFairnessCategory() != null) entity.setFairnessCategory(dto.getFairnessCategory());
            if (dto.getVariancePercentage() != null) entity.setVariancePercentage(dto.getVariancePercentage());
            if (dto.getConfidenceScore() != null) entity.setConfidenceScore(dto.getConfidenceScore());
            if (dto.getComparableCount() != null) entity.setComparableCount(dto.getComparableCount());
            if (dto.getFairnessExplanation() != null) entity.setFairnessExplanation(dto.getFairnessExplanation());
            if (dto.getIsStatisticalOutlier() != null) entity.setIsStatisticalOutlier(dto.getIsStatisticalOutlier());
            if (dto.getFairnessAnalysisPerformed() != null) entity.setFairnessAnalysisPerformed(dto.getFairnessAnalysisPerformed());
            return;
        }

        if (isExplicitZeroComparableResult(dto)) {
            entity.setFairnessScore(null);
            entity.setFairnessCategory(null);
            entity.setVariancePercentage(null);
            entity.setComparableCount(0);
            if (dto.getConfidenceScore() != null) {
                entity.setConfidenceScore(dto.getConfidenceScore());
            }
            entity.setFairnessExplanation(dto.getFairnessExplanation());
            entity.setIsStatisticalOutlier(Boolean.TRUE.equals(dto.getIsStatisticalOutlier()));
            entity.setFairnessAnalysisPerformed(false);
            return;
        }

        boolean completedFairnessUpdate = isExplicitCompletedFairnessAnalysis(dto);
        if (dto.getFairnessScore() != null) {
            entity.setFairnessScore(dto.getFairnessScore());
        }
        if (dto.getFairnessCategory() != null) {
            entity.setFairnessCategory(dto.getFairnessCategory());
        }
        if (dto.getVariancePercentage() != null) {
            entity.setVariancePercentage(dto.getVariancePercentage());
        }
        if (dto.getConfidenceScore() != null) {
            entity.setConfidenceScore(dto.getConfidenceScore());
        }
        if (dto.getComparableCount() != null) {
            entity.setComparableCount(dto.getComparableCount());
        }
        if (dto.getFairnessExplanation() != null) {
            entity.setFairnessExplanation(dto.getFairnessExplanation());
        }

        if (dto.getIsStatisticalOutlier() != null) {
            if (completedFairnessUpdate || Boolean.TRUE.equals(dto.getIsStatisticalOutlier()) || entity.getIsStatisticalOutlier() == null) {
                entity.setIsStatisticalOutlier(dto.getIsStatisticalOutlier());
            }
        }
        if (dto.getFairnessAnalysisPerformed() != null) {
            if (completedFairnessUpdate || entity.getFairnessAnalysisPerformed() == null) {
                entity.setFairnessAnalysisPerformed(dto.getFairnessAnalysisPerformed());
            }
        }
    }

    private boolean isExplicitCompletedFairnessAnalysis(RentalListingDto dto) {
        return Boolean.TRUE.equals(dto.getFairnessAnalysisPerformed());
    }

    private boolean isExplicitZeroComparableResult(RentalListingDto dto) {
        return Boolean.FALSE.equals(dto.getFairnessAnalysisPerformed())
                && dto.getComparableCount() != null
                && dto.getComparableCount() == 0
                && dto.getFairnessScore() == null
                && dto.getFairnessCategory() == null
                && dto.getVariancePercentage() == null
                && hasText(dto.getFairnessExplanation());
    }

    private boolean hasText(String value) {
        return value != null && !value.trim().isEmpty();
    }
}
