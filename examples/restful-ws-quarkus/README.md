# Cloudevents Restful WS Quarkus example

This sample application has a `/users` REST endpoint in which you can manage the different users.
The way to create users is through CloudEvents. 

## Example requests

### [Binary Content mode](https://github.com/cloudevents/spec/blob/v1.0.2/cloudevents/bindings/http-protocol-binding.md#31-binary-content-mode)

```shell script
curl -v http://localhost:8080/users \
  -H "Ce-Specversion: 1.0" \
  -H "Ce-Type: User" \
  -H "Ce-Source: io.cloudevents.examples/user" \
  -H "Ce-Id: 536808d3-88be-4077-9d7a-a3f162705f78" \
  -H "Content-Type: application/json" \
  -H "Ce-Subject: SUBJ-0001" \
  -d @examples/user.json

> POST /users HTTP/1.1
> Host: localhost:8080
> User-Agent: curl/7.69.1
> Accept: */*
> Ce-Specversion: 1.0
> Ce-Type: User
> Ce-Source: io.cloudevents.examples/user
> Ce-Id: 536808d3-88be-4077-9d7a-a3f162705f78
> Content-Type: application/json
> Ce-Subject: SUBJ-0001
> Content-Length: 88

< HTTP/1.1 201 Created
< Content-Length: 0
< Location: http://localhost:8080/users
```

### [Structured Content mode](https://github.com/cloudevents/spec/blob/v1.0.2/cloudevents/bindings/http-protocol-binding.md#32-structured-content-mode)

```shell script
curl -v http://localhost:8080/users \
  -H "Content-Type: application/cloudevents+json" \
  -d @examples/user_structured.json

> POST /users HTTP/1.1
> Host: localhost:8080
> User-Agent: curl/7.82.0
> Accept: */*
> Content-Type: application/cloudevents+json
> Content-Length: 290
> 

< HTTP/1.1 201 Created
< Location: http://localhost:8081/users
< content-length: 0
< 
```

### Generated events

In order to also show how to create and send CloudEvents, generated events will be periodically sent
each 2 seconds through HTTP to the same endpoint using a REST client.

Check the following URL to view the existing users:

```shell script
$ curl http://localhost:8080/users
{
  "user1": {
    "username": "user1",
    "firstName": "firstName1",
    "lastName": "lastName1",
    "age": 1
  },
  "user2": {
    "username": "user2",
    "firstName": "firstName2",
    "lastName": "lastName2",
    "age": 2
  }
}
```

## Build and execution

Maven uses Quarkus 3 on JDK 17 through 20. On JDK 21 and later, it
activates the `quarkus4` profile because the Quarkus 4 build plugin
requires Java 21. Both configurations use the same Jackson 3 CloudEvents
format for event payloads. Run the packaged application with the JDK
you used to build it.

If you want to learn more about Quarkus, please visit its website: https://quarkus.io/ .

### Running the application in dev mode

You can run your application in dev mode that enables live coding using:
```
mvn quarkus:dev
```

### Packaging and running the application

Run `mvn package` in this directory, then start the application with
`java -jar target/quarkus-app/quarkus-run.jar`. Keep the entire
`target/quarkus-app` directory together when copying the application.

### Creating a native executable

You can create a native executable using: `mvn package -Pnative`.

Or, if you don't have GraalVM installed, you can run the native executable build in a container using: `mvn package -Pnative -Dquarkus.native.container-build=true`.

You can then execute your native executable with: `./target/cloudevents-restful-ws-quarkus-example-1.0-SNAPSHOT-runner`

If you want to learn more about building native executables, please consult https://quarkus.io/guides/building-native-image.
