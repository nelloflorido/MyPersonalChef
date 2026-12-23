package it.mypersonalchef.auth;

import static org.assertj.core.api.Assertions.assertThat;

import it.mypersonalchef.auth.dto.ChefProfileRequest;
import it.mypersonalchef.auth.dto.RegisterRequest;
import it.mypersonalchef.support.TestFixtures;
import it.mypersonalchef.user.Role;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class RegisterRequestValidationTest {

    private static ValidatorFactory factory;
    private static Validator validator;

    @BeforeAll
    static void init() {
        factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    @AfterAll
    static void close() {
        factory.close();
    }

    private static RegisterRequest client(String email, String password, Boolean privacy) {
        return new RegisterRequest(email, password, "Mario", "Rossi", Role.CLIENTE, privacy, null);
    }

    private static Set<String> invalidFields(RegisterRequest request) {
        return validator.validate(request).stream()
                .map(v -> v.getPropertyPath().toString())
                .collect(Collectors.toSet());
    }

    @Test
    void validClientAndChefPass() {
        assertThat(validator.validate(TestFixtures.client("a@example.com"))).isEmpty();
        assertThat(validator.validate(TestFixtures.chef("b@example.com"))).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"short1A", "Abcdefgh1", "abcdefghij", "1234567890", "!!!!!!!!!!!!"})
    void rejectsWeakPasswords(String password) {
        // "Abcdefgh1" has 9 chars; "abcdefghij" has no digit; "1234567890" has no letter.
        assertThat(invalidFields(client("a@example.com", password, true))).contains("password");
    }

    @Test
    void acceptsPasswordOfExactlyTenCharsWithLetterAndDigit() {
        assertThat(invalidFields(client("a@example.com", "abcdefghi1", true))).isEmpty();
    }

    @Test
    void acceptsPasswordOfExactly72CharsAndRejects73() {
        String p72 = "a".repeat(71) + "1";
        assertThat(invalidFields(client("a@example.com", p72, true))).isEmpty();
        assertThat(invalidFields(client("a@example.com", p72 + "x", true))).contains("password");
    }

    @Test
    void rejectsBlankPassword() {
        assertThat(invalidFields(client("a@example.com", "", true))).contains("password");
        assertThat(invalidFields(client("a@example.com", null, true))).contains("password");
    }

    @Test
    void privacyMustBeTrue() {
        assertThat(invalidFields(client("a@example.com", TestFixtures.VALID_PASSWORD, false)))
                .contains("privacyAccepted");
        assertThat(invalidFields(client("a@example.com", TestFixtures.VALID_PASSWORD, null)))
                .contains("privacyAccepted");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", "not-an-email", "a@"})
    void rejectsInvalidEmail(String email) {
        assertThat(invalidFields(client(email, TestFixtures.VALID_PASSWORD, true))).contains("email");
    }

    @Test
    void emailIsNormalizedByTheRecord() {
        assertThat(client("  A@Example.COM ", TestFixtures.VALID_PASSWORD, true).email()).isEqualTo("a@example.com");
    }

    @Test
    void chefRequiresChefProfile() {
        RegisterRequest request = new RegisterRequest("a@example.com", TestFixtures.VALID_PASSWORD, "L", "V",
                Role.CHEF, true, null);
        assertThat(invalidFields(request)).contains("chefProfile");
    }

    @Test
    void clientCannotHaveChefProfile() {
        RegisterRequest request = new RegisterRequest("a@example.com", TestFixtures.VALID_PASSWORD, "L", "V",
                Role.CLIENTE, true, TestFixtures.chefProfile());
        assertThat(invalidFields(request)).contains("chefProfile");
    }

    @Test
    void adminRoleIsRejected() {
        RegisterRequest request = new RegisterRequest("a@example.com", TestFixtures.VALID_PASSWORD, "L", "V",
                Role.ADMIN, true, null);
        assertThat(invalidFields(request)).contains("role");
    }

    @Test
    void roleIsMandatory() {
        RegisterRequest request = new RegisterRequest("a@example.com", TestFixtures.VALID_PASSWORD, "L", "V",
                null, true, null);
        assertThat(invalidFields(request)).contains("role");
    }

    @Test
    void chefProfileFieldsAreValidated() {
        RegisterRequest request = new RegisterRequest("a@example.com", TestFixtures.VALID_PASSWORD, "L", "V",
                Role.CHEF, true, new ChefProfileRequest("", " ", "b", List.of("")));
        assertThat(invalidFields(request)).contains("chefProfile.displayName", "chefProfile.city");
    }

    @Test
    void namesAreMandatory() {
        RegisterRequest request = new RegisterRequest("a@example.com", TestFixtures.VALID_PASSWORD, " ", "",
                Role.CLIENTE, true, null);
        assertThat(invalidFields(request)).contains("firstName", "lastName");
    }

    @Test
    void toStringDoesNotLeakPassword() {
        RegisterRequest request = client("a@example.com", TestFixtures.VALID_PASSWORD, true);
        assertThat(request.toString()).doesNotContain(TestFixtures.VALID_PASSWORD);
    }

    @SuppressWarnings("unused")
    private static Set<ConstraintViolation<RegisterRequest>> unused() {
        return Set.of();
    }
}
