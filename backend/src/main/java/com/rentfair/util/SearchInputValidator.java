package com.rentfair.util;

import com.rentfair.exception.InvalidSearchParameterException;

import java.util.List;

/**
 * Shared validation and SQL LIKE escaping utilities matching database schema bounds.
 */
public final class SearchInputValidator {

    public static final int MAX_LOCATION_LENGTH = 100;
    public static final int MAX_BHK_LENGTH = 20;
    public static final int MAX_PROPERTY_TYPE_LENGTH = 50;
    public static final int MAX_FURNISHING_LENGTH = 50;
    public static final int MAX_SORT_BY_LENGTH = 50;
    public static final int MAX_LISTING_ID_LENGTH = 64;
    public static final int MAX_COMPARE_IDS = 25;
    public static final int MAX_BHK_COUNT = 20;
    public static final int MAX_RENT = 100_000_000;
    public static final int MAX_AREA_SQFT = 1_000_000;

    private SearchInputValidator() {
    }

    public static String validateLocation(String location, String fieldName) {
        if (location == null || location.trim().isEmpty()) {
            throw new InvalidSearchParameterException(fieldName + " must not be blank.");
        }
        String trimmed = location.trim();
        rejectControlChars(trimmed, fieldName);
        if (trimmed.length() > MAX_LOCATION_LENGTH) {
            throw new InvalidSearchParameterException(
                    fieldName + " must not exceed " + MAX_LOCATION_LENGTH + " characters.");
        }
        if (!containsAlphanumeric(trimmed)) {
            throw new InvalidSearchParameterException(
                    fieldName + " must contain at least one alphanumeric character.");
        }
        return trimmed;
    }

    public static String validateMaxLength(String value, int maxLength, String fieldName) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        rejectControlChars(trimmed, fieldName);
        if (trimmed.length() > maxLength) {
            throw new InvalidSearchParameterException(
                    fieldName + " must not exceed " + maxLength + " characters.");
        }
        return trimmed;
    }

    public static void validateBhk(Integer bhk) {
        if (bhk == null) {
            return;
        }
        if (bhk < 0 || bhk > MAX_BHK_COUNT) {
            throw new InvalidSearchParameterException(
                    "bhk must be between 0 and " + MAX_BHK_COUNT + ".");
        }
    }

    public static void validateNumericBounds(Integer min, Integer max, int maxAllowed, String minName, String maxName) {
        if (min != null) {
            if (min < 0) {
                throw new InvalidSearchParameterException(minName + " must be a positive number.");
            }
            if (min > maxAllowed) {
                throw new InvalidSearchParameterException(minName + " must not exceed " + maxAllowed + ".");
            }
        }
        if (max != null) {
            if (max < 0) {
                throw new InvalidSearchParameterException(maxName + " must be a positive number.");
            }
            if (max > maxAllowed) {
                throw new InvalidSearchParameterException(maxName + " must not exceed " + maxAllowed + ".");
            }
        }
        if (min != null && max != null && min > max) {
            throw new InvalidSearchParameterException(minName + " cannot be greater than " + maxName + ".");
        }
    }

    public static String validateListingId(String id) {
        if (id == null || id.trim().isEmpty()) {
            throw new InvalidSearchParameterException("Listing ID must not be blank.");
        }
        String trimmed = id.trim();
        rejectControlChars(trimmed, "id");
        if (trimmed.length() > MAX_LISTING_ID_LENGTH) {
            throw new InvalidSearchParameterException(
                    "Listing ID must not exceed " + MAX_LISTING_ID_LENGTH + " characters.");
        }
        return trimmed;
    }

    public static List<String> validateListingIdList(List<String> ids) {
        if (ids == null) {
            return List.of();
        }
        if (ids.size() > MAX_COMPARE_IDS) {
            throw new InvalidSearchParameterException(
                    "Cannot compare more than " + MAX_COMPARE_IDS + " listing IDs at once.");
        }
        return ids.stream().map(SearchInputValidator::validateListingId).toList();
    }

    /**
     * Escapes SQL LIKE special characters ({@code !}, {@code %}, {@code _}) using {@code !}
     * as the escape character, matching {@code ESCAPE '!'} in JPQL queries.
     */
    public static String escapeLikePattern(String input) {
        if (input == null || input.isEmpty()) {
            return input;
        }
        StringBuilder sb = new StringBuilder(input.length());
        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);
            if (c == '!' || c == '%' || c == '_') {
                sb.append('!').append(c);
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    private static boolean containsAlphanumeric(String value) {
        for (int i = 0; i < value.length(); i++) {
            if (Character.isLetterOrDigit(value.charAt(i))) {
                return true;
            }
        }
        return false;
    }

    private static void rejectControlChars(String value, String fieldName) {
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c < 0x20 || c == 0x7F) {
                throw new InvalidSearchParameterException(fieldName + " contains invalid control characters.");
            }
        }
    }
}
