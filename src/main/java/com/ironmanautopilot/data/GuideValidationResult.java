package com.ironmanautopilot.data;

import java.util.List;
import lombok.Getter;

@Getter
public final class GuideValidationResult {
    private final List<String> errors;

    public GuideValidationResult(List<String> errors) {
        this.errors = List.copyOf(errors);
    }

    public boolean isValid() {
        return errors.isEmpty();
    }
}
