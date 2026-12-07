package ma.sanaa.pulseops.platform;

import java.util.concurrent.atomic.AtomicReference;

public final class ChaosState {

    private final AtomicReference<ChaosSettings> current = new AtomicReference<>(ChaosSettings.off());

    public ChaosSettings get() {
        return current.get();
    }

    public ChaosSettings update(ChaosSettings settings) {
        settings.validate();
        current.set(settings);
        return settings;
    }
}
