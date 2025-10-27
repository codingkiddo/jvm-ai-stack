package com.example.gateway.web;

import com.example.gateway.rag.Doc;
import com.example.gateway.rag.DocRepository;
import com.example.gateway.rag.EmbeddingService;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.Map;

@RestController
@RequestMapping("/api")
@CrossOrigin
public class ChatController {

  private final WebClient ollama;
  private final String chatModel;
  private final EmbeddingService embeddingService;
  private final DocRepository repo;

  public ChatController(
      @Value("${app.ollama.base-url}") String baseUrl,
      @Value("${app.ollama.chat-model}") String chatModel,
      EmbeddingService embeddingService,
      DocRepository repo
  ) {
    this.ollama = WebClient.builder().baseUrl(baseUrl).build();
    this.chatModel = chatModel;
    this.embeddingService = embeddingService;
    this.repo = repo;
  }

  @GetMapping(value = "/chat", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
  public Flux<String> chat(@RequestParam String q) {
    var req = Map.of(
        "model", chatModel,
        "prompt", q,
        "stream", true
    );
    return ollama.post()
        .uri("/api/generate")
        .contentType(MediaType.APPLICATION_JSON)
        .bodyValue(req)
        .retrieve()
        .bodyToFlux(Chunk.class)
        .map(Chunk::response)
        .timeout(Duration.ofMinutes(5));
  }

  public record UpsertRequest(String id, String content) {}

  @PostMapping(path = "/embed/upsert", consumes = MediaType.APPLICATION_JSON_VALUE)
  public Mono<Map<String, Object>> upsert(@RequestBody UpsertRequest req) {
    String id = (req.id() == null || req.id().isBlank()) ? java.util.UUID.randomUUID().toString() : req.id();
    return embeddingService.embed(req.content())
        .doOnNext(emb -> repo.upsert(id, req.content(), emb))
        .map(emb -> Map.of("id", id, "dim", emb.length));
  }

  @GetMapping("/search")
  public Mono<java.util.List<Doc>> search(@RequestParam String q, @RequestParam(defaultValue = "5") int k) {
    return embeddingService.embed(q).map(emb -> repo.search(emb, k));
  }

  @JsonIgnoreProperties(ignoreUnknown = true)
  record Chunk(@JsonProperty("response") String response) {}
}
