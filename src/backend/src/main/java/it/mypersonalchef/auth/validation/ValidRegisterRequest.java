package it.mypersonalchef.auth.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Cross-field rules of the registration request: role allowed, chefProfile iff role is CHEF. */
@Documented
@Constraint(validatedBy = RegisterRequestValidator.class)
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
public @interface ValidRegisterRequest {

    String message() default "invalid registration request";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
