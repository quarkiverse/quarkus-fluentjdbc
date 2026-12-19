package io.quarkiverse.fluentjdbc.runtime;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a parameter that is read as a DTO through {@link DtoParams}. At build time, the static type of the argument at the call
 * sites of the application is used to generate a reader, so that the DTO is read without reflection.
 */
@Documented
@Retention(RetentionPolicy.CLASS)
@Target(ElementType.PARAMETER)
public @interface DtoParam {
}
