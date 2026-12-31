package com.dhandhawala.listing;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/**
 * Deterministic local smart listing generator. No external AI model
 * is called and no keys are needed: category rules, pack-size
 * extraction from the product name, and copy templates turn a bare
 * product name into editable store-page text. It is the always-on
 * fallback behind ListingSuggestionProvider, so an external AI
 * provider can take over later without changing callers, and if it
 * ever fails this generator still answers.
 */
@Component
public class LocalSmartListingProvider implements ListingSuggestionProvider {

    /** One category rule: keywords in the name pick the shelf. */
    private record CategoryRule(String category, String benefit,
                                List<String> keywords) {
    }

    private static final List<CategoryRule> RULES = List.of(
            new CategoryRule("Dairy and Eggs",
                    "fresh and ready for daily use",
                    List.of("milk", "paneer", "curd", "dahi", "butter",
                            "cheese", "egg", "eggs")),
            new CategoryRule("Beverages",
                    "a refreshing pick for any time of day",
                    List.of("tea", "chai", "coffee", "juice", "cola",
                            "soda", "drink", "lassi")),
            new CategoryRule("Snacks",
                    "perfect for tea time and small cravings",
                    List.of("biscuit", "biscuits", "chips", "namkeen",
                            "chocolate", "cookies", "snack", "bhujia")),
            new CategoryRule("Personal Care",
                    "gentle daily care for the whole family",
                    List.of("shampoo", "soap", "toothpaste", "face wash",
                            "lotion", "cream", "hair oil", "sanitizer")),
            new CategoryRule("Household",
                    "keeps your home clean with less effort",
                    List.of("detergent", "cleaner", "dishwash", "phenyl",
                            "tissue", "napkin", "garbage")),
            new CategoryRule("Electronics",
                    "reliable everyday tech, ready to use",
                    List.of("charger", "cable", "earphone", "earbuds",
                            "bulb", "battery", "adapter")),
            new CategoryRule("Fashion",
                    "comfortable everyday wear with a neat finish",
                    List.of("shirt", "tshirt", "t-shirt", "kurta",
                            "saree", "jeans", "shoes", "slipper")),
            new CategoryRule("Grocery and Staples",
                    "a daily kitchen essential for every home",
                    List.of("atta", "rice", "dal", "sugar", "salt",
                            "oil", "ghee", "flour", "maida", "besan",
                            "masala", "spice", "wheat", "poha", "suji")));

    private static final CategoryRule DEFAULT_RULE = new CategoryRule(
            "General Store", "quality checked and ready to use", List.of());

    private static final Pattern PACK_SIZE = Pattern.compile(
            "(\\d+(?:\\.\\d+)?)\\s*(kg|g|gm|grams?|ml|l|litres?|liters?|pcs|pieces?|pack)\\b",
            Pattern.CASE_INSENSITIVE);

    private static final Set<String> TAG_STOP_WORDS = Set.of(
            "the", "and", "for", "with", "pack", "pcs", "piece", "pieces");

    @Override
    public String name() {
        return "local-smart";
    }

    @Override
    public boolean isConfigured() {
        return true;
    }

    @Override
    public SmartListingSuggestion suggest(SmartListingRequest request) {
        String productName = request.name().trim().replaceAll("\\s+", " ");
        String lowerName = productName.toLowerCase(Locale.ROOT);
        CategoryRule rule = RULES.stream()
                .filter(candidate -> candidate.keywords().stream()
                        .anyMatch(lowerName::contains))
                .findFirst()
                .orElse(DEFAULT_RULE);
        String category = request.category() != null
                && !request.category().isBlank()
                ? request.category().trim()
                : rule.category();
        String unitLabel = request.unitLabel() != null
                && !request.unitLabel().isBlank()
                ? request.unitLabel().trim()
                : packSizeFromName(productName);
        String description = productName + " - " + rule.benefit()
                + ". Order from our store and get it with your daily needs.";
        String offerText = request.pricePaise() != null
                ? "Special price " + formatPaise(request.pricePaise())
                        + " - order today from our store."
                : "Order today from our store.";
        return new SmartListingSuggestion(description, category, unitLabel,
                tags(productName, category), offerText, name());
    }

    /** "Atta 10kg" carries its pack size in the name; reuse it. */
    private String packSizeFromName(String productName) {
        Matcher matcher = PACK_SIZE.matcher(productName);
        if (!matcher.find()) {
            return "1 pc";
        }
        String unit = matcher.group(2).toLowerCase(Locale.ROOT);
        unit = switch (unit) {
            case "gm", "gram", "grams" -> "g";
            case "litre", "litres", "liter", "liters" -> "L";
            case "piece", "pieces" -> "pcs";
            default -> unit;
        };
        return matcher.group(1) + " " + unit;
    }

    private List<String> tags(String productName, String category) {
        Set<String> tags = new LinkedHashSet<>();
        for (String token : productName.toLowerCase(Locale.ROOT)
                .split("[^a-z0-9]+")) {
            if (token.length() > 2 && !TAG_STOP_WORDS.contains(token)
                    && !token.matches("\\d+.*")) {
                tags.add(token);
            }
        }
        tags.add(category.toLowerCase(Locale.ROOT));
        return new ArrayList<>(tags).subList(0, Math.min(6, tags.size()));
    }

    private String formatPaise(long paise) {
        long rupees = paise / 100;
        long remainder = paise % 100;
        return remainder == 0
                ? "₹" + rupees
                : "₹" + rupees + "." + String.format("%02d", remainder);
    }
}
