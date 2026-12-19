# Test Structure & Lifecycle

## Intent

Organize integration tests with JUnit 5 features for readability, maintainability, and proper setup/teardown.

---

## Basic Structure

```java
@QuarkusTest
@TestHTTPEndpoint(OrderResource.class)
class OrderResourceTest {

    @Inject
    OrderRepository orderRepository;

    @BeforeEach
    @Transactional
    void setUp() {
        orderRepository.deleteAll();
    }

    @Test
    void shouldCreateOrder() {
        // Given-When-Then structure
        given()
            .contentType(ContentType.JSON)
            .body("""
                {"customerId": "cust-1", "items": []}
                """)
        .when()
            .post("/orders")
        .then()
            .statusCode(201);
    }
}
```

---

## Parametrized Tests

Group tests as much as possible with `@ParameterizedTest`, even in nested tests. This reduces duplication and makes it easier to add new test cases:

```java
@ParameterizedTest
@CsvSource({
    "valid-product-id, 200",
    "invalid-product-id, 404"
})
void shouldReturnProductStatus(String productId, int expectedStatus) {
    given()
        .pathParam("id", productId)
    .when()           
        .get("/products/{id}")
    .then()
        .statusCode(expectedStatus);
}
```
---


## @Nested Classes

Group related scenarios:

```java
@QuarkusTest
class ProductResourceTest {

    @Nested
    class GetProduct {

        @ParameterizedTest
        @CsvSource({
                "100, 200",
                "not-existing-id, 404"
        })
        void shouldReturnProduct(String productId, int expectedStatus) {
            given()
                .pathParam("id", existingProductId)
            .when()
                .get("/products/{id}")
            .then()
                .statusCode(expectedStatus);
        }        
    }

    @Nested
    class CreateProduct {

        @Test
        void shouldCreateWithValidInput() {
            // ...
        }

        @Test
        void shouldRejectInvalidInput() {
            // ...
        }
    }
}
```

---

## Test Naming Conventions

Use descriptive method names:

```java
// Pattern: should[ExpectedBehavior]When[Condition]

@Test
void shouldReturnOrderWhenExists() { }

@Test
void shouldReturn404WhenOrderNotFound() { }

@Test
void shouldRejectOrderWhenInsufficientStock() { }

@Test
void shouldSendNotificationWhenOrderCompleted() { }
```

---

## Setup and Teardown

```java
@QuarkusTest
class IntegrationTest {

    @BeforeAll
    static void beforeAll() {
        // One-time setup (e.g., external service config)
    }

    @AfterAll
    static void afterAll() {
        // One-time cleanup
    }

    @BeforeEach
    void setUp() {
        // Per-test setup
    }

    @AfterEach
    void tearDown() {
        // Per-test cleanup
    }
}
```

---

## Test Data Builders

### Option 1: Use Instancio for creating readable test data:

```java
import io.vertx.core.json.JsonObject;

class OrderBuilder {
    static Settings settings = Settings.create()
            .set(Keys.BEAN_VALIDATION, true)
            .set(Keys.STRING_LENGTH, 10)
            .set(Keys.COLLECTION_MIN_SIZE, 1)
            .set(Keys.COLLECTION_MAX_SIZE, 5);

    static List<Order> randomOrders(int size) {
        return Instancio.ofList(Order.class)
                .size(size)
                .withSettings(settings)
                .create();
    }

    static Order createOrder(String customerId, String productId, int quantity) {
        return Instancio.create(Order.class)
                .set(field(Order::getCustomerId), customerId)
                .set(field(Order::getItems), List.of(new OrderItem(productId, quantity)))
                .withSettings(settings)
                .create();
    }

    static String asJson(Order order) {
        return JsonObject.mapFrom(order).encode();
    }
}
```

### Option 2: Use the "import.sql" approach to pre-populate test data in the database for integration tests.

There are dummy data files in `src/main/resources/db-scripts` one for postgresql and for snowflake. 

These are configured in `application.properties`: 

```properties
%dev,test.quarkus.hibernate-orm.snowflake.sql-load-script=db-scripts/001_init_snowflake.sql
%dev,test.quarkus.hibernate-orm.postgresql.sql-load-script=db-scripts/001_init_postgresql.sql
```

---

## Conditional Tests

```java
@Test
@EnabledIfSystemProperty(named = "integration", matches = "true")
void shouldConnectToExternalService() {
    // Only runs with -Dintegration=true
}

@Test
@DisabledOnOs(OS.WINDOWS)
void shouldHandleUnixPaths() {
    // Skip on Windows
}

@Test
@EnabledIfEnvironmentVariable(named = "CI", matches = "true")
void shouldRunOnlyInCI() {
    // CI-specific test
}
```

---

## Test Tagging

```java
@Tag("slow")
@Test
void shouldProcessLargeDataset() {
    // Excluded from quick test runs
}

@Tag("integration")
@QuarkusTest
class ExternalServiceTest {
    // Run with: mvn test -Dgroups=integration
}
```

---

## Related Recipes

- [REST Integration Tests](./rest-integration-tests.md): Full test patterns
- [Mocking Dependencies](./mocking-dependencies.md): Isolate external services
