package com.acme.fluentjdbc.controller;

import com.acme.fluentjdbc.controller.dto.Fruit;
import io.quarkiverse.fluentjdbc.runtime.repository.FluentRepository;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;
import java.util.UUID;

@ApplicationScoped
public class FruitRepository extends FluentRepository<Fruit, UUID> {

    public FruitRepository() {
        // table, primary key column
        super("fruit", "id");
    }

    public List<Fruit> findAllWithFarmers() {
        var rows = query()
                .select("""
                            select fr.* 
                            from fruit fr 
                            join fruit_farmer ff on ff.fruit_id = fr.id 
                            order by fr.name
                        """)
                .listResult(mapper());

        return distinct(rows);
    }
}
