package dataservice.decorator;

import dataservice.api.DataService;
import java.util.Objects;
import java.util.Optional;

public class ValidationDataServiceDecorator extends DataServiceDecorator {
    public ValidationDataServiceDecorator(DataService delegate) {
        super(delegate);
    }

    private void checkKey(String key) {
        Objects.requireNonNull(key, "Ключ не должен быть null");
        if (key.isBlank()) {
            throw new IllegalArgumentException("Ключ не должен быть пустым");
        }
    }

    @Override
    public Optional<String> findDataByKey(String key) {
        checkKey(key);
        return delegate.findDataByKey(key);
    }

    @Override
    public void saveData(String key, String value) {
        checkKey(key);
        Objects.requireNonNull(value, "Значение не должно быть null");
        if (value.isBlank()) {
            throw new IllegalArgumentException("Значение не должно быть пустым");
        }
        if (value.length() > 1000) {
            throw new IllegalArgumentException("Длина значения больше 1000 символов");
        }
        delegate.saveData(key, value);
    }

    @Override
    public boolean deleteData(String key) {
        checkKey(key);
        return delegate.deleteData(key);
    }
}
