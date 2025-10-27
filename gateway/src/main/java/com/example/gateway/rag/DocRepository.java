package com.example.gateway.rag;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.stream.Collectors;

@Repository
public class DocRepository {
  private final JdbcTemplate jdbc;

  public DocRepository(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public void upsert(String id, String content, float[] embedding) {
    String vec = "[" + java.util.Arrays.stream(embedding)
        .mapToObj(f -> Float.toString(f))
        .collect(Collectors.joining(",")) + "]";

    String sql = "INSERT INTO documents (id, content, embedding) " +
                 "VALUES (?, ?, ?::vector) " +
                 "ON CONFLICT (id) DO UPDATE SET content = EXCLUDED.content, embedding = EXCLUDED.embedding";
    jdbc.update(sql, id, content, vec);
  }

  public List<Doc> search(float[] query, int k) {
    String vec = "[" + java.util.Arrays.stream(query)
        .mapToObj(f -> Float.toString(f))
        .collect(Collectors.joining(",")) + "]";

    String sql = "SELECT id, content, (embedding <-> ?::vector) AS distance " +
                 "FROM documents " +
                 "ORDER BY embedding <-> ?::vector " +
                 "LIMIT ?";
    return jdbc.query(sql, (rs, i) -> new Doc(rs.getString("id"), rs.getString("content"), rs.getDouble("distance")),
      vec, vec, k);
  }
}
