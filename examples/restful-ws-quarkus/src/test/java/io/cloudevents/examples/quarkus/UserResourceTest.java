package io.cloudevents.examples.quarkus;

import io.quarkus.test.junit.QuarkusTest;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;

@QuarkusTest
public class UserResourceTest {

    @Test
    public void testUserEndpoint() {
        given()
          .when().get("/users")
          .then()
             .statusCode(200);
    }

    @Test
    public void testBinaryEvent() {
        given()
          .header("ce-specversion", "1.0")
          .header("ce-id", "binary-1")
          .header("ce-source", "/test")
          .header("ce-type", "io.cloudevents.examples.quarkus.user")
          .contentType("application/json")
          .body("{\"username\":\"binary\",\"firstName\":\"a\",\"lastName\":\"b\",\"age\":1}")
          .when().post("/users")
          .then()
             .statusCode(201);

        assertStoredUser("binary");
    }

    @Test
    public void testStructuredEvent() {
        given()
          .contentType("application/cloudevents+json; charset=UTF-8")
          .body("{\"specversion\":\"1.0\",\"id\":\"structured-1\",\"source\":\"/test\","
              + "\"type\":\"io.cloudevents.examples.quarkus.user\",\"datacontenttype\":\"application/json\","
              + "\"data\":{\"username\":\"structured\",\"firstName\":\"a\",\"lastName\":\"b\",\"age\":1}}")
          .when().post("/users")
          .then()
             .statusCode(201);

        assertStoredUser("structured");
    }

    private void assertStoredUser(String username) {
        given()
          .when().get("/users/{username}", username)
          .then()
             .statusCode(200)
             .body("username", equalTo(username))
             .body("age", equalTo(1));
    }
}
