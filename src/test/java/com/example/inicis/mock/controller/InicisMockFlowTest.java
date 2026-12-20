package com.example.inicis.mock.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.example.inicis.mock.service.MockSeedCipher;
import com.example.inicis.mock.service.MockSigner;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "inicis.mock.auth-delay-ms=0",
        "inicis.mock.seed-key=0123456789abcdef",
        "inicis.mock.seed-iv=fedcba9876543210",
        "inicis.mock.lookup-base-url=http://mock-host:9091"
})
class InicisMockFlowTest {

    private static final String MID = "CIC12345678";
    private static final String API_KEY = "mock-api-key";
    private static final String SUCCESS_URL = "http://localhost:8080/realms/cnap/broker/kg-inicis/endpoint/result?k=abc";
    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MockSeedCipher cipher;

    private String newTradeId() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 20);
    }

    private Map<String, String> requestForm(String tradeId) {
        Map<String, String> form = new HashMap<>();
        form.put("MID", MID);
        form.put("mTxid", tradeId);
        form.put("timestamp", "20261220120000");
        form.put("successUrl", SUCCESS_URL);
        form.put("failUrl", SUCCESS_URL);
        form.put("flgFixedUser", "N");
        form.put("authHash", MockSigner.authHash(MID, tradeId, "20261220120000", API_KEY));
        return form;
    }

    private MvcResult postRequest(Map<String, String> form) throws Exception {
        var builder = post("/ui/request");
        form.forEach(builder::param);
        return mockMvc.perform(builder).andReturn();
    }

    private MvcResult process(String tradeId, String action, String scenario) throws Exception {
        var builder = post("/ui/process").param("mTxid", tradeId).param("action", action)
                .param("name", "홍길동").param("selectedBirthDate", "19900101").param("selectedPhoneNo", "01012345678");
        if (scenario != null) {
            builder.param("scenario", scenario);
        }
        return mockMvc.perform(builder).andReturn();
    }

    private JsonNode lookup(String txid) throws Exception {
        String body = mockMvc.perform(post("/api/result").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"MID\":\"" + MID + "\",\"txid\":\"" + txid + "\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return MAPPER.readTree(body);
    }

    private Map<String, String> queryOf(MvcResult result) {
        String location = result.getResponse().getRedirectedUrl();
        Map<String, String> params = new HashMap<>();
        for (String pair : URI.create(location).getRawQuery().split("&")) {
            String[] kv = pair.split("=", 2);
            params.put(kv[0], URLDecoder.decode(kv.length > 1 ? kv[1] : "", StandardCharsets.UTF_8));
        }
        return params;
    }

    @Test
    void request_valid_showsAuthPage() throws Exception {
        MvcResult result = postRequest(requestForm(newTradeId()));

        assertEquals(200, result.getResponse().getStatus());
        assertEquals("auth", result.getModelAndView().getViewName());
    }

    @Test
    void request_missingField_rejected() throws Exception {
        Map<String, String> form = requestForm(newTradeId());
        form.remove("successUrl");

        assertEquals(400, postRequest(form).getResponse().getStatus());
    }

    @Test
    void request_wrongAuthHash_rejected() throws Exception {
        Map<String, String> form = requestForm(newTradeId());
        form.put("authHash", "deadbeef");

        MvcResult result = postRequest(form);

        assertEquals(400, result.getResponse().getStatus());
        assertTrue(result.getModelAndView().getModel().get("error").toString().contains("9302"));
    }

    @Test
    void request_unknownMid_rejected() throws Exception {
        Map<String, String> form = requestForm(newTradeId());
        form.put("MID", "UNKNOWN");

        assertTrue(postRequest(form).getModelAndView().getModel().get("error").toString().contains("9001"));
    }

    @Test
    void request_unregisteredDomain_rejected() throws Exception {
        Map<String, String> form = requestForm(newTradeId());
        form.put("successUrl", "http://evil.example.com/cb");

        assertTrue(postRequest(form).getModelAndView().getModel().get("error").toString().contains("9005"));
    }

    @Test
    void request_urlOver128Bytes_rejected() throws Exception {
        Map<String, String> form = requestForm(newTradeId());
        form.put("successUrl", "http://localhost:8080/" + "a".repeat(120));

        assertEquals(400, postRequest(form).getResponse().getStatus());
    }

    @Test
    void request_duplicateTradeId_rejected() throws Exception {
        String tradeId = newTradeId();
        postRequest(requestForm(tradeId));

        MvcResult second = postRequest(requestForm(tradeId));

        assertTrue(second.getModelAndView().getModel().get("error").toString().contains("9011"));
    }

    @Test
    void fullFlow_success_redirectsWithoutUserDataAndLookupReturnsEncryptedResultOnce() throws Exception {
        String tradeId = newTradeId();
        postRequest(requestForm(tradeId));

        MvcResult processed = process(tradeId, "success", null);

        Map<String, String> query = queryOf(processed);
        assertEquals("0000", query.get("resultCode"));
        assertEquals("http://mock-host:9091/api/result", query.get("authReqUrl"));
        assertEquals("abc", query.get("k"));
        String location = processed.getResponse().getRedirectedUrl();
        assertFalse(location.contains("userCi"));
        assertFalse(location.contains("01012345678"));

        JsonNode result = lookup(query.get("txid"));
        assertEquals("0000", result.get("resultCode").asText());
        assertEquals(tradeId, result.get("mTxid").asText());
        assertEquals("홍길동", cipher.decrypt(result.get("userNm").asText()));
        assertEquals("01012345678", cipher.decrypt(result.get("phoneNum").asText()));
        String ci = cipher.decrypt(result.get("userCi").asText());
        assertTrue(ci.startsWith("MOCKCI-"));
        assertEquals(MockSigner.mac(MID, result.get("signdate").asText(), result.get("userCi").asText(), tradeId,
                query.get("txid")), result.get("mac").asText());

        assertEquals("9301", lookup(query.get("txid")).get("resultCode").asText());
    }

    @Test
    void lookup_unknownTxid_returns9300() throws Exception {
        assertEquals("9300", lookup("TX-DOES-NOT-EXIST").get("resultCode").asText());
    }

    @Test
    void lookup_otherMerchant_returns9302() throws Exception {
        String tradeId = newTradeId();
        postRequest(requestForm(tradeId));
        String txid = queryOf(process(tradeId, "success", null)).get("txid");

        String body = mockMvc.perform(post("/api/result").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"MID\":\"OTHER\",\"txid\":\"" + txid + "\"}"))
                .andReturn().getResponse().getContentAsString();

        assertEquals("9302", MAPPER.readTree(body).get("resultCode").asText());
    }

    @Test
    void lookup_missingParameter_returns9002() throws Exception {
        String body = mockMvc.perform(post("/api/result").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andReturn().getResponse().getContentAsString();

        assertEquals("9002", MAPPER.readTree(body).get("resultCode").asText());
    }

    @Test
    void fullFlow_cancel_redirectsToFailUrlWithoutTxid() throws Exception {
        String tradeId = newTradeId();
        postRequest(requestForm(tradeId));

        Map<String, String> query = queryOf(process(tradeId, "failure", null));

        assertEquals("9100", query.get("resultCode"));
        assertFalse(query.containsKey("txid"));
        assertFalse(query.containsKey("authReqUrl"));
    }

    @Test
    void process_afterCancel_cannotBeReused() throws Exception {
        String tradeId = newTradeId();
        postRequest(requestForm(tradeId));
        process(tradeId, "failure", null);

        assertEquals(400, process(tradeId, "success", null).getResponse().getStatus());
    }

    @Test
    void process_unknownTrade_rejected() throws Exception {
        assertEquals(400, process("NO-SUCH-TRADE", "success", null).getResponse().getStatus());
    }

    @Test
    void scenario_expired_lookupReturns9300() throws Exception {
        String tradeId = newTradeId();
        postRequest(requestForm(tradeId));
        String txid = queryOf(process(tradeId, "success", "EXPIRED")).get("txid");

        assertEquals("9300", lookup(txid).get("resultCode").asText());
    }

    @Test
    void scenario_macMismatch_lookupReturnsWrongMac() throws Exception {
        String tradeId = newTradeId();
        postRequest(requestForm(tradeId));
        String txid = queryOf(process(tradeId, "success", "MAC_MISMATCH")).get("txid");

        JsonNode result = lookup(txid);

        assertEquals("0000", result.get("resultCode").asText());
        assertNotEquals(MockSigner.mac(MID, result.get("signdate").asText(), result.get("userCi").asText(), tradeId, txid),
                result.get("mac").asText());
    }

    @Test
    void ci_isStableAcrossTransactionsForSamePerson() throws Exception {
        String first = newTradeId();
        postRequest(requestForm(first));
        String txid1 = queryOf(process(first, "success", null)).get("txid");
        String second = newTradeId();
        postRequest(requestForm(second));
        String txid2 = queryOf(process(second, "success", null)).get("txid");

        assertEquals(cipher.decrypt(lookup(txid1).get("userCi").asText()),
                cipher.decrypt(lookup(txid2).get("userCi").asText()));
    }
}
