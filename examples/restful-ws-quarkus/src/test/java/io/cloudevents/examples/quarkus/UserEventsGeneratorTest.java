package io.cloudevents.examples.quarkus;

import io.cloudevents.examples.quarkus.client.UserEventsGenerator;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;

@QuarkusTest
class UserEventsGeneratorTest {

    @Inject
    UserEventsGenerator generator;

    @Test
    void sendsStructuredAndBinaryUsersWithTheRestClient() {
        // The scheduler is disabled during tests so the first two ticks are deterministic.
        generator.init();
        generator.init();

        given().when().get("/users")
            .then().statusCode(200)
            .body("user0.firstName", equalTo("firstName0"))
            .body("user1.firstName", equalTo("firstName1"));
    }
}
