package dataservice;

import dataservice.api.DataService;
import dataservice.cache.CachePolicies;
import dataservice.cache.CachingDataServiceDecorator;
import dataservice.core.InMemoryDataService;
import dataservice.decorator.LoggingDataServiceDecorator;
import dataservice.decorator.MetricsDataServiceDecorator;
import dataservice.decorator.ValidationDataServiceDecorator;
import dataservice.event.ObservableDataServiceDecorator;

public class Main {
    public static void main(String[] args) {
        DataService storage = new InMemoryDataService();

        DataService cached = new CachingDataServiceDecorator(
                storage, CachePolicies.presentResultsOnly());

        ObservableDataServiceDecorator observable =
                new ObservableDataServiceDecorator(cached);

        DataService service = new ValidationDataServiceDecorator(
                new LoggingDataServiceDecorator(
                        new MetricsDataServiceDecorator(
                                observable,
                                System::nanoTime,
                                (operation, time) ->
                                        System.out.println(operation + ": " + time)
                        ),
                        System.out::println
                )
        );

        observable.addListener(event -> System.out.println("Событие: " + event));

        service.saveData("name", "Ivan");
        System.out.println(service.findDataByKey("name"));
        service.deleteData("name");
    }
}
