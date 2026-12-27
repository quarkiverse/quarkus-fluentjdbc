package io.quarkiverse.petstore.repository.model;

public record Owner(Long id, String firstName, String lastName, String address, String city, String telephone) {
}
