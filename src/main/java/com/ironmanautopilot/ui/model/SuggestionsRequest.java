package com.ironmanautopilot.ui.model;

import com.ironmanautopilot.state.SessionViewSnapshot;
import lombok.NonNull;
import lombok.Value;

@Value
public class SuggestionsRequest {
    @NonNull SessionViewSnapshot sessionViewSnapshot;
    @NonNull SuggestionsFilterState filterState;
}
