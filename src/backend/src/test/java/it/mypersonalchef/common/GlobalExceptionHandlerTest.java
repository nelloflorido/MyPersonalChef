package it.mypersonalchef.common;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;

class GlobalExceptionHandlerTest {

    @Test
    void optimisticLockingFailureIsMappedTo409ProblemDetailWithoutLeakingInternals() {
        ResponseEntity<ProblemDetail> response = new GlobalExceptionHandler()
                .handleOptimisticLocking(new OptimisticLockingFailureException("secret internal detail"));

        assertThat(response.getStatusCode().value()).isEqualTo(409);
        assertThat(response.getBody().getTitle()).isEqualTo("Conflict");
        assertThat(response.getBody().getDetail()).contains("modified concurrently").doesNotContain("secret");
    }
}
