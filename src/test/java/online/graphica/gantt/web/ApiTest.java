package online.graphica.gantt.web;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Проверки сервера: настоящие запросы, но без открытия порта. */
@SpringBootTest
@AutoConfigureMockMvc
class ApiTest {
    private static final String ANNA = "a".repeat(32);
    private static final String BORIS = "b".repeat(32);
    private static final String VERA = "c".repeat(32);
    private static final String TASK = "{\"name\":\"A\",\"start\":\"2026-12-01\",\"duration\":3}";

    @Autowired
    private MockMvc mvc;

    private ResultActions send(String key, MockHttpServletRequestBuilder request, String json) throws Exception {
        request.header("X-Owner-Key", key);
        if (json != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(json);
        }
        return mvc.perform(request);
    }

    @Test
    void fullPathAndPrivacy() throws Exception {
        send(ANNA, post("/api/projects"), "{\"name\":\"Экзамен\"}")
                .andExpect(status().isCreated()).andExpect(jsonPath("$.id").value(1));
        send(ANNA, post("/api/projects/1/tasks"), TASK).andExpect(status().isCreated());
        send(ANNA, post("/api/projects/1/tasks"), TASK).andExpect(status().isCreated());
        send(ANNA, post("/api/projects/1/tasks/2/links"), "{\"type\":\"AFTER\",\"other\":1}")
                .andExpect(jsonPath("$.tasks[1].start").value("2026-12-04"));
        send(ANNA, put("/api/projects/1/tasks/2/start"), "{\"date\":\"2026-11-01\"}")
                .andExpect(jsonPath("$.accepted").value(false));
        send(ANNA, post("/api/projects/1/tasks/1/links"), "{\"type\":\"AFTER\",\"other\":2}")
                .andExpect(status().isConflict());
        send(ANNA, put("/api/projects/1/tasks/1/done"), "{\"done\":true}")
                .andExpect(jsonPath("$.progress").value(50));
        send(ANNA, put("/api/projects/1/tasks/1/duration"), "{}").andExpect(status().isBadRequest());
        send(ANNA, put("/api/projects/1/tasks/1/end"), "{\"date\":\"+999999-01-01\"}")
                .andExpect(status().isBadRequest());

        send(BORIS, get("/api/projects"), null).andExpect(jsonPath("$.length()").value(0));
        send(BORIS, get("/api/projects/1"), null).andExpect(status().isNotFound());
        send(BORIS, delete("/api/projects/1"), null).andExpect(status().isNotFound());

        send(ANNA, delete("/api/projects/1/tasks/1"), null).andExpect(jsonPath("$.tasks.length()").value(1));
        send(ANNA, delete("/api/projects/1"), null).andExpect(status().isNoContent());
    }

    @Test
    void metadataHistoryAndCopy() throws Exception {
        send(VERA, post("/api/projects"), "{\"name\":\"П\",\"description\":\"Описание\",\"color\":\"#FF0000\",\"icon\":\"Home02\"}")
                .andExpect(status().isCreated()).andExpect(jsonPath("$.color").value("#FF0000"));
        send(VERA, post("/api/projects/1/tasks"),
                "{\"name\":\"A\",\"start\":\"2026-12-01\",\"duration\":3,\"description\":\"Задача\",\"color\":\"#00FF00\",\"urls\":[\"https://example.com\"]}")
                .andExpect(status().isCreated()).andExpect(jsonPath("$.tasks[0].description").value("Задача"));
        send(VERA, patch("/api/projects/1/tasks/1"), "{\"description\":\"Новое\",\"urls\":[]}")
                .andExpect(jsonPath("$.tasks[0].description").value("Новое"));
        send(VERA, post("/api/projects/1/copy"), null)
                .andExpect(status().isCreated()).andExpect(jsonPath("$.name").value("П (копия)"));
        send(VERA, post("/api/workspace/undo"), null)
                .andExpect(jsonPath("$.projects.length()").value(1));
        send(VERA, post("/api/workspace/redo"), null)
                .andExpect(jsonPath("$.projects.length()").value(2));
        send(VERA, get("/api/workspace"), null)
                .andExpect(jsonPath("$.persistent").value(false))
                .andExpect(jsonPath("$.canRedo").value(false));
    }

    @Test
    void moveTaskOrder() throws Exception {
        String key = "d".repeat(32);
        send(key, post("/api/projects"), "{\"name\":\"Порядок\"}").andExpect(status().isCreated());
        send(key, post("/api/projects/1/tasks"), TASK).andExpect(status().isCreated());
        send(key, post("/api/projects/1/tasks"), TASK).andExpect(status().isCreated());
        send(key, post("/api/projects/1/tasks"), TASK).andExpect(status().isCreated());
        send(key, put("/api/projects/1/tasks/3/position"), "{\"beforeId\":1}")
                .andExpect(jsonPath("$.tasks[0].id").value(3))
                .andExpect(jsonPath("$.tasks[1].id").value(1));
        send(key, put("/api/projects/1/tasks/3/position"), "{\"beforeId\":null}")
                .andExpect(jsonPath("$.tasks[2].id").value(3));
        send(key, put("/api/projects/1/tasks/3/position"), "{\"beforeId\":999}")
                .andExpect(status().isBadRequest());
    }

    @Test
    void shortKeyIsRefused() throws Exception {
        send("123", get("/api/projects"), null).andExpect(status().isBadRequest());
    }
}
