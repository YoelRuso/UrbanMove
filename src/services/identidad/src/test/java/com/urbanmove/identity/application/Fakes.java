package com.urbanmove.identity.application;

import com.urbanmove.identity.application.port.out.PasswordHasher;
import com.urbanmove.identity.application.port.out.TokenIssuer;
import com.urbanmove.identity.application.port.out.UserAccountRepository;
import com.urbanmove.identity.domain.EmailAlreadyRegisteredException;
import com.urbanmove.identity.domain.AccessToken;
import com.urbanmove.identity.domain.EmailAddress;
import com.urbanmove.identity.domain.UserAccount;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.UnaryOperator;

/** Dobles de prueba en memoria: permiten probar los casos de uso sin Spring ni base de datos. */
final class Fakes {

    private Fakes() {
    }

    static class InMemoryAccounts implements UserAccountRepository {
        final Map<UUID, UserAccount> store = new HashMap<>();

        @Override
        public UserAccount save(UserAccount account) {
            boolean emailTaken = store.values().stream()
                    .anyMatch(a -> a.email().equals(account.email()) && !a.id().equals(account.id()));
            if (emailTaken) {
                throw new EmailAlreadyRegisteredException();
            }
            store.put(account.id(), account);
            return account;
        }

        @Override
        public boolean update(UUID id, UnaryOperator<UserAccount> change) {
            return store.computeIfPresent(id, (key, account) -> change.apply(account)) != null;
        }

        @Override
        public Optional<UserAccount> findById(UUID id) {
            return Optional.ofNullable(store.get(id));
        }

        @Override
        public Optional<UserAccount> findByEmail(EmailAddress email) {
            return store.values().stream().filter(a -> a.email().equals(email)).findFirst();
        }

        @Override
        public boolean existsByEmail(EmailAddress email) {
            return findByEmail(email).isPresent();
        }
    }

    static class ReversingHasher implements PasswordHasher {
        @Override
        public String hash(String rawPassword) {
            return "hash:" + rawPassword;
        }

        @Override
        public boolean matches(String rawPassword, String hash) {
            return hash(rawPassword).equals(hash);
        }
    }

    static class FixedTokenIssuer implements TokenIssuer {
        @Override
        public AccessToken issue(UserAccount account) {
            return new AccessToken("token-for-" + account.id(), Instant.EPOCH.plusSeconds(900));
        }
    }
}
