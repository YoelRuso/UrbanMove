package com.example.identidad.usuario.infrastructure;

import com.example.identidad.usuario.application.port.in.RegisterUserUseCase;
import com.example.identidad.usuario.application.port.in.RegisterUserUseCase.RegisterUserCommand;
import com.example.identidad.usuario.domain.model.Role;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Recorre la API completa (HTTP → casos de uso → JPA → PostgreSQL real). */
@SpringBootTest
@AutoConfigureMockMvc
class AuthApiIntegrationTest extends PostgresIntegrationTest {

    @Autowired
    MockMvc mvc;
    @Autowired
    RegisterUserUseCase registerUser;

    private String uniqueEmail() {
        return "user-" + UUID.randomUUID() + "@example.com";
    }

    private String json(String email, String password) {
        return "{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}";
    }

    private void register(String email, String password) throws Exception {
        mvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON).content(json(email, password)))
                .andExpect(status().isCreated());
    }

    private String login(String email, String password) throws Exception {
        MvcResult result = mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json(email, password)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andReturn();
        return JsonPath.read(result.getResponse().getContentAsString(), "$.accessToken");
    }

    @Test
    void registroLoginYConsultaDelPropioUsuario() throws Exception {
        String email = uniqueEmail();

        mvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON).content(json(email, "clave-segura-1")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.role").value("USER"))
                .andExpect(jsonPath("$.passwordHash").doesNotExist())
                .andExpect(jsonPath("$.password").doesNotExist());

        String token = login(email, "clave-segura-1");

        mvc.perform(get("/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.role").value("USER"));
    }

    @Test
    void registrarElMismoCorreoDosVecesDevuelve409() throws Exception {
        String email = uniqueEmail();
        register(email, "clave-segura-1");

        mvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON).content(json(email, "clave-segura-1")))
                .andExpect(status().isConflict());
    }

    @Test
    void entradasInvalidasDevuelven400() throws Exception {
        mvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON).content(json(uniqueEmail(), "corta")))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON).content(json("no-es-correo", "clave-segura-1")))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void loginIncorrectoDevuelve401() throws Exception {
        String email = uniqueEmail();
        register(email, "clave-segura-1");

        mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON).content(json(email, "incorrecta-123")))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON).content(json(uniqueEmail(), "clave-segura-1")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void sinTokenOConTokenManipuladoSeRechaza() throws Exception {
        mvc.perform(get("/auth/me")).andExpect(status().isUnauthorized());

        String email = uniqueEmail();
        register(email, "clave-segura-1");
        String token = login(email, "clave-segura-1");
        String tampered = token.substring(0, token.length() - 4) + "AAAA";

        mvc.perform(get("/auth/me").header("Authorization", "Bearer " + tampered))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void unUsuarioNormalNoPuedeCambiarRoles() throws Exception {
        String email = uniqueEmail();
        register(email, "clave-segura-1");
        String token = login(email, "clave-segura-1");

        mvc.perform(put("/usuarios/" + UUID.randomUUID() + "/rol").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"ADMIN\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void unAdministradorPuedeConcederElRolDeMantenimiento() throws Exception {
        String adminEmail = uniqueEmail();
        registerUser.register(new RegisterUserCommand(adminEmail, "clave-admin-1", Role.ADMIN));
        String adminToken = login(adminEmail, "clave-admin-1");

        String workerEmail = uniqueEmail();
        MvcResult created = mvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(json(workerEmail, "clave-segura-1")))
                .andExpect(status().isCreated()).andReturn();
        String workerId = JsonPath.read(created.getResponse().getContentAsString(), "$.id");

        mvc.perform(put("/usuarios/" + workerId + "/rol").header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"MAINTENANCE\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("MAINTENANCE"));

        // El rol nuevo llega en el siguiente token.
        String workerToken = login(workerEmail, "clave-segura-1");
        mvc.perform(get("/auth/me").header("Authorization", "Bearer " + workerToken))
                .andExpect(jsonPath("$.role").value("MAINTENANCE"));
    }

    @Test
    void lasClavesPublicasSeExponenSinLaParteSecreta() throws Exception {
        MvcResult result = mvc.perform(get("/.well-known/jwks.json"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.keys[0].kty").value("RSA"))
                .andExpect(jsonPath("$.keys[0].alg").value("RS256"))
                .andReturn();

        String body = result.getResponse().getContentAsString();
        assertThat(body).doesNotContain("\"d\"").doesNotContain("\"p\"").doesNotContain("\"q\"");
    }

    @Test
    void elIdentificadorDeCorrelacionSeDevuelveYSeGeneraSiFalta() throws Exception {
        mvc.perform(get("/actuator/health").header("X-Correlation-Id", "flujo-123"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Correlation-Id", "flujo-123"));

        MvcResult generated = mvc.perform(get("/actuator/health")).andReturn();
        assertThat(generated.getResponse().getHeader("X-Correlation-Id")).isNotBlank();

        // Un valor con caracteres peligrosos se descarta y se sustituye por uno generado.
        MvcResult sanitized = mvc.perform(get("/actuator/health").header("X-Correlation-Id", "malo value"))
                .andReturn();
        assertThat(sanitized.getResponse().getHeader("X-Correlation-Id")).isNotEqualTo("malo value");
    }
}
