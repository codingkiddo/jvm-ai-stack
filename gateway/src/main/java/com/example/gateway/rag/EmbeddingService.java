package com.example.gateway.rag;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.util.List;

@Service
public class EmbeddingService {

  private final WebClient client;
  private final String model;

  public EmbeddingService(
      @Value("${app.ollama.base-url}") String baseUrl,
      @Value("${app.ollama.embed-model}") String model
  ) {
    this.client = WebClient.builder()
        .baseUrl(baseUrl)
        .build();
    this.model = model;
  }

  public Mono<float[]> embed(String text) {
    return client.post()
        .uri("/api/embeddings")
        .contentType(MediaType.APPLICATION_JSON)
        .bodyValue(new EmbeddingRequest(model, text))
        .retrieve()
        .bodyToMono(EmbeddingResponse.class)
        .map(resp -> {
          float[] arr = new float[resp.embedding().size()];
          for (int i = 0; i < arr.length; i++) arr[i] = resp.embedding().get(i).floatValue();
          return arr;
        });
  }

  record EmbeddingRequest(String model, String prompt) {}
  @JsonIgnoreProperties(ignoreUnknown = true)
  record EmbeddingResponse(@JsonProperty("embedding") List<Double> embedding) {}
}
