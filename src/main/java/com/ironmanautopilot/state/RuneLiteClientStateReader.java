package com.ironmanautopilot.state;

import com.google.inject.Inject;
import com.ironmanautopilot.model.WorldLocation;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.Item;
import net.runelite.api.ItemContainer;
import net.runelite.api.Player;
import net.runelite.api.Quest;
import net.runelite.api.QuestState;
import net.runelite.api.Skill;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.widgets.Widget;

public final class RuneLiteClientStateReader implements ClientStateReader {
    private final Client client;

    @Inject
    public RuneLiteClientStateReader(Client client) {
        this.client = Objects.requireNonNull(client, "client");
    }

    @Override
    public boolean isLoggedIn() {
        return client.getGameState() == GameState.LOGGED_IN;
    }

    @Override
    public boolean isBankOpen() {
        Widget bankWindow = client.getWidget(InterfaceID.Bankmain.UNIVERSE);
        return bankWindow != null && !bankWindow.isHidden();
    }

    @Override
    public int getRealSkillLevel(Skill skill) {
        return client.getRealSkillLevel(skill);
    }

    @Override
    public int getSkillExperience(Skill skill) {
        return client.getSkillExperience(skill);
    }

    @Override
    public QuestState getQuestState(Quest quest) {
        return quest.getState(client);
    }

    @Override
    public int getVarbitValue(int varbitId) {
        return client.getVarbitValue(varbitId);
    }

    @Override
    public int getVarpValue(int varpId) {
        return client.getVarpValue(varpId);
    }

    @Override
    public Optional<Map<Integer, Integer>> readItemContainer(int inventoryId) {
        ItemContainer container = client.getItemContainer(inventoryId);

        if (container == null) {
            return Optional.empty();
        }

        return Optional.of(aggregateItems(container.getItems()));
    }

    public static Map<Integer, Integer> aggregateItems(Item[] items) {
        Map<Integer, Integer> quantities = new HashMap<>();

        for (Item item : items) {
            int itemId = item.getId();
            int quantity = item.getQuantity();

            if (itemId >= 0 && quantity > 0) {
                quantities.merge(
                    itemId,
                    quantity,
                    (previous, added) -> (int) Math.min(Integer.MAX_VALUE, (long) previous + added));
            }
        }

        return Map.copyOf(quantities);
    }

    @Override
    public Optional<WorldLocation> getPlayerLocation() {
        Player player = client.getLocalPlayer();
        if (player == null) {
            return Optional.empty();
        }

        WorldPoint location = player.getWorldLocation();
        if (location == null) {
            return Optional.empty();
        }

        return Optional.of(new WorldLocation(location.getX(), location.getY(), location.getPlane()));
    }
}
