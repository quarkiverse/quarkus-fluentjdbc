# Testcontainers Setup

## Intent

Test against real database engines (PostgreSQL, MySQL) in isolated containers. Ensures tests behave identically to production without manual database setup.

---

## Quarkus DevServices (Recommended)

Quarkus automatically starts containers for supported services. Zero configuration required:

### application.properties

```properties
# No datasource URL needed - DevServices provides it
quarkus.datasource.db-kind=postgresql

# Optional: specific image version
quarkus.datasource.devservices.image-name=postgres:15-alpine
```

DevServices starts PostgreSQL container automatically when running tests.

---

## Database Cleanup Between Tests

### Option 1: Transaction Rollback

```java
@QuarkusTest
@TestTransaction
class ProductTest {

    @Test
    void shouldCreateProduct() {
        // Changes rolled back after test
    }
}
```

### Option 2: Cleanup Query

```java
@Inject
EntityManager em;

@BeforeEach
@Transactional
void cleanup() {
    em.createQuery("DELETE FROM Product").executeUpdate();
}
```

### Option 3: Liquibase Clean

```properties
# application.properties (test profile only)
%test.quarkus.liquibase.clean-at-start=true
```

---

## Related Recipes

- [H2 Setup](./h2-setup.md): Faster alternative without containers
- [REST Integration Tests](./rest-integration-tests.md): Testing with real database
