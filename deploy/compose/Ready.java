import java.net.URI;
import java.net.http.*;
import java.time.Duration;

class Ready {
    public static void main(String[] args) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:8080/api/health"))
            .timeout(Duration.ofSeconds(4)).GET().build();
        var response = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
        var body = response.body().replaceAll("\\s+", "");
        if (response.statusCode() != 200 || !body.contains("\"code\":\"OK\"")
                || !body.contains("\"status\":\"UP\"")) System.exit(1);
    }
}
