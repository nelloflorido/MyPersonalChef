package it.mypersonalchef.auth.validation;

import it.mypersonalchef.auth.dto.RegisterRequest;
import it.mypersonalchef.user.Role;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

public class RegisterRequestValidator implements ConstraintValidator<ValidRegisterRequest, RegisterRequest> {

    @Override
    public boolean isValid(RegisterRequest request, ConstraintValidatorContext context) {
        if (request == null || request.role() == null) {
            return true; // @NotNull on the field reports it
        }
        context.disableDefaultConstraintViolation();
        boolean valid = true;
        if (request.role() == Role.ADMIN) {
            violation(context, "role", "role must be CLIENTE or CHEF");
            valid = false;
        } else if (request.role() == Role.CHEF && request.chefProfile() == null) {
            violation(context, "chefProfile", "chefProfile is required when role is CHEF");
            valid = false;
        } else if (request.role() == Role.CLIENTE && request.chefProfile() != null) {
            violation(context, "chefProfile", "chefProfile is not allowed when role is CLIENTE");
            valid = false;
        }
        return valid;
    }

    private void violation(ConstraintValidatorContext context, String field, String message) {
        context.buildConstraintViolationWithTemplate(message)
                .addPropertyNode(field)
                .addConstraintViolation();
    }
}
