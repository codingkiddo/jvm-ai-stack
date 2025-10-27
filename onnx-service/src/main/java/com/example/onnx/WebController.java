package com.example.onnx;

import ai.onnxruntime.*;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.net.URL;
import java.nio.FloatBuffer;
import java.util.*;
import java.awt.Image;
import java.awt.Graphics2D;

@RestController
public class WebController {

  private volatile OrtEnvironment env;
  private volatile OrtSession session;

  @GetMapping("/actuator/healthz")
  public Map<String, Object> healthz() {
    return Map.of("status","UP");
  }

  @GetMapping(value="/api/onnx/classify", produces = MediaType.APPLICATION_JSON_VALUE)
  public synchronized Map<String, Object> classify(@RequestParam String imageUrl) throws Exception {
    ensureModel();
    float[] tensor = preprocessImageToCHW(imageUrl, 224, 224);
    try (OnnxTensor input = OnnxTensor.createTensor(env, FloatBuffer.wrap(tensor), new long[]{1,3,224,224})) {
      OrtSession.Result out = session.run(Collections.singletonMap("data", input));
      OnnxValue val = out.get(0);
      float[] logits = flatten(val);
      int[] top5 = topKIndices(logits, 5);
      return Map.of("top5_indices", top5, "logits_length", logits.length);
    }
  }

  private void ensureModel() throws OrtException {
    if (env == null) env = OrtEnvironment.getEnvironment();
    if (session == null) {
      String modelUrl = "https://github.com/onnx/models/raw/main/vision/classification/squeezenet/model/squeezenet1.0-12.onnx";
      try {
        byte[] bytes = new URL(modelUrl).openStream().readAllBytes();
        session = env.createSession(bytes, new OrtSession.SessionOptions());
      } catch (IOException e) {
        throw new RuntimeException("Failed to load ONNX model", e);
      }
    }
  }

  private static float[] preprocessImageToCHW(String url, int width, int height) throws IOException {
    BufferedImage img = ImageIO.read(new URL(url));
    Image scaled = img.getScaledInstance(width, height, Image.SCALE_SMOOTH);
    BufferedImage resized = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
    Graphics2D g2d = resized.createGraphics();
    g2d.drawImage(scaled, 0, 0, null);
    g2d.dispose();

    float[] chw = new float[3 * width * height];
    int idx = 0;
    for (int c = 0; c < 3; c++) {
      for (int y = 0; y < height; y++) {
        for (int x = 0; x < width; x++) {
          int rgb = resized.getRGB(x, y);
          int r = (rgb >> 16) & 0xFF;
          int g = (rgb >> 8) & 0xFF;
          int b = (rgb) & 0xFF;
          float v = switch (c) {
            case 0 -> r / 255.0f;
            case 1 -> g / 255.0f;
            default -> b / 255.0f;
          };
          chw[idx++] = v;
        }
      }
    }
    return chw;
  }

  private static float[] flatten(OnnxValue v) throws OrtException {
    if (!(v instanceof OnnxTensor t)) throw new IllegalArgumentException("Unexpected ONNX output");
    float[] arr = new float[(int) t.getInfo().getTensorTypeAndShape().getShape().getElementCount()];
    FloatBuffer fb = t.getFloatBuffer();
    fb.get(arr);
    return arr;
  }

  private static int[] topKIndices(float[] arr, int k) {
    int n = arr.length;
    Integer[] idx = new Integer[n];
    for (int i=0;i<n;i++) idx[i] = i;
    Arrays.sort(idx, (a,b) -> Float.compare(arr[b], arr[a]));
    int[] top = new int[Math.min(k, n)];
    for (int i=0;i<top.length;i++) top[i] = idx[i];
    return top;
  }
}
