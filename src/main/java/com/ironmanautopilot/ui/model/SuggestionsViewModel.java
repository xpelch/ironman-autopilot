package com.ironmanautopilot.ui.model;

import com.ironmanautopilot.data.GuideCatalog;
import com.ironmanautopilot.engine.SuggestionEngine;
import com.ironmanautopilot.engine.SuggestionReadiness;
import com.ironmanautopilot.state.SessionViewSnapshot;
import java.util.List;
import java.util.stream.Collectors;
import lombok.Value;

@Value
public class SuggestionsViewModel {
    boolean allCatalogTasksCompleted;
    int readyCount;
    List<SuggestionCardViewModel> cards;

    private SuggestionsViewModel(boolean allCatalogTasksCompleted, List<SuggestionCardViewModel> cards) {
        this.allCatalogTasksCompleted = allCatalogTasksCompleted;
        this.cards = List.copyOf(cards);
        readyCount = (int) cards.stream().filter(card -> card.getReadiness() == SuggestionReadiness.READY_NOW).count();
    }

    public static SuggestionsViewModel from(GuideCatalog catalog, SuggestionEngine engine, SuggestionsRequest request) {
        SessionViewSnapshot view = request.getSessionViewSnapshot();

        if (!view.isLoggedIn() || !view.isAccountSynced()) {
            return new SuggestionsViewModel(false, List.of());
        }

        List<SuggestionCardViewModel> cards = engine
            .suggest(view.getAccountState(), request.getFilterState().toEngineFilter(view.getActiveRouteId()))
            .stream()
            .map(suggestion -> new SuggestionCardViewModel(suggestion, catalog, view))
            .collect(Collectors.toUnmodifiableList());

        boolean allCatalogTasksCompleted = cards.isEmpty() && engine.areAllTasksCompleted(view.getAccountState());
        return new SuggestionsViewModel(allCatalogTasksCompleted, cards);
    }
}
