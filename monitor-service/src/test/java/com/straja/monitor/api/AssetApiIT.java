package com.straja.monitor.api;

import static org.hamcrest.Matchers.hasKey;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import com.jayway.jsonpath.JsonPath;
import com.straja.monitor.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

class AssetApiIT extends IntegrationTest {

    @Test
    void analystCreatesReadsUpdatesAndAdminDeletesAsset() throws Exception {
        String name = unique("web");
        String location = mvc.perform(post("/api/assets").with(analyst())
                        .contentType(MediaType.APPLICATION_JSON).content(assetJson(name, "demo-nginx")))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.name").value(name))
                .andExpect(jsonPath("$.enabled").value(true))
                .andReturn().getResponse().getHeader("Location");

        mvc.perform(get(location).with(viewer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.host").value("demo-nginx"))
                .andExpect(jsonPath("$.createdAt").isString());

        mvc.perform(put(location).with(analyst())
                        .contentType(MediaType.APPLICATION_JSON).content(assetJson(name, "10.10.1.5")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.host").value("10.10.1.5"));

        mvc.perform(delete(location).with(analyst())).andExpect(status().isForbidden());
        mvc.perform(delete(location).with(admin())).andExpect(status().isNoContent());
        mvc.perform(get(location).with(viewer()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void listIsPaginated() throws Exception {
        mvc.perform(post("/api/assets").with(analyst())
                .contentType(MediaType.APPLICATION_JSON).content(assetJson(unique("a"), "demo-nginx")));

        mvc.perform(get("/api/assets?page=0&size=1").with(viewer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.size").value(1))
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.totalElements").isNumber());
    }

    @Test
    void unknownSortPropertyIsBadRequest() throws Exception {
        mvc.perform(get("/api/assets?sort=password").with(viewer()))
                .andExpect(status().isBadRequest());
    }

    @Test
    void hostOutsideAllowlistIsRejected() throws Exception {
        mvc.perform(post("/api/assets").with(analyst())
                        .contentType(MediaType.APPLICATION_JSON).content(assetJson(unique("x"), "8.8.8.8")))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("allowlist")));
    }

    @Test
    void invalidBodyReturnsProblemDetailWithFieldErrors() throws Exception {
        mvc.perform(post("/api/assets").with(analyst())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"\",\"host\":\"http://x/y\",\"type\":\"SERVER\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(header().string("Content-Type", "application/problem+json"))
                .andExpect(jsonPath("$.errors", hasKey("name")))
                .andExpect(jsonPath("$.errors", hasKey("host")))
                .andExpect(jsonPath("$.errors", hasKey("criticality")));
    }

    @Test
    void duplicateNameConflicts() throws Exception {
        String name = unique("dup");
        mvc.perform(post("/api/assets").with(analyst())
                .contentType(MediaType.APPLICATION_JSON).content(assetJson(name, "demo-nginx")))
                .andExpect(status().isCreated());

        mvc.perform(post("/api/assets").with(analyst())
                        .contentType(MediaType.APPLICATION_JSON).content(assetJson(name.toUpperCase(), "demo-nginx")))
                .andExpect(status().isConflict());
    }

    @Test
    void viewerCannotWriteAndAnonymousIsUnauthorized() throws Exception {
        mvc.perform(post("/api/assets").with(viewer())
                        .contentType(MediaType.APPLICATION_JSON).content(assetJson(unique("v"), "demo-nginx")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/assets")).andExpect(status().isUnauthorized());
    }

    @Test
    void checksAreCreatedWithDefaultsAndListedPerAsset() throws Exception {
        String asset = mvc.perform(post("/api/assets").with(analyst())
                        .contentType(MediaType.APPLICATION_JSON).content(assetJson(unique("c"), "demo-nginx")))
                .andReturn().getResponse().getContentAsString();
        long assetId = ((Number) JsonPath.read(asset, "$.id")).longValue();

        mvc.perform(post("/api/assets/{id}/checks", assetId).with(analyst())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"HTTP\",\"intervalSeconds\":10,\"timeoutMs\":2000,\"failureThreshold\":3}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.port").value(80))
                .andExpect(jsonPath("$.path").value("/"))
                .andExpect(jsonPath("$.consecutiveFailures").value(0));

        mvc.perform(post("/api/assets/{id}/checks", assetId).with(analyst())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"TCP\",\"intervalSeconds\":10,\"timeoutMs\":2000,\"failureThreshold\":3}"))
                .andExpect(status().isUnprocessableContent());

        mvc.perform(post("/api/assets/{id}/checks", assetId).with(analyst())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"TCP\",\"port\":22,\"intervalSeconds\":5,\"timeoutMs\":2000,\"failureThreshold\":3}"))
                .andExpect(status().isBadRequest());

        mvc.perform(get("/api/assets/{id}/checks", assetId).with(viewer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));

        mvc.perform(post("/api/assets/{id}/checks", 999_999).with(analyst())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"TCP\",\"port\":22,\"intervalSeconds\":10,\"timeoutMs\":2000,\"failureThreshold\":3}"))
                .andExpect(status().isNotFound());
    }

    private static String assetJson(String name, String host) {
        return """
                {"name":"%s","host":"%s","type":"SERVER","criticality":"HIGH","location":"HOME"}
                """.formatted(name, host);
    }

    private static String unique(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString().substring(0, 8);
    }
}
