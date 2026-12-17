package com.micaftic.morpher.core.architectury.injectables.annotations;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marker annotation replacing Architectury's ExpectPlatform (call sites use explicit static delegation).
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface ExpectPlatform {
}
