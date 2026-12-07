package com.rentfair.dto;

import com.rentfair.util.SearchInputValidator;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public class LocationComparisonRequest {

    @NotNull(message = "Locations list must be provided.")
    private List<@Size(max = SearchInputValidator.MAX_LOCATION_LENGTH, message = "location must not exceed 100 characters") String> locations;

    @Min(value = 0, message = "bhk must be non-negative")
    @Max(value = SearchInputValidator.MAX_BHK_COUNT, message = "bhk must not exceed 20")
    private Integer bhk;

    @Size(max = SearchInputValidator.MAX_PROPERTY_TYPE_LENGTH, message = "propertyType must not exceed 50 characters")
    private String propertyType;

    @Size(max = SearchInputValidator.MAX_FURNISHING_LENGTH, message = "furnishing must not exceed 50 characters")
    private String furnishing;

    @Min(value = 0, message = "minArea must be non-negative")
    @Max(value = SearchInputValidator.MAX_AREA_SQFT, message = "minArea exceeds maximum allowed value")
    private Integer minArea;

    @Min(value = 0, message = "maxArea must be non-negative")
    @Max(value = SearchInputValidator.MAX_AREA_SQFT, message = "maxArea exceeds maximum allowed value")
    private Integer maxArea;

    public LocationComparisonRequest() {}

    public LocationComparisonRequest(List<String> locations, Integer bhk, String propertyType,
                                     String furnishing, Integer minArea, Integer maxArea) {
        this.locations = locations;
        this.bhk = bhk;
        this.propertyType = propertyType;
        this.furnishing = furnishing;
        this.minArea = minArea;
        this.maxArea = maxArea;
    }

    public List<String> getLocations() {
        return locations;
    }

    public void setLocations(List<String> locations) {
        this.locations = locations;
    }

    public Integer getBhk() {
        return bhk;
    }

    public void setBhk(Integer bhk) {
        this.bhk = bhk;
    }

    public String getPropertyType() {
        return propertyType;
    }

    public void setPropertyType(String propertyType) {
        this.propertyType = propertyType;
    }

    public String getFurnishing() {
        return furnishing;
    }

    public void setFurnishing(String furnishing) {
        this.furnishing = furnishing;
    }

    public Integer getMinArea() {
        return minArea;
    }

    public void setMinArea(Integer minArea) {
        this.minArea = minArea;
    }

    public Integer getMaxArea() {
        return maxArea;
    }

    public void setMaxArea(Integer maxArea) {
        this.maxArea = maxArea;
    }
}
