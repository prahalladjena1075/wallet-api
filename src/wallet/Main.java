package wallet;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Tiny HTTP layer on the JDK's built-in server. No libraries needed. */
public class Main {
    static final WalletService service = new WalletService();

    public static void main(String[] args) throws IOException {
        int port = args.length > 0 ? Integer.parseInt(args[0]) : 8080;
        HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);
        server.createContext("/", Main::route);
        server.start();
        System.out.println("Wallet API running on http://localhost:" + port);
    }

    static void route(HttpExchange ex) throws IOException {
        try {
            String method = ex.getRequestMethod();
            String path = ex.getRequestURI().getPath();
            String body = new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);

            if (method.equals("POST") && path.equals("/accounts")) {
                var a = service.createAccount();
                send(ex, 201, "{\"id\":\"" + a.id + "\",\"balance\":0}");

            } else if (method.equals("POST") && path.matches("/accounts/[^/]+/deposit")) {
                String id = path.split("/")[2];
                long bal = service.deposit(id, number(body, "amount"));
                send(ex, 200, "{\"id\":\"" + id + "\",\"balance\":" + bal + "}");

            } else if (method.equals("GET") && path.matches("/accounts/[^/]+")) {
                String id = path.split("/")[2];
                send(ex, 200, "{\"id\":\"" + id + "\",\"balance\":" + service.balance(id) + "}");

            } else if (method.equals("POST") && path.equals("/transfers")) {
                var r = service.transfer(text(body, "from"), text(body, "to"), number(body, "amount"),
                        ex.getRequestHeaders().getFirst("Idempotency-Key"));
                send(ex, 200, "{\"from\":\"" + r.from() + "\",\"to\":\"" + r.to() + "\",\"amount\":" + r.amount()
                        + ",\"fromBalance\":" + r.fromBalance() + ",\"toBalance\":" + r.toBalance() + "}");

            } else {
                throw new WalletException(404, "route not found");
            }
        } catch (WalletException e) {
            send(ex, e.status, "{\"error\":\"" + e.getMessage().replace("\"", "'") + "\"}");
        } catch (ArithmeticException e) {
            send(ex, 400, "{\"error\":\"amount too large\"}");
        } catch (Exception e) {
            send(ex, 500, "{\"error\":\"internal error\"}");
        }
    }

    // Minimal JSON field readers (the API only takes flat objects).
    static String text(String json, String key) {
        Matcher m = Pattern.compile("\"" + key + "\"\\s*:\\s*\"([^\"]*)\"").matcher(json);
        if (!m.find()) throw new WalletException(400, "missing field: " + key);
        return m.group(1);
    }

    static long number(String json, String key) {
        Matcher m = Pattern.compile("\"" + key + "\"\\s*:\\s*(-?\\d+)").matcher(json);
        if (!m.find()) throw new WalletException(400, "missing or invalid whole number: " + key);
        return Long.parseLong(m.group(1));
    }

    static void send(HttpExchange ex, int status, String json) throws IOException {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "application/json");
        ex.sendResponseHeaders(status, bytes.length);
        ex.getResponseBody().write(bytes);
        ex.close();
    }
}
