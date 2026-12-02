package dataservice.core;

import dataservice.api.DataService;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

public class InMemoryDataService implements DataService {
    private final Map<String, String> data = new HashMap<>();

    @Override
    public Optional<String> findDataByKey(String key) {
        Objects.requireNonNull(key);
        return Optional.ofNullable(data.get(key));
    }

    @Override
    public void saveData(String key, String value) {
        Objects.requireNonNull(key);
        Objects.requireNonNull(value);
        data.put(key, value);
    }

    @Override
    public boolean deleteData(String key) {
        Objects.requireNonNull(key);
        return data.remove(key) != null;
    }
}
