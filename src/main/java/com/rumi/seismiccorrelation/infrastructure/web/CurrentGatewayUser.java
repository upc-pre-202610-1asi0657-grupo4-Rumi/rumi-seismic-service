package com.rumi.seismiccorrelation.infrastructure.web;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Injects the {@link GatewayUser} from the headers that rumi-api-gateway sets after validating the JWT. A missing or
 * malformed identity gives 401.
 */
@Target(ElementType.PARAMETER)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface CurrentGatewayUser {
}
