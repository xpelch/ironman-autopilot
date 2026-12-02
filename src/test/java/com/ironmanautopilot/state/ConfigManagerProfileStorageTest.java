package com.ironmanautopilot.state;

import static com.ironmanautopilot.IronmanAutopilotConfig.CONFIG_GROUP;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import java.util.Optional;
import java.util.function.Consumer;
import java.util.stream.Stream;
import net.runelite.client.config.ConfigManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

final class ConfigManagerProfileStorageTest {
    private static final String PROFILE_A = "profile-a";
    private static final String PROFILE_B = "profile-b";
    private static final String KEY = "snapshot";

    private final ConfigManager config = mock(ConfigManager.class);
    private final ConfigManagerProfileStorage storage = new ConfigManagerProfileStorage(config);

    @Test
    void read_afterProfileSwitch_readsCurrentProfileConfiguration() {
        when(config.getRSProfileKey()).thenReturn(PROFILE_A);
        when(config.getRSProfileConfiguration(CONFIG_GROUP, KEY)).thenReturn("first");
        assertEquals(Optional.of("first"), storage.read(KEY));
        when(config.getRSProfileKey()).thenReturn(PROFILE_B);
        when(config.getRSProfileConfiguration(CONFIG_GROUP, KEY)).thenReturn("second");

        Optional<String> value = storage.read(KEY);

        assertEquals(Optional.of("second"), value);
        verify(config, times(2)).getRSProfileKey();
        verify(config, times(2)).getRSProfileConfiguration(CONFIG_GROUP, KEY);
        verifyNoMoreInteractions(config);
    }

    @Test
    void write_activeProfile_setsProfileConfiguration() {
        when(config.getRSProfileKey()).thenReturn(PROFILE_A);

        storage.write(KEY, "saved");

        verify(config).getRSProfileKey();
        verify(config).setRSProfileConfiguration(CONFIG_GROUP, KEY, "saved");
        verifyNoMoreInteractions(config);
    }

    @Test
    void unset_activeProfile_removesProfileConfiguration() {
        when(config.getRSProfileKey()).thenReturn(PROFILE_A);

        storage.unset(KEY);

        verify(config).getRSProfileKey();
        verify(config).unsetRSProfileConfiguration(CONFIG_GROUP, KEY);
        verifyNoMoreInteractions(config);
    }

    @Test
    void read_withoutActiveProfile_returnsEmptyWithoutReadingConfiguration() {
        Optional<String> value = storage.read(KEY);

        assertEquals(Optional.empty(), value);
        verify(config).getRSProfileKey();
        verifyNoMoreInteractions(config);
    }

    @ParameterizedTest
    @MethodSource("profileMutations")
    void mutate_withoutActiveProfile_leavesConfigurationIntact(Consumer<ProfileStorage> mutate) {
        mutate.accept(storage);

        verify(config).getRSProfileKey();
        verifyNoMoreInteractions(config);
    }

    private static Stream<Consumer<ProfileStorage>> profileMutations() {
        return Stream.of(storage -> storage.write(KEY, "unsaved"), storage -> storage.unset(KEY));
    }
}
