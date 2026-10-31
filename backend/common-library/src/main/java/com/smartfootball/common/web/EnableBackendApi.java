package com.smartfootball.common.web;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.context.annotation.Import;

@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Import({ServletSecurityConfiguration.class, ApiExceptionHandler.class, OpenApiConfiguration.class})
public @interface EnableBackendApi { }
