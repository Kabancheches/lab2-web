import java.io.IOException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;

class RequestHandler {
  static void handleRequest(Properties env, long startTime, List<Result> results,
      Validator validator, Checker checker) throws IOException {
    String method = env.getProperty("REQUEST_METHOD", "");

    if (method.equals("GET")) {
      sendResults(results);
    } else if (method.equals("POST")) {
      handlePost(env, startTime, results, validator, checker);
    } else if (method.equals("DELETE")) {
      results.clear();
      sendResults(results);
    } else {
      sendError(405, "Method Not Allowed", "Метод " + method + " не поддерживается",
          "Allow: GET, POST, DELETE\r\n");
    }
  }

  private static void handlePost(Properties env, long startTime, List<Result> results,
      Validator validator, Checker checker) throws IOException {
    String contentType = env.getProperty("CONTENT_TYPE", "");
    if (!contentType.startsWith("application/x-www-form-urlencoded")) {
      throw new IllegalArgumentException("Ожидается Content-Type: application/x-www-form-urlencoded");
    }

    Map<String, List<String>> params = parseForm(Main.readBody());

    double x = 0;
    double y = 0;
    List<Double> rs = new ArrayList<>();
    String errorX = null;
    String errorY = null;
    String errorR = null;
    try {
      x = validator.validateX(single(params, "x"));
    } catch (IllegalArgumentException e) {
      errorX = e.getMessage();
    }
    try {
      y = validator.validateY(single(params, "y"));
    } catch (IllegalArgumentException e) {
      errorY = e.getMessage();
    }
    try {
      rs = validator.validateR(params.get("r"));
    } catch (IllegalArgumentException e) {
      errorR = e.getMessage();
    }
    if (errorX != null || errorY != null || errorR != null) {
      sendFieldErrors(errorX, errorY, errorR);
      return;
    }

    for (double r : rs) {
      boolean hit = checker.isHit(x, y, r);
      long execTimeNs = System.nanoTime() - startTime;
      Result result = new Result(results.size() + 1, x, y, r, hit, Instant.now(), execTimeNs);
      results.add(0, result);
    }
    sendResults(results);
  }

  private static String single(Map<String, List<String>> params, String name) {
    List<String> values = params.get(name);
    if (values == null) {
      return null;
    }
    if (values.size() > 1) {
      throw new IllegalArgumentException("Параметр " + name.toUpperCase() + " должен быть один");
    }
    return values.get(0);
  }

  private static Map<String, List<String>> parseForm(String body) {
    Map<String, List<String>> params = new HashMap<>();
    for (String pair : body.split("&")) {
      int eq = pair.indexOf('=');
      if (eq < 0) {
        continue;
      }
      String key = decode(pair.substring(0, eq));
      String value = decode(pair.substring(eq + 1));
      if (!params.containsKey(key)) {
        params.put(key, new ArrayList<>());
      }
      params.get(key).add(value);
    }
    return params;
  }

  private static String decode(String s) {
    try {
      return URLDecoder.decode(s, StandardCharsets.UTF_8);
    } catch (IllegalArgumentException e) {
      throw new IllegalArgumentException("Некорректно закодированные параметры запроса");
    }
  }

  private static void sendResults(List<Result> results) {
    StringBuilder json = new StringBuilder("{\"results\":[");
    for (int i = 0; i < results.size(); i++) {
      if (i > 0) {
        json.append(',');
      }
      json.append(results.get(i).toJson());
    }
    json.append("]}");
    Main.send(200, "OK", json.toString(), "");
  }

  static void sendError(int status, String reason, String message, String extraHeaders) {
    Main.send(status, reason, "{\"error\":" + toJsonString(message) + "}", extraHeaders);
  }

  private static void sendFieldErrors(String errorX, String errorY, String errorR) {
    String json = "{\"errorX\":" + toJsonString(errorX)
        + ",\"errorY\":" + toJsonString(errorY)
        + ",\"errorR\":" + toJsonString(errorR) + "}";
    Main.send(400, "Bad Request", json, "");
  }

  private static String toJsonString(String s) {
    if (s == null) {
      return "null";
    }
    return "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
  }
}
