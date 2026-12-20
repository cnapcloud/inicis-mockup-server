package com.example.inicis.mock.controller;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.view.RedirectView;

import com.example.inicis.mock.config.MockProperties;
import com.example.inicis.mock.model.LookupScenario;
import com.example.inicis.mock.model.MockResultCodes;
import com.example.inicis.mock.model.MockTransaction;
import com.example.inicis.mock.service.MockAuthService;
import com.example.inicis.mock.service.MockSeedCipher;
import com.example.inicis.mock.service.MockSigner;
import com.example.inicis.mock.service.MockTransactionStore;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 이니시스 통합인증 Mock.
 *
 * 1. POST /ui/request  : 브라우저가 가맹점 form 을 POST 하면 인증 화면을 보여준다.
 * 2. POST /ui/process  : 인증 결과를 고르면 브라우저를 successUrl/failUrl 로 보낸다. 결과 코드와 조회 URL 만 전달한다.
 * 3. POST /api/result  : 가맹점 서버가 조회 URL 로 JSON POST 하면 암호화된 사용자 정보를 1회만 돌려준다.
 */
@Slf4j
@Controller
@RequiredArgsConstructor
public class InicisMockController {

    static final int MAX_TRADE_ID_BYTES = 20;
    static final int MAX_URL_BYTES = 128;
    private static final DateTimeFormatter SIGN_DATE = DateTimeFormatter.ofPattern("yyyyMMddHHmmss")
            .withZone(ZoneId.of("Asia/Seoul"));

    private final MockProperties properties;
    private final MockTransactionStore store;
    private final MockAuthService authService;
    private final MockSeedCipher cipher;

    @GetMapping("/")
    public String home() {
        return "index";
    }

    @PostMapping("/ui/request")
    public ModelAndView request(@RequestParam Map<String, String> form) {
        String mid = form.get("MID");
        String tradeId = form.get("mTxid");
        String timestamp = form.get("timestamp");
        String successUrl = form.get("successUrl");
        String failUrl = form.get("failUrl");
        String authHash = form.get("authHash");
        log.info("Auth request received. mid={}, tradeId={}", mid, tradeId);

        if (isBlank(mid) || isBlank(tradeId) || isBlank(timestamp) || isBlank(successUrl) || isBlank(failUrl)
                || isBlank(authHash)) {
            return error(MockResultCodes.MISSING_PARAMETER, "필수 요청 값이 누락되었습니다.");
        }
        if (bytes(tradeId) > MAX_TRADE_ID_BYTES || bytes(successUrl) > MAX_URL_BYTES || bytes(failUrl) > MAX_URL_BYTES) {
            return error(MockResultCodes.MISSING_PARAMETER, "요청 값의 길이가 허용 범위를 넘었습니다.");
        }
        MockProperties.Merchant merchant = properties.findMerchant(mid);
        if (merchant == null) {
            return error(MockResultCodes.INVALID_MERCHANT, "유효하지 않은 상점 ID입니다.");
        }
        if (!MockSigner.matches(MockSigner.authHash(mid, tradeId, timestamp, merchant.getApiKey()), authHash)) {
            return error(MockResultCodes.SIGNATURE_FAILED, "전자서명 값 검증에 실패하였습니다.");
        }
        if (!isRegisteredDomain(successUrl) || !isRegisteredDomain(failUrl)) {
            return error(MockResultCodes.INVALID_DOMAIN, "유효하지 않은 도메인입니다.");
        }
        MockTransaction transaction = store.register(tradeId, mid, successUrl, failUrl);
        if (transaction == null) {
            return error(MockResultCodes.ALREADY_PROCESSED, "이미 처리된 요청입니다.");
        }

        if (properties.isAutoSuccess()) {
            String[] user = MockAuthService.TestUsers.getRandomUser();
            return redirectSuccess(transaction, user[0], user[1], user[2], LookupScenario.NORMAL);
        }

        ModelAndView view = new ModelAndView("auth");
        view.addObject("mid", mid);
        view.addObject("tradeId", tradeId);
        view.addObject("testUsers", MockAuthService.TestUsers.USERS);
        return view;
    }

    @PostMapping("/ui/process")
    public ModelAndView process(@RequestParam("mTxid") String tradeId,
                                @RequestParam String action,
                                @RequestParam(required = false) String name,
                                @RequestParam(required = false) String selectedBirthDate,
                                @RequestParam(required = false) String selectedPhoneNo,
                                @RequestParam(required = false) String failureReason,
                                @RequestParam(required = false) String scenario) {
        MockTransaction transaction = store.findPending(tradeId);
        if (transaction == null) {
            return error(MockResultCodes.NOT_FOUND, "인증 기록이 존재하지 않습니다.");
        }
        sleepForAuthDelay();

        if ("success".equals(action)) {
            return redirectSuccess(transaction,
                    isBlank(name) ? "홍길동" : name,
                    isBlank(selectedBirthDate) ? "19900101" : selectedBirthDate,
                    isBlank(selectedPhoneNo) ? "01012345678" : selectedPhoneNo,
                    LookupScenario.from(scenario));
        }
        store.fail(transaction);
        Map<String, String> params = new LinkedHashMap<>();
        params.put("resultCode", MockResultCodes.USER_CANCEL);
        params.put("resultMsg", isBlank(failureReason) ? "사용자 인증 취소" : failureReason);
        log.info("Auth failed. tradeId={}", tradeId);
        return redirect(withQuery(transaction.getFailUrl(), params));
    }

    @PostMapping(value = "/api/result", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public Map<String, Object> result(@RequestBody Map<String, String> body) {
        String mid = body.get("MID");
        String txid = body.get("txid");
        if (isBlank(mid) || isBlank(txid)) {
            return failure(MockResultCodes.MISSING_PARAMETER, "필수 요청 값이 누락되었습니다.");
        }
        MockTransaction transaction = store.findByTxid(txid);
        if (transaction == null || store.isExpired(transaction)) {
            return failure(MockResultCodes.NOT_FOUND, "인증 기록이 존재하지 않습니다.");
        }
        if (!transaction.getMid().equals(mid)) {
            return failure(MockResultCodes.SIGNATURE_FAILED, "전자서명 값 검증에 실패하였습니다.");
        }
        if (!store.markLookedUp(transaction)) {
            return failure(MockResultCodes.LOOKUP_ONCE, "결과조회 요청은 최초 1회만 가능합니다.");
        }
        if (transaction.getScenario() == LookupScenario.EXPIRED) {
            return failure(MockResultCodes.NOT_FOUND, "인증 기록이 존재하지 않습니다.");
        }

        String signDate = SIGN_DATE.format(store.now());
        String encryptedCi = cipher.encrypt(authService.generateCi(transaction.getName(), transaction.getBirthDate()));
        String mac = MockSigner.mac(mid, signDate, encryptedCi, transaction.getTradeId(), txid);
        if (transaction.getScenario() == LookupScenario.MAC_MISMATCH) {
            mac = MockSigner.sha256Hex("tampered", mac);
        }

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("resultCode", MockResultCodes.OK);
        response.put("resultMsg", "OK");
        response.put("txid", txid);
        response.put("mTxid", transaction.getTradeId());
        response.put("signdate", signDate);
        response.put("userNm", cipher.encrypt(transaction.getName()));
        response.put("userBirthday", cipher.encrypt(transaction.getBirthDate()));
        response.put("phoneNum", cipher.encrypt(transaction.getPhoneNumber()));
        response.put("userCi", encryptedCi);
        response.put("mac", mac);
        log.info("Result looked up. tradeId={}, scenario={}", transaction.getTradeId(), transaction.getScenario());
        return response;
    }

    private ModelAndView redirectSuccess(MockTransaction transaction, String name, String birthDate, String phoneNumber,
                                         LookupScenario scenario) {
        transaction.setScenario(scenario);
        String txid = store.complete(transaction, name, birthDate, phoneNumber);
        Map<String, String> params = new LinkedHashMap<>();
        params.put("resultCode", MockResultCodes.OK);
        params.put("resultMsg", "OK");
        params.put("authReqUrl", properties.getLookupBaseUrl() + "/api/result");
        params.put("txid", txid);
        log.info("Auth succeeded. tradeId={}, scenario={}", transaction.getTradeId(), scenario);
        return redirect(withQuery(transaction.getSuccessUrl(), params));
    }

    private static Map<String, Object> failure(String code, String message) {
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("resultCode", code);
        response.put("resultMsg", message);
        return response;
    }

    private static ModelAndView error(String code, String message) {
        ModelAndView view = new ModelAndView("error", HttpStatus.BAD_REQUEST);
        view.addObject("error", "[" + code + "] " + message);
        return view;
    }

    private static ModelAndView redirect(String url) {
        RedirectView view = new RedirectView(url);
        view.setExpandUriTemplateVariables(false);
        view.setExposeModelAttributes(false);
        return new ModelAndView(view);
    }

    static String withQuery(String url, Map<String, String> params) {
        StringBuilder result = new StringBuilder(url);
        char separator = url.contains("?") ? '&' : '?';
        for (Map.Entry<String, String> entry : params.entrySet()) {
            result.append(separator).append(entry.getKey()).append('=')
                    .append(URLEncoder.encode(entry.getValue(), StandardCharsets.UTF_8));
            separator = '&';
        }
        return result.toString();
    }

    private boolean isRegisteredDomain(String url) {
        try {
            String host = URI.create(url).getHost();
            if (host == null) {
                return false;
            }
            return properties.getRegisteredDomains().stream()
                    .anyMatch(domain -> host.equalsIgnoreCase(domain) || host.toLowerCase().endsWith("." + domain.toLowerCase()));
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private void sleepForAuthDelay() {
        if (properties.getAuthDelayMs() > 0) {
            try {
                Thread.sleep(properties.getAuthDelayMs());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    private static int bytes(String value) {
        return value.getBytes(StandardCharsets.UTF_8).length;
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
