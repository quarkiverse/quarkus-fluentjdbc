/*
* Licensed to the Apache Software Foundation (ASF) under one or more
* contributor license agreements.  See the NOTICE file distributed with
* this work for additional information regarding copyright ownership.
* The ASF licenses this file to You under the Apache License, Version 2.0
* (the "License"); you may not use this file except in compliance with
* the License.  You may obtain a copy of the License at
*
*      http://www.apache.org/licenses/LICENSE-2.0
*
* Unless required by applicable law or agreed to in writing, software
* distributed under the License is distributed on an "AS IS" BASIS,
* WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
* See the License for the specific language governing permissions and
* limitations under the License.
*/
package io.quarkiverse.fluentjdbc.it;

import static jakarta.ws.rs.core.MediaType.TEXT_PLAIN;

import java.lang.reflect.Proxy;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;

import org.codejargon.fluentjdbc.api.FluentJdbc;
import org.codejargon.fluentjdbc.api.mapper.Mappers;
import org.codejargon.fluentjdbc.api.mapper.ObjectMappers;

import io.quarkus.runtime.annotations.RegisterForProxy;

@Path("/fluentjdbc")
@ApplicationScoped
@RegisterForProxy(targets = ResultSet.class)
@RegisterForProxy(targets = ResultSetMetaData.class)
public class FluentjdbcResource {

    @Inject
    FluentJdbc jdbc;

    @Inject
    ObjectMappers objectMappers;

    @GET
    @Produces(TEXT_PLAIN)
    public Long checkDbStartup() {
        return this.jdbc.query().select("select 1").singleResult(Mappers.singleLong());
    }

    @GET
    @Path("/record")
    public String record() throws SQLException {
        var metadata = (ResultSetMetaData) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[] { ResultSetMetaData.class },
                (proxy, method, args) -> switch (method.getName()) {
                    case "getColumnCount" -> 2;
                    case "getColumnLabel" -> (int) args[0] == 1 ? "fruit_name" : "id";
                    default -> throw new UnsupportedOperationException(method.getName());
                });
        var row = (ResultSet) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { ResultSet.class },
                (proxy, method, args) -> switch (method.getName()) {
                    case "getMetaData" -> metadata;
                    case "getString" -> "apple";
                    case "getInt" -> 12;
                    case "wasNull" -> false;
                    default -> throw new UnsupportedOperationException(method.getName());
                });
        var fruit = this.objectMappers.forClass(Fruit.class).map(row);
        return fruit.fruitName() + ":" + fruit.id();
    }

    public record Fruit(String fruitName, int id) {
    }
}
