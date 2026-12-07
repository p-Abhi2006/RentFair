package com.rentfair;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rentfair.client.SerpApiClient;
import com.rentfair.client.dto.SerpApiResponse;
import com.rentfair.dto.LocationComparisonRequest;
import com.rentfair.dto.MarketBaselineDto;
import com.rentfair.model.RentalListingEntity;
import com.rentfair.repository.RentalListingRepository;
import com.rentfair.service.MarketBaselineService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "rentfair.rate-limit.enabled=false"
})
class RentalSearchValidationAndWildcardTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private RentalListingRepository rentalListingRepository;

    @Autowired
    private MarketBaselineService marketBaselineService;

    @MockBean
    private SerpApiClient serpApiClient;

    @BeforeEach
    void setUp() {
        rentalListingRepository.deleteAll();
    }

    @Test
    @DisplayName("Rental search rejects overlong strings, wildcard-only locations, and invalid area bounds with 400")
    void rentalSearchRejectsOverlongAndInvalidInputs() throws Exception {
        mockMvc.perform(get("/api/rentals/search").param("location", "a".repeat(101)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("INVALID_PARAMETERS"));

        mockMvc.perform(get("/api/rentals/search").param("location", "Whitefield").param("bhk", "b".repeat(21)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("INVALID_PARAMETERS"));

        mockMvc.perform(get("/api/rentals/search").param("location", "Whitefield").param("propertyType", "p".repeat(51)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("INVALID_PARAMETERS"));

        mockMvc.perform(get("/api/rentals/search").param("location", "Whitefield").param("furnishing", "f".repeat(51)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("INVALID_PARAMETERS"));

        mockMvc.perform(get("/api/rentals/search").param("location", "Whitefield").param("sortBy", "s".repeat(51)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("INVALID_PARAMETERS"));

        mockMvc.perform(get("/api/rentals/search").param("location", "%%%"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("INVALID_PARAMETERS"));

        mockMvc.perform(get("/api/rentals/search").param("location", "___"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("INVALID_PARAMETERS"));

        mockMvc.perform(get("/api/rentals/search").param("location", "Whitefield").param("minArea", "-1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("INVALID_PARAMETERS"));

        mockMvc.perform(get("/api/rentals/search").param("location", "Whitefield").param("minArea", "2000").param("maxArea", "1000"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("INVALID_PARAMETERS"));

        verifyNoInteractions(serpApiClient);
    }

    @Test
    @DisplayName("Compare and listing lookup endpoints enforce ID length and list size limits")
    void compareAndGetByIdEnforceBounds() throws Exception {
        String tooManyIds = IntStream.range(0, 26)
                .mapToObj(i -> "id-" + i)
                .collect(Collectors.joining(","));

        mockMvc.perform(get("/api/v1/rentals/compare").param("ids", tooManyIds))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("INVALID_PARAMETERS"));

        mockMvc.perform(get("/api/v1/rentals/compare").param("ids", "x".repeat(65)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("INVALID_PARAMETERS"));

        mockMvc.perform(get("/api/v1/rentals/" + "x".repeat(65)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("INVALID_PARAMETERS"));
    }

    @Test
    @DisplayName("Market comparison validates bean constraints, overlong inputs, and wildcard-only locations")
    void marketComparisonRejectsOverlongAndWildcardInputs() throws Exception {
        LocationComparisonRequest overlongLocationReq = new LocationComparisonRequest(
                List.of("a".repeat(101), "Whitefield"), 2, "all", "all", 800, 1200
        );
        mockMvc.perform(post("/api/v1/market-comparison")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(overlongLocationReq)))
                .andExpect(status().isBadRequest());

        LocationComparisonRequest overlongPropertyTypeReq = new LocationComparisonRequest(
                List.of("Whitefield", "Indiranagar"), 2, "p".repeat(51), "all", 800, 1200
        );
        mockMvc.perform(post("/api/v1/market-comparison")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(overlongPropertyTypeReq)))
                .andExpect(status().isBadRequest());

        LocationComparisonRequest wildcardLocationReq = new LocationComparisonRequest(
                List.of("%%%", "Whitefield"), 2, "all", "all", 800, 1200
        );
        mockMvc.perform(post("/api/v1/market-comparison")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(wildcardLocationReq)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("INVALID_PARAMETERS"));

        mockMvc.perform(get("/api/v1/market-comparison")
                        .param("locations", "Whitefield," + "b".repeat(101)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("INVALID_PARAMETERS"));

        mockMvc.perform(get("/api/v1/market-comparison")
                        .param("locations", "Whitefield,Indiranagar")
                        .param("bhk", "25"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("INVALID_PARAMETERS"));

        verifyNoInteractions(serpApiClient);
    }

    @Test
    @DisplayName("Market baseline escapes SQL LIKE wildcards while preserving legitimate partial locality matching")
    void marketBaselineEscapesWildcardsAndPreservesPartialMatching() throws Exception {
        rentalListingRepository.save(createEntity("id-wf-1", "Whitefield", 35000, 2));
        rentalListingRepository.save(createEntity("id-sec-a4", "SectorA4", 42000, 2));
        rentalListingRepository.save(createEntity("id-sec-4", "Sector_4", 48000, 2));

        // Wildcard-only query must fail with HTTP 400
        mockMvc.perform(get("/api/v1/market-baseline").param("locality", "%"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("INVALID_PARAMETERS"));

        mockMvc.perform(get("/api/v1/market-baseline").param("locality", "a".repeat(101)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("INVALID_PARAMETERS"));

        // '%' with alphanumeric prefix must NOT act as SQL wildcard matching "Whitefield"
        MarketBaselineDto escapedPercent = marketBaselineService.getBaseline("White%", 2);
        assertThat(escapedPercent.getSampleSize()).isZero();

        // '_' inside query must match literal 'Sector_4' only, NOT 'SectorA4' via single-char wildcard
        MarketBaselineDto underscoreMatch = marketBaselineService.getBaseline("Sector_4", 2);
        assertThat(underscoreMatch.getSampleSize()).isEqualTo(1);
        assertThat(underscoreMatch.getMedianRent()).isEqualTo(48000);

        // Legitimate locality + city still matches persisted 'Whitefield' partial locality
        MarketBaselineDto validBaseline = marketBaselineService.getBaseline("Whitefield, Bangalore", 2);
        assertThat(validBaseline.getSampleSize()).isEqualTo(1);
        assertThat(validBaseline.getMedianRent()).isEqualTo(35000);
    }

    @Test
    @DisplayName("Valid bounded rental search request still succeeds cleanly")
    void validBoundedSearchStillSucceeds() throws Exception {
        Mockito.when(serpApiClient.search(anyString())).thenReturn(new SerpApiResponse());

        mockMvc.perform(get("/api/rentals/search")
                        .param("location", "Whitefield, Bangalore")
                        .param("bhk", "2")
                        .param("propertyType", "APARTMENT")
                        .param("minRent", "20000")
                        .param("maxRent", "60000")
                        .param("minArea", "800")
                        .param("maxArea", "1600")
                        .param("furnishing", "SEMI_FURNISHED"))
                .andExpect(status().isOk());
    }

    private RentalListingEntity createEntity(String id, String locality, int rent, int bhk) {
        RentalListingEntity entity = new RentalListingEntity();
        entity.setId(id);
        entity.setTitle(bhk + " BHK Flat in " + locality);
        entity.setLocality(locality);
        entity.setCity("Bangalore");
        entity.setRentAmount(rent);
        entity.setBhk(bhk);
        entity.setCarpetAreaSqft(1000);
        entity.setCreatedAt(Instant.now());
        return entity;
    }
}
