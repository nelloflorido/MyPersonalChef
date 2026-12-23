package it.mypersonalchef.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import it.mypersonalchef.support.TestFixtures;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.UpdateDefinition;

class RefreshTokenServiceTest {

    private RefreshTokenRepository repository;
    private MongoTemplate mongo;
    private RefreshTokenService service;

    @BeforeEach
    void setUp() {
        repository = mock(RefreshTokenRepository.class);
        mongo = mock(MongoTemplate.class);
        service = new RefreshTokenService(repository, mongo, TestFixtures.props());
    }

    @Test
    void issuesOnlyTheHashOfTheToken() {
        RefreshTokenService.Issued issued = service.issueNewFamily("u1", "UA");

        ArgumentCaptor<RefreshToken> saved = ArgumentCaptor.forClass(RefreshToken.class);
        verify(repository).save(saved.capture());
        assertThat(issued.rawToken()).hasSizeGreaterThanOrEqualTo(43);
        assertThat(saved.getValue().getTokenHash()).isEqualTo(RefreshTokenService.hash(issued.rawToken()))
                .isNotEqualTo(issued.rawToken());
        assertThat(saved.getValue().getFamily()).isNotBlank();
        assertThat(saved.getValue().getExpiresAt()).isAfter(java.time.Instant.now().plus(java.time.Duration.ofDays(6)));
    }

    @Test
    void truncatesLongUserAgent() {
        service.issueNewFamily("u1", "x".repeat(500));

        ArgumentCaptor<RefreshToken> saved = ArgumentCaptor.forClass(RefreshToken.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().getUserAgent()).hasSize(255);
    }

    @Test
    void rotateKeepsTheSameFamily() {
        RefreshToken old = new RefreshToken();
        old.setUserId("u1");
        old.setFamily("fam");
        when(mongo.findAndModify(any(Query.class), any(UpdateDefinition.class), any(FindAndModifyOptions.class),
                eq(RefreshToken.class))).thenReturn(old);

        RefreshTokenService.Rotated rotated = service.rotate("raw", "UA");

        assertThat(rotated.userId()).isEqualTo("u1");
        ArgumentCaptor<RefreshToken> saved = ArgumentCaptor.forClass(RefreshToken.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().getFamily()).isEqualTo("fam");
        assertThat(rotated.issued().rawToken()).isNotEqualTo("raw");
    }

    @Test
    void reuseOfRotatedTokenRevokesWholeFamily() {
        when(mongo.findAndModify(any(Query.class), any(UpdateDefinition.class), any(FindAndModifyOptions.class),
                eq(RefreshToken.class))).thenReturn(null);
        RefreshToken revoked = new RefreshToken();
        revoked.setFamily("fam");
        revoked.setUserId("u1");
        revoked.setRevokedAt(java.time.Instant.now());
        when(repository.findByTokenHash(RefreshTokenService.hash("stolen"))).thenReturn(Optional.of(revoked));

        assertThatThrownBy(() -> service.rotate("stolen", null)).isInstanceOf(InvalidRefreshTokenException.class);

        verify(mongo).updateMulti(any(Query.class), any(UpdateDefinition.class), eq(RefreshToken.class));
        verify(repository, never()).save(any());
    }

    @Test
    void unknownOrExpiredTokenDoesNotRevokeAnything() {
        when(mongo.findAndModify(any(Query.class), any(UpdateDefinition.class), any(FindAndModifyOptions.class),
                eq(RefreshToken.class))).thenReturn(null);
        when(repository.findByTokenHash(any())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.rotate("unknown", null)).isInstanceOf(InvalidRefreshTokenException.class);
        verify(mongo, never()).updateMulti(any(Query.class), any(UpdateDefinition.class), eq(RefreshToken.class));
    }

    @Test
    void blankOrNullTokenIsRejected() {
        assertThatThrownBy(() -> service.rotate(null, null)).isInstanceOf(InvalidRefreshTokenException.class);
        assertThatThrownBy(() -> service.rotate("  ", null)).isInstanceOf(InvalidRefreshTokenException.class);
    }

    @Test
    void revokeOfUnknownOrNullTokenIsIdempotent() {
        when(repository.findByTokenHash(any())).thenReturn(Optional.empty());
        service.revoke(null);
        service.revoke("nope");
        verify(mongo, never()).updateMulti(any(Query.class), any(UpdateDefinition.class), eq(RefreshToken.class));
    }

    @Test
    void revokeRevokesFamilyOfKnownToken() {
        RefreshToken t = new RefreshToken();
        t.setFamily("fam");
        when(repository.findByTokenHash(RefreshTokenService.hash("tok"))).thenReturn(Optional.of(t));

        service.revoke("tok");

        verify(mongo).updateMulti(any(Query.class), any(UpdateDefinition.class), eq(RefreshToken.class));
    }
}
