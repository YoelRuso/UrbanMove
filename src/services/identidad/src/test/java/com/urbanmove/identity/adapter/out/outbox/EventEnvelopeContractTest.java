package com.urbanmove.identity.adapter.out.outbox;

import com.urbanmove.identity.contract.Contracts;
import com.urbanmove.identity.domain.EmailAddress;
import com.urbanmove.identity.domain.Role;
import com.urbanmove.identity.domain.UserAccount;
import com.urbanmove.identity.domain.UserRegistered;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** El evento que escribe Identidad en el outbox cumple su JSON Schema de src/contracts/events. */
class EventEnvelopeContractTest {

    private final JsonMapper json = JsonMapper.builder().build();

    @Test
    void userRegisteredMatchesItsContractAndCarriesNoPersonalData() {
        Instant now = Instant.parse("2026-12-02T09:03:30Z");
        UserAccount account = UserAccount.register(new EmailAddress("ana@example.com"), "secret-hash", Role.USER, now);

        String message = json.writeValueAsString(
                EventEnvelope.of(new UserRegistered(account, now), UUID.randomUUID(), UUID.randomUUID()));

        Contracts.assertValidEvent("UserRegistered", message);
        JsonNode node = json.readTree(message);
        assertThat(node.get("source").asString()).isEqualTo("identidad");
        assertThat(node.get("payload").get("userId").asString()).isEqualTo(account.id().toString());
        assertThat(node.get("payload").get("role").asString()).isEqualTo("USER");
        assertThat(message).doesNotContain("ana@example.com").doesNotContain("secret-hash");
    }
}
