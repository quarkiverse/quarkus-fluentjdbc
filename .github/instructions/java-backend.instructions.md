---
applyTo: "**/src/main/java/**,**/src/test/java/**"
---

# Backend conventions

- Target **Java 21**; use modern features: `var`, records, text blocks, pattern matching, sealed classes, `"...%s".formatted(...)`, etc.
- No generated getters/setters.
- Use **package-private** fields in classes annotated `@Path`, `@ApplicationScoped`, `@Singleton`, `@RequestScoped`, and in test classes.
- Prefer **CDI field injection** over constructor injection to cut boilerplate.
- No `final` on locals or parameters.
- Use **records for DTOs**.
- Use `this` when referencing instance fields; not for local method calls.
- Import statements over fully-qualified names.
- Try-with-resources over explicit close.
- Line length **200**.
- Ordering of methods: public, protected, package-private, private.
- Logging: the Quarkus logger `io.quarkus.logging.Log` — `Log.infof("hello %s", name)`, `Log.error("error", exception)`.
- Follow the Quarkus project guidelines for writing extensions.

# Core principles 

- **Clean code:** use this skill to enforce existing project conventions and patterns, `.github/skills/clean-code/SKILL.md`.
- **Domain-driven design:** use this skill to enforce existing project DDD conventions and patterns, `.github/skills/ddd-da-massa/SKILL.md`.
- **Testing:** use this skill to enforce existing project testing conventions and patterns, `.github/skills/testing-patterns/SKILL.md`.
