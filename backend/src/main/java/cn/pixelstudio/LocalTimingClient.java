package cn.pixelstudio;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.*;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Semaphore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/** No remote URL, proxy, redirect or credential. Only ordered durations leave the application. */
@Component
class LocalTimingClient {
    private final ObjectMapper json;
    private final String model;
    private final int port;
    private final Semaphore capacity = new Semaphore(1);

    LocalTimingClient(ObjectMapper json, @Value("${pixel.timing.model:}") String model,
                      @Value("${pixel.timing.port:11434}") int port) {
        this.json = json;
        this.model = model.trim();
        this.port = port;
    }

    boolean configured() {
        return !model.isBlank() && port >= 1024 && port <= 65535;
    }

    String suggest(List<Integer> durations) {
        if (!capacity.tryAcquire())
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Local model busy");
        HttpURLConnection connection = null;
        try {
            var messages = List.of(
                Map.of("role","system","content","你是动画节奏助手。只依据按帧序给出的毫秒数，用中文指出一处停顿并给出一个保持总长的可选调整。不要推测画面或人物。限制在120字以内，纯文本。"),
                Map.of("role","user","content",json.writeValueAsString(durations)));
            var payload = json.writeValueAsBytes(Map.of("model", model, "messages", messages,
                "stream", false, "max_tokens", 256, "temperature", 0.2));
            var endpoint = URI.create("http://127.0.0.1:" + port + "/v1/chat/completions");
            connection = (HttpURLConnection) endpoint.toURL().openConnection(Proxy.NO_PROXY);
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(1500);
            connection.setReadTimeout(20000);
            connection.setRequestMethod("POST");
            connection.setRequestProperty("Content-Type", "application/json");
            connection.setDoOutput(true);
            connection.setFixedLengthStreamingMode(payload.length);
            try (var output = connection.getOutputStream()) { output.write(payload); }
            if (connection.getResponseCode() != 200) throw new IOException("Model failed");
            try (var input = connection.getInputStream()) {
                var bytes = input.readNBytes(65537);
                if (bytes.length > 65536) throw new IOException("Response too large");
                var content = json.readTree(bytes).at("/choices/0/message/content");
                if (!content.isTextual() || content.asText().isBlank() || content.asText().length() > 1200)
                    throw new IOException("Invalid model response");
                return content.asText().strip();
            }
        } catch (IOException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Local model unavailable");
        } finally {
            if (connection != null) connection.disconnect();
            capacity.release();
        }
    }
}
