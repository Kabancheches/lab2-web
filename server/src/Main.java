import com.fastcgi.FCGIInterface;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

public class Main {
  private static final int MAX_BODY_LENGTH = 4096;

  private static List<Result> results = new ArrayList<>();
  private static Validator validator = new Validator();
  private static Checker checker = new Checker();

  public static void main(String[] args) {
    FCGIInterface fcgi = new FCGIInterface();
    while (fcgi.FCGIaccept() >= 0) {
      long startTime = System.nanoTime();
      try {
        Properties env = FCGIInterface.request.params;
        RequestHandler.handleRequest(env, startTime, results, validator, checker);
      } catch (IllegalArgumentException e) {
        String message = e.getMessage();
        if (message == null) {
          message = "Некорректный запрос";
        }
        RequestHandler.sendError(400, "Bad Request", message, "");
      } catch (Exception e) {
        e.printStackTrace();
        RequestHandler.sendError(500, "Internal Server Error", "Внутренняя ошибка сервера", "");
      }
    }
  }

  static String readBody() throws IOException {
    FCGIInterface.request.inStream.fill();

    int contentLength = FCGIInterface.request.inStream.available();
    if (contentLength > MAX_BODY_LENGTH) {
      throw new IllegalArgumentException("Слишком большое тело запроса");
    }
    byte[] buffer = new byte[contentLength];
    int readBytes = FCGIInterface.request.inStream.read(buffer, 0, contentLength);

    return new String(buffer, 0, readBytes, StandardCharsets.UTF_8);
  }

  static void send(int status, String reason, String json, String extraHeaders) {
    byte[] body = json.getBytes(StandardCharsets.UTF_8);
    String headers = "Status: " + status + " " + reason + "\r\n"
        + "Content-Type: application/json; charset=utf-8\r\n"
        + "Content-Length: " + body.length + "\r\n"
        + "Cache-Control: no-store\r\n"
        + extraHeaders
        + "\r\n";
    byte[] head = headers.getBytes(StandardCharsets.US_ASCII);
    System.out.write(head, 0, head.length);
    System.out.write(body, 0, body.length);
    System.out.flush();
  }
}
