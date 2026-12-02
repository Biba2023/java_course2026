package dataservice.event;

import java.util.Objects;
import java.util.Optional;

public record DataEvent(DataOperation operation, String key, Optional<String> value) {
    public DataEvent {
        Objects.requireNonNull(operation);
        Objects.requireNonNull(key);
        Objects.requireNonNull(value);
    }
}
