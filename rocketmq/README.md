# RocketMQ binding

## Binary message properties

CloudEvents extensions are written as RocketMQ message properties named
`CE_<extension>`. Code that reads the raw properties should use the prefixed names.
When reading messages written by older versions, unprefixed extension properties are
silently ignored.

The binary writer rejects an extension named `contenttype` with a
`CloudEventRWException` because `CE_contenttype` is reserved for the content type.
In structured mode, the extension is carried in the serialized CloudEvent body.
