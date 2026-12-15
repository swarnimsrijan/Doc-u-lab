package com.docdost.user_service.support;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/** Registers and logs in users over HTTP for integration tests. */
public record AuthClient(MockMvc mvc, ObjectMapper json) {

    public static final String PASSWORD = "correct-horse-battery";

    /** Registers a user and returns the response's {@code data} node (tokens and user). */
    public JsonNode register(String username) throws Exception {
        String body = mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "email", username + "@example.com", "username", username, "password", PASSWORD))))
                .andReturn().getResponse().getContentAsString();
        return json.readTree(body).path("data");
    }

    public JsonNode login(String identifier, String password) throws Exception {
        String body = mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("identifier", identifier, "password", password))))
                .andReturn().getResponse().getContentAsString();
        return json.readTree(body);
    }

    public static String bearer(JsonNode data) {
        return "Bearer " + data.path("accessToken").asText();
    }
}
