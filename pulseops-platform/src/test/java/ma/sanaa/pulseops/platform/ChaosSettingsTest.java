package ma.sanaa.pulseops.platform;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ChaosSettingsTest {

    @Test
    void offSwitchIsInactive() {
        ChaosSettings off = ChaosSettings.off();
        off.validate();
        assertThat(off.enabled()).isFalse();
        assertThat(off.latencyMs()).isZero();
        assertThat(off.errorRate()).isZero();
    }

    @Test
    void rejectsLatencyOutsideTheDemoRange() {
        assertThatThrownBy(() -> new ChaosSettings(true, 10_001, 0).validate())
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("latencyMs");
    }

    @Test
    void rejectsErrorRatesOutsideZeroToOne() {
        assertThatThrownBy(() -> new ChaosSettings(true, 0, 1.1).validate())
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("errorRate");
    }

    @Test
    void stateKeepsTheLatestValidSettings() {
        ChaosState state = new ChaosState();
        state.update(new ChaosSettings(true, 400, 0.25));
        assertThat(state.get().latencyMs()).isEqualTo(400);
        assertThat(state.get().errorRate()).isEqualTo(0.25);
    }
}
