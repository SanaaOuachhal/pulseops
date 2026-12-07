package ma.sanaa.pulseops.ledger;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class LedgerWebTest {

    @Autowired
    MockMvc mvc;

    @Test
    void postsAndFetchesAnEntry() throws Exception {
        String body = mvc.perform(post("/api/entries")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"paymentId":"pay-1","amount":15.00,"currency":"MAD","merchantId":"mch_atlas","type":"CAPTURE"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("POSTED"))
                .andExpect(jsonPath("$.type").value("CAPTURE"))
                .andReturn()
                .getResponse()
                .getContentAsString();

        String entryId = body.replaceAll("(?s).*\"entryId\"\\s*:\\s*\"([^\"]+)\".*", "$1");

        mvc.perform(get("/api/entries/" + entryId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paymentId").value("pay-1"));
    }

    @Test
    void missingEntryIs404() throws Exception {
        mvc.perform(get("/api/entries/does-not-exist"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("not-found"));
    }

    @Test
    void rejectsAnUnknownEntryType() throws Exception {
        mvc.perform(post("/api/entries")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"paymentId":"pay-1","amount":15.00,"currency":"MAD","merchantId":"mch_atlas","type":"VOID"}
                                """))
                .andExpect(status().isBadRequest());
    }
}
