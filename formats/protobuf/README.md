# CloudEvents Protocol Buffers Format

This module implements the CloudEvents
[Protobuf format](https://github.com/cloudevents/spec/blob/v1.0.2/cloudevents/formats/protobuf-format.md)
for single events and batches. See the [Java examples](../../docs/protobuf.md).

The [local schema](src/main/proto/spec.proto) follows the
[CloudEvents v1.0.2 schema](https://github.com/cloudevents/spec/blob/v1.0.2/cloudevents/formats/cloudevents.proto).
The [Maven Protobuf plugin](https://www.xolstice.org/protobuf-maven-plugin/)
generates the Java classes during the build.
