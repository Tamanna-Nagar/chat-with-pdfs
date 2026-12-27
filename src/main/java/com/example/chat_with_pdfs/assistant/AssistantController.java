package com.example.chat_with_pdfs.assistant;

import com.example.chat_with_pdfs.guardrails.Redactor;
import com.example.chat_with_pdfs.guardrails.TokenBucketLimiter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;

@RestController
@RequestMapping("/api/assistant")
public class AssistantController
{
    private static final Logger log = LoggerFactory.getLogger(AssistantController.class);
    private static final int MAX_MESSAGE_CHARS = 2000;

    private final AssistantService assistant;
    private final TokenBucketLimiter limiter;

    AssistantController(AssistantService client, TokenBucketLimiter limiter)
    {
        this.assistant = client;
        this.limiter = limiter;
    }

    public record AssistantRequest(String conversationId, String message) {}

    @PostMapping
    ResponseEntity<?> route(@RequestBody AssistantRequest req)
    {
        if (req == null || req.message() == null || req.message().isBlank())
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "message is required");

        // Guardrail 1: input length limit (cost and context window)
        if (req.message().length() > MAX_MESSAGE_CHARS)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "message too long: " + req.message().length() + " characters, the limit is " + MAX_MESSAGE_CHARS);

        // Guardrail 2: rate limit per conversation (token bucket)
        String key = (req.conversationId() == null || req.conversationId().isBlank()) ? "default" : req.conversationId();
        TokenBucketLimiter.Result rate = limiter.tryAcquire(key);
        if (!rate.allowed())
        {
            log.warn("RATE LIMIT: conversation {} must wait {}s", Redactor.redact(key), rate.retryAfterSeconds());
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                    .header("Retry-After", String.valueOf(rate.retryAfterSeconds()))
                    .body(Map.of("error", "Too many  requests. Try again in " + rate.retryAfterSeconds() + " seconds."));
        }

        // Guardrail 3: never log raw personal data
        log.info("ASSISTANT request: conversation={} message=\"{}\"", Redactor.redact(key), Redactor.redact(req.message()));

        AssistantService.Reply reply = assistant.answer(req.message());

        log.info("ASSISTANT reply: route={} answer=\"{}\"", reply.route(), Redactor.redact(reply.answer()));
        return ResponseEntity.ok(reply);
    }
}
