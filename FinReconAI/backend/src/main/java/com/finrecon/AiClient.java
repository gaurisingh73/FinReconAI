package com.finrecon;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import java.util.Map;
import static com.finrecon.Models.*;

@Component
public class AiClient {
    private final RestClient client;
    public AiClient(@Value("${finrecon.ai-url}") String url, RestClient.Builder builder) {
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(4000); factory.setReadTimeout(75000);
        client = builder.baseUrl(url).requestFactory(factory).build();
    }
    public Extraction extract(byte[] data, String filename) {
        var body = new LinkedMultiValueMap<String,Object>();
        body.add("file", new ByteArrayResource(data) { @Override public String getFilename() { return filename; } });
        try {
            var result = client.post().uri("/extract").contentType(MediaType.MULTIPART_FORM_DATA)
                .body(body).retrieve().body(Extraction.class);
            if (result == null || result.invoice() == null) throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "AI service returned no invoice.");
            return result;
        } catch (RestClientResponseException e) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "Invoice extraction failed. Use a supported PDF or manually enter details.", e);
        } catch (RestClientException e) { throw unavailable(e); }
    }
    public Report reconcile(ReconciliationInput input) {
        try {
            Report r = client.post().uri("/reconcile").contentType(MediaType.APPLICATION_JSON)
                .body(input).retrieve().body(Report.class);
            if(r == null || r.checks() == null || r.checks().isEmpty() || r.trace() == null
                || r.eligibleForApproval() != r.checks().stream().allMatch(Check::passed)
                || r.failedCount() != r.checks().stream().filter(c -> !c.passed()).count())
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Invalid reconciliation response.");
            return r;
        } catch (RestClientException e) { throw unavailable(e); }
    }
    @SuppressWarnings("unchecked")
    public Map<String,Object> health() {
        try { return client.get().uri("/health").retrieve().body(Map.class); }
        catch (RestClientException e) { return Map.of("status","unavailable"); }
    }
    private ResponseStatusException unavailable(Exception e) {
        return new ResponseStatusException(HttpStatus.BAD_GATEWAY, "AI service unavailable; no financial status changed.", e);
    }
}
