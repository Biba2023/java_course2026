package dataservice;

import dataservice.api.DataService;
import dataservice.cache.CachePolicies;
import dataservice.cache.CachingDataServiceDecorator;
import dataservice.core.InMemoryDataService;
import dataservice.decorator.*;
import dataservice.event.*;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;

class DataServiceTest {

    @Test
    void basicServiceCanSaveFindReplaceAndDelete() {
        DataService service = new InMemoryDataService();
        assertEquals(Optional.empty(), service.findDataByKey("a"));
        service.saveData("a", "one");
        assertEquals(Optional.of("one"), service.findDataByKey("a"));
        service.saveData("a", "two");
        assertEquals(Optional.of("two"), service.findDataByKey("a"));
        assertTrue(service.deleteData("a"));
        assertFalse(service.deleteData("a"));
    }

    @Test
    void validationRejectsBadValues() {
        DataService base = new InMemoryDataService();
        DataService service = new ValidationDataServiceDecorator(base);
        assertThrows(NullPointerException.class, () -> service.findDataByKey(null));
        assertThrows(IllegalArgumentException.class, () -> service.saveData(" ", "x"));
        assertThrows(IllegalArgumentException.class, () -> service.saveData("a", " "));
        assertThrows(IllegalArgumentException.class, () -> service.saveData("a", "x".repeat(1001)));
        assertDoesNotThrow(() -> service.saveData("a", "x".repeat(1000)));
    }

    @Test
    void cacheStoresSearchResultsAndUpdatesAfterMutations() {
        InMemoryDataService storage = new InMemoryDataService();
        storage.saveData("a", "first");
        AtomicInteger calls = new AtomicInteger();
        DataService counting = new DataService() {
            public Optional<String> findDataByKey(String key) {
                calls.incrementAndGet();
                return storage.findDataByKey(key);
            }
            public void saveData(String key, String value) { storage.saveData(key, value); }
            public boolean deleteData(String key) { return storage.deleteData(key); }
        };
        DataService cache = new CachingDataServiceDecorator(counting, CachePolicies.allResults());
        assertEquals(Optional.of("first"), cache.findDataByKey("a"));
        assertEquals(Optional.of("first"), cache.findDataByKey("a"));
        assertEquals(1, calls.get());
        cache.saveData("a", "second");
        assertEquals(Optional.of("second"), cache.findDataByKey("a"));
        cache.deleteData("a");
        assertEquals(Optional.empty(), cache.findDataByKey("a"));
    }

    @Test
    void allResultsCachesMissingValues() {
        AtomicInteger calls = new AtomicInteger();
        DataService emptyService = new DataService() {
            public Optional<String> findDataByKey(String key) {
                calls.incrementAndGet();
                return Optional.empty();
            }
            public void saveData(String key, String value) { }
            public boolean deleteData(String key) { return false; }
        };
        DataService cache = new CachingDataServiceDecorator(emptyService, CachePolicies.allResults());
        cache.findDataByKey("missing");
        cache.findDataByKey("missing");
        assertEquals(1, calls.get());
    }

    @Test
    void loggingWritesExactMessages() {
        List<String> logs = new ArrayList<>();
        DataService service = new LoggingDataServiceDecorator(new InMemoryDataService(), logs::add);
        service.findDataByKey("a");
        service.saveData("a", "v");
        service.deleteData("a");
        assertEquals(List.of(
                "find key=a found=false",
                "save key=a",
                "delete key=a deleted=true"
        ), logs);
    }

    @Test
    void metricsAreWrittenEvenWhenDelegateThrows() {
        RuntimeException error = new RuntimeException("test");
        DataService broken = new DataService() {
            public Optional<String> findDataByKey(String key) { throw error; }
            public void saveData(String key, String value) { throw error; }
            public boolean deleteData(String key) { throw error; }
        };
        AtomicLong clock = new AtomicLong(10);
        List<String> metrics = new ArrayList<>();
        DataService service = new MetricsDataServiceDecorator(
                broken, () -> clock.getAndAdd(5),
                (operation, elapsed) -> metrics.add(operation + ":" + elapsed));
        assertSame(error, assertThrows(RuntimeException.class, () -> service.findDataByKey("a")));
        assertEquals(List.of("find:5"), metrics);
    }

    @Test
    void listenersReceiveSaveAndDeleteEventsInOrder() {
        ObservableDataServiceDecorator service =
                new ObservableDataServiceDecorator(new InMemoryDataService());
        List<String> received = new ArrayList<>();
        service.addListener(event -> received.add("first-" + event.operation()));
        service.addListener(event -> received.add("second-" + event.operation()));
        service.saveData("a", "value");
        service.deleteData("a");
        assertEquals(List.of("first-SAVED", "second-SAVED", "first-DELETED", "second-DELETED"), received);
    }

    @Test
    void duplicateListenerIsNotAddedTwice() {
        ObservableDataServiceDecorator service =
                new ObservableDataServiceDecorator(new InMemoryDataService());
        DataServiceListener listener = event -> { };
        assertTrue(service.addListener(listener));
        assertFalse(service.addListener(listener));
        assertTrue(service.removeListener(listener));
        assertFalse(service.removeListener(listener));
    }

    @Test
    void listenerCanChangeSubscriptionDuringNotification() {
        ObservableDataServiceDecorator service =
                new ObservableDataServiceDecorator(new InMemoryDataService());
        List<String> result = new ArrayList<>();
        DataServiceListener second = event -> result.add("second");
        service.addListener(event -> {
            result.add("first");
            service.removeListener(second);
        });
        service.addListener(second);
        service.saveData("a", "v");
        assertEquals(List.of("first", "second"), result);
        result.clear();
        service.saveData("b", "v");
        assertEquals(List.of("first"), result);
    }

    @Test
    void completeChainWorks() {
        List<String> logs = new ArrayList<>();
        List<String> metrics = new ArrayList<>();
        InMemoryDataService storage = new InMemoryDataService();
        CachingDataServiceDecorator cache =
                new CachingDataServiceDecorator(storage, CachePolicies.allResults());
        ObservableDataServiceDecorator observable =
                new ObservableDataServiceDecorator(cache);
        AtomicLong time = new AtomicLong();
        DataService service = new ValidationDataServiceDecorator(
                new LoggingDataServiceDecorator(
                        new MetricsDataServiceDecorator(observable,
                                () -> time.getAndAdd(10),
                                (op, elapsed) -> metrics.add(op + ":" + elapsed)),
                        logs::add));

        List<DataEvent> events = new ArrayList<>();
        observable.addListener(events::add);

        service.saveData("x", "hello");
        assertEquals(1, logs.size());
        assertEquals(1, metrics.size());
        assertEquals(1, events.size());
        assertEquals(DataOperation.SAVED, events.get(0).operation());

        int oldLogs = logs.size();
        int oldMetrics = metrics.size();
        assertThrows(IllegalArgumentException.class, () -> service.saveData(" ", "bad"));
        assertEquals(oldLogs, logs.size());
        assertEquals(oldMetrics, metrics.size());

        assertTrue(service.deleteData("x"));
        assertEquals(DataOperation.DELETED, events.get(1).operation());
        assertEquals(Optional.empty(), service.findDataByKey("x"));
    }
}
