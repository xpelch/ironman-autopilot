package com.ironmanautopilot.state;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;

public final class BankCacheStore {
    static final String KEY = "bankCache";
    private static final String ITEMS = "items";
    private static final String LAST_SYNC_EPOCH_MS = "lastSyncEpochMs";

    private final ProfileJson profileJson;

    public BankCacheStore(ProfileStorage storage, Gson baseGson) {
        profileJson = new ProfileJson(storage, baseGson);
    }

    public BankSnapshot load() {
        return profileJson.load(KEY, BankCacheStore::decode).orElseGet(BankSnapshot::empty);
    }

    public void save(BankSnapshot snapshot) {
        JsonObject items = new JsonObject();
        snapshot.getItems().forEach((itemId, quantity) -> items.addProperty(itemId.toString(), quantity));

        JsonObject value = new JsonObject();
        value.add(ITEMS, items);
        value.addProperty(LAST_SYNC_EPOCH_MS, snapshot.getLastSyncEpochMs());
        profileJson.save(KEY, value);
    }

    public void clear() {
        profileJson.clear(KEY);
    }

    private static BankSnapshot decode(JsonObject value) {
        JsonElement itemEntries = value.get(ITEMS);
        if (itemEntries == null || !itemEntries.isJsonObject()) {
            throw new JsonParseException("Expected a bank item object");
        }

        Map<Integer, Integer> items = new HashMap<>();

        try {
            for (Map.Entry<String, JsonElement> entry : itemEntries.getAsJsonObject().entrySet()) {
                int itemId = Integer.parseInt(entry.getKey());
                if (!Integer.toString(itemId).equals(entry.getKey())) {
                    throw new JsonParseException("Expected a decimal item ID");
                }

                int quantity = number(entry.getValue()).intValueExact();
                items.put(itemId, quantity);
            }

            long lastSyncEpochMs = number(value.get(LAST_SYNC_EPOCH_MS)).longValueExact();
            return new BankSnapshot(items, lastSyncEpochMs);
        } catch (ArithmeticException exception) {
            throw new JsonParseException("Expected an integer within bounds", exception);
        }
    }

    private static BigDecimal number(JsonElement value) {
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) {
            throw new JsonParseException("Expected a number");
        }

        return value.getAsBigDecimal();
    }
}
