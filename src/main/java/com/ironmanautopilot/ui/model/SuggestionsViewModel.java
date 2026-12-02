package com.ironmanautopilot.ui.model;

import com.ironmanautopilot.data.GuideCatalog;
import com.ironmanautopilot.engine.AutopilotSnapshot;
import com.ironmanautopilot.engine.SuggestionEngine;
import com.ironmanautopilot.engine.SuggestionReadiness;
import com.ironmanautopilot.model.RouteDefinition;
import com.ironmanautopilot.state.SessionViewSnapshot;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import lombok.Value;

@Value
public class SuggestionsViewModel {
    boolean loggedIn;
    boolean bankSynced;
    int totalCount;
    int readyCount;
    List<SuggestionCardViewModel> cards;

    private SuggestionsViewModel(SessionViewSnapshot view, List<SuggestionCardViewModel> cards) {
        loggedIn = view.isLoggedIn();
        bankSynced = loggedIn && view.getAccountState().hasBankSnapshot();
        this.cards = List.copyOf(cards);
        totalCount = cards.size();
        readyCount = (int) cards.stream().filter(card -> card.getReadiness() == SuggestionReadiness.READY_NOW).count();
    }

    public static SuggestionsViewModel from(GuideCatalog catalog, SuggestionEngine engine, SuggestionsRequest request) {
        SessionViewSnapshot view = request.getSessionViewSnapshot();

        if (!view.isLoggedIn()) {
            return new SuggestionsViewModel(view, List.of());
        }

        Optional<String> activeRouteId = view.getAutopilotSnapshot()
            .map(AutopilotSnapshot::getRoute)
            .map(RouteDefinition::getId);
        List<SuggestionCardViewModel> cards = engine
            .suggest(view.getAccountState(), request.getFilterState().toEngineFilter(activeRouteId))
            .stream()
            .map(suggestion -> new SuggestionCardViewModel(suggestion, catalog, view))
            .collect(Collectors.toUnmodifiableList());

        return new SuggestionsViewModel(view, cards);
    }
}
