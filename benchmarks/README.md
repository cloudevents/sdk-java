# CloudEvents SQL benchmarks

Build the JMH runner from the repository root and run the filter benchmarks:

```sh
./mvnw -pl benchmarks -am clean package -Dmaven.compiler.proc=full
java -jar benchmarks/target/benchmarks.jar 'bench.sql.FilterBenchmark' \
  -prof gc -f 2 -wi 5 -i 5 -w 1s -r 1s -rf json -rff benchmarks/target/filters.json
```

The filters cover exact attribute matching, a prefix on an extension, integer
conversion for a hop limit, and a compound subscription. They come from the
CESQL test cases in [subscriptions_api_recreations.yaml](../sql/src/test/resources/tck/subscriptions_api_recreations.yaml)
and [spec_examples.yaml](../sql/src/test/resources/tck/spec_examples.yaml).

- `parse` parses the filter on every operation. It takes only the `filter` parameter.
- `evaluate` and `tryEvaluate` reuse a parsed expression and an event built during
  trial setup. Each runs with both matching and non-matching events.

For a single case, append `-p filter=COMPOUND` to the Java command. Compare the
average time (`ns/op`) and `gc.alloc.rate.norm` (bytes allocated per operation)
for the same filter, method, and match outcome across revisions. Keep the JDK,
machine, and JMH settings the same. Copy the results outside `target` before
the next clean build.
