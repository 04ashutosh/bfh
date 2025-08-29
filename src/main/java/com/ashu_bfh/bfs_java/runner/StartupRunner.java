package com.ashu_bfh.bfs_java.runner;

import com.ashu_bfh.dto.GenerateWebhookResponse;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.http.*;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

@Component
public class StartupRunner implements CommandLineRunner {

    private final RestTemplate restTemplate;
    private final ObjectMapper mapper = new ObjectMapper();

    public StartupRunner(RestTemplate restTemplate) {
        this.restTemplate = restTemplate;
    }

    @Value("${bfh.name}")  private String name;
    @Value("${bfh.regNo}") private String regNo;
    @Value("${bfh.email}") private String email;

    @Override
    public void run(String... args) {
        try {
            System.out.println("=== Debug Info ===");
            System.out.println("Using name=" + name + ", regNo=" + regNo + ", email=" + email);

            // 1) Generate webhook + token
            String genUrl = "https://bfhldevapigw.healthrx.co.in/hiring/generateWebhook/JAVA";

            GenerateWebhookRequest payload = new GenerateWebhookRequest(name, regNo, email);

            HttpHeaders h = new HttpHeaders();
            h.setContentType(MediaType.APPLICATION_JSON);
            HttpEntity<GenerateWebhookRequest> req = new HttpEntity<>(payload, h);

            System.out.println("Outgoing payload: " + mapper.writeValueAsString(payload));

            ResponseEntity<String> rawResp = restTemplate.exchange(
                    genUrl, HttpMethod.POST, req, String.class);

            System.out.println("Raw JSON response: " + rawResp.getBody());

            if (!rawResp.getStatusCode().is2xxSuccessful() || rawResp.getBody() == null) {
                System.out.println("Failed to generate webhook. Status=" + rawResp.getStatusCode());
                return;
            }

            GenerateWebhookResponse respObj = mapper.readValue(rawResp.getBody(), GenerateWebhookResponse.class);

            String webhook = respObj.getWebhook();
            String token   = respObj.getAccessToken();
            System.out.println("Webhook parsed: " + webhook);
            System.out.println("Token parsed: " + (token != null ? "received" : "missing"));

            // 2) Pick the SQL
            String finalQuery = selectFinalQuery(regNo);
            System.out.println("Final Query to send: " + finalQuery);

            // 3) Submit answer
            HttpHeaders submitHeaders = new HttpHeaders();
            submitHeaders.setContentType(MediaType.APPLICATION_JSON);
            submitHeaders.setBearerAuth(token);

            String queryJson = mapper.writeValueAsString(new FinalQuery(finalQuery));
            System.out.println("Submitting payload: " + queryJson);

            HttpEntity<String> submit = new HttpEntity<>(queryJson, submitHeaders);
            ResponseEntity<String> submitResp = restTemplate.postForEntity(webhook, submit, String.class);

            System.out.println("Submit status: " + submitResp.getStatusCode());
            System.out.println("Submit body: " + submitResp.getBody());

        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private String selectFinalQuery(String regNo) {
        return "SELECT e.EMP_ID, e.FIRST_NAME, e.LAST_NAME, d.DEPARTMENT_NAME, " +
               "COUNT(y.EMP_ID) AS YOUNGER_EMPLOYEES_COUNT " +
               "FROM EMPLOYEE e " +
               "JOIN DEPARTMENT d ON d.DEPARTMENT_ID = e.DEPARTMENT " +
               "LEFT JOIN EMPLOYEE y ON y.DEPARTMENT = e.DEPARTMENT AND y.DOB > e.DOB " +
               "GROUP BY e.EMP_ID, e.FIRST_NAME, e.LAST_NAME, d.DEPARTMENT_NAME " +
               "ORDER BY e.EMP_ID DESC;";
    }

    static class GenerateWebhookRequest {
        private String name;
        private String regNo;
        private String email;

        public GenerateWebhookRequest(String name, String regNo, String email) {
            this.name = name;
            this.regNo = regNo;
            this.email = email;
        }

        public String getName() { return name; }
        public String getRegNo() { return regNo; }
        public String getEmail() { return email; }
    }

    static class FinalQuery {
        private String finalQuery;
        public FinalQuery(String finalQuery) {
            this.finalQuery = finalQuery;
        }
        public String getFinalQuery() { return finalQuery; }
    }
}
