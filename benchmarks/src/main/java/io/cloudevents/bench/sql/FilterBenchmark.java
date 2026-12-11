package io.cloudevents.bench.sql;

import io.cloudevents.CloudEvent;
import io.cloudevents.core.builder.CloudEventBuilder;
import io.cloudevents.sql.Expression;
import io.cloudevents.sql.Parser;
import io.cloudevents.sql.Result;
import org.openjdk.jmh.annotations.*;

import java.net.URI;
import java.util.concurrent.TimeUnit;

@State(Scope.Thread)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
public class FilterBenchmark {

    // Filters from the CESQL TCK's subscriptions_api_recreations and spec_examples.
    public enum Filter {
        EXACT("id = 'myId'"),
        EXTENSION_PREFIX("myext LIKE 'custom%'"),
        HOP_LIMIT("INT(hop) < INT(ttl) AND INT(hop) < 1000"),
        COMPOUND("(id = 'myId' OR type LIKE '%.success') AND " +
            "(id = 'notmyId' OR source LIKE 'https://%' OR type LIKE '%.warning')");

        private final String sql;

        Filter(String sql) {
            this.sql = sql;
        }
    }

    @Param
    public Filter filter;

    private Expression expression;

    @Setup
    public void compile() {
        expression = Parser.parseDefault(filter.sql);
    }

    @State(Scope.Thread)
    public static class Input {
        @Param({"true", "false"})
        public boolean match;

        private CloudEvent event;

        @Setup
        public void setup(FilterBenchmark benchmark) {
            event = CloudEventBuilder.v1()
                .withId(match ? "myId" : "notmyId")
                .withSource(URI.create("http://localhost.localdomain"))
                .withType("example.event.warning")
                .withExtension("myext", match ? "customext" : "other")
                .withExtension("hop", match ? "5" : "10")
                .withExtension("ttl", "10")
                .build();

            if (!Boolean.valueOf(match).equals(benchmark.expression.tryEvaluate(event))) {
                throw new IllegalStateException("Unexpected result for " + benchmark.filter);
            }
        }
    }

    @Benchmark
    public Expression parse() {
        return Parser.parseDefault(filter.sql);
    }

    @Benchmark
    public Result evaluate(Input input) {
        return expression.evaluate(input.event);
    }

    @Benchmark
    public Object tryEvaluate(Input input) {
        return expression.tryEvaluate(input.event);
    }
}
