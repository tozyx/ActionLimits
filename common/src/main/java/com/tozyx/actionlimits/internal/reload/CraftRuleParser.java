package com.tozyx.actionlimits.internal.reload;

import com.google.gson.JsonParseException;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import com.tozyx.actionlimits.api.craft.AutomationPolicy;
import com.tozyx.actionlimits.api.craft.CountUnit;
import com.tozyx.actionlimits.api.craft.CraftLimitRule;
import com.tozyx.actionlimits.api.craft.matcher.RecipeMatcher;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;

import java.io.IOException;
import java.io.Reader;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Decodes the winning resource for each crafting rule without touching live server state. */
public final class CraftRuleParser {
    private static final String DIRECTORY = "crafting_limits";
    public static final FileToIdConverter FILES = FileToIdConverter.json(DIRECTORY);

    private CraftRuleParser() {}

    /** Accepts the file-keyed map returned by FILES.listMatchingResources. */
    public static List<CraftLimitRule> parseAll(Map<ResourceLocation, Resource> resources) {
        var rules = new ArrayList<CraftLimitRule>(resources.size());
        for (var entry : resources.entrySet()) {
            try (var reader = entry.getValue().openAsReader()) {
                rules.add(parse(entry.getKey(), reader));
            } catch (IOException e) {
                throw new JsonParseException("Cannot read crafting rule " + entry.getKey(), e);
            }
        }
        return List.copyOf(rules);
    }

    /** The caller owns the reader. File IDs include the directory and .json extension. */
    public static CraftLimitRule parse(ResourceLocation file, Reader source) {
        String path = file.getPath();
        if (!path.startsWith(DIRECTORY + "/") || !path.endsWith(".json")
                || path.length() <= DIRECTORY.length() + 1 + ".json".length()) {
            throw new JsonParseException("Invalid crafting rule path: " + file);
        }
        var json = new JsonReader(source);
        try {
            Set<String> seen = new HashSet<>();
            RecipeMatcher matcher = null;
            Integer limit = null;
            CountUnit unit = CountUnit.CRAFTS;
            AutomationPolicy automation = AutomationPolicy.DENY;
            json.beginObject();
            while (json.hasNext()) {
                String key = json.nextName();
                if (!seen.add(key)) {
                    throw new IllegalArgumentException("Duplicate field " + key);
                }
                switch (key) {
                    case "recipes" -> matcher = readRecipes(json);
                    case "limit" -> limit = readLimit(json);
                    case "count_unit" -> unit = switch (readString(json).toLowerCase(Locale.ROOT)) {
                        case "crafts" -> CountUnit.CRAFTS;
                        case "items" -> CountUnit.ITEMS;
                        default -> throw new IllegalArgumentException("Expected crafts or items");
                    };
                    case "automation" -> automation = switch (readString(json).toLowerCase(Locale.ROOT)) {
                        case "deny" -> AutomationPolicy.DENY;
                        case "ignore" -> AutomationPolicy.IGNORE;
                        default -> throw new IllegalArgumentException("Expected deny or ignore");
                    };
                    default -> throw new IllegalArgumentException("Unknown field " + key);
                }
            }
            json.endObject();
            if (json.peek() != JsonToken.END_DOCUMENT) {
                throw new IllegalArgumentException("Unexpected trailing data");
            }
            if (matcher == null || limit == null) {
                throw new IllegalArgumentException("Missing required field " + (matcher == null ? "recipes" : "limit"));
            }
            return new CraftLimitRule(FILES.fileToId(file), matcher, unit, limit, automation);
        } catch (IOException | IllegalStateException | IllegalArgumentException e) {
            String location = e instanceof IllegalArgumentException ? json.getPreviousPath() : json.getPath();
            throw new JsonParseException("Invalid crafting rule " + file + " at " + location
                    + ": " + e.getMessage(), e);
        }
    }

    private static String readString(JsonReader json) throws IOException {
        if (json.peek() != JsonToken.STRING) {
            throw new IllegalArgumentException("Expected a string");
        }
        return json.nextString();
    }

    private static RecipeMatcher readRecipes(JsonReader json) throws IOException {
        Set<ResourceLocation> ids = new HashSet<>();
        json.beginArray();
        while (json.hasNext()) {
            String value = readString(json);
            ResourceLocation id = ResourceLocation.tryParse(value);
            if (id == null || value.indexOf(':') <= 0 || id.getPath().isEmpty()) {
                throw new IllegalArgumentException("Expected namespace:path, got " + value);
            }
            if (!ids.add(id)) {
                throw new IllegalArgumentException("Duplicate recipe ID: " + id);
            }
        }
        json.endArray();
        return new RecipeMatcher(ids);
    }

    private static int readLimit(JsonReader json) throws IOException {
        if (json.peek() == JsonToken.NUMBER) {
            try {
                int value = new BigDecimal(json.nextString()).intValueExact();
                if (value >= 0) {
                    return value;
                }
            } catch (ArithmeticException | NumberFormatException e) {
                throw new IllegalArgumentException("Expected an integer in 0..2147483647", e);
            }
        }
        throw new IllegalArgumentException("Expected an integer in 0..2147483647");
    }
}
