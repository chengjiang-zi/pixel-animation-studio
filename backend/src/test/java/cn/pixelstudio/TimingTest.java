package cn.pixelstudio;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class TimingTest {
    private final AssetService assets = mock(AssetService.class);
    private final LocalTimingClient model = mock(LocalTimingClient.class);
    private final TimingService service = new TimingService(assets, model);
    private final List<Integer> times = List.of(80,160,100,60);
    private AssetService.Asset asset(List<Integer> values) {
        return new AssetService.Asset(16,16,4,values,1,0,7);
    }

    @Test void disabledModelStillAllowsExactTimingAnalysis() {
        when(assets.metadata("a",1,2)).thenReturn(asset(times));
        var result = service.inspect("a",1,2);
        assertEquals(new TimingService.Analysis(4,400,60,160,2,10.0,false),result);
        var err = assertThrows(ResponseStatusException.class, () -> service.advise("a",1,2));
        assertEquals(503,err.getStatusCode().value());
        verify(model,never()).suggest(anyList());
    }

    @Test void permissionFailurePreventsModelUse() {
        when(assets.metadata("other",1,2)).thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND));
        var err = assertThrows(ResponseStatusException.class, () -> service.advise("other",1,2));
        assertEquals(404,err.getStatusCode().value());
        verifyNoInteractions(model);
    }

    @Test void lateSuggestionCannotDescribeChangedTiming() {
        when(model.configured()).thenReturn(true);
        when(model.suggest(times)).thenReturn("模拟建议");
        when(assets.metadata("a",1,2)).thenReturn(asset(times), asset(List.of(80,120,140,60)));
        assertEquals(409,assertThrows(ResponseStatusException.class,
            () -> service.advise("a",1,2)).getStatusCode().value());
    }

    @Test void loopbackContractContainsOnlyTimingAndRejectsMalformedResponse() throws Exception {
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        var json = new ObjectMapper();
        var request = new AtomicReference<String>();
        var reply = new AtomicReference<>(json.writeValueAsBytes(
            java.util.Map.of("choices",List.of(java.util.Map.of("message",java.util.Map.of("content","模拟建议"))))));
        server.createContext("/v1/chat/completions", e -> {
            request.set(new String(e.getRequestBody().readAllBytes(),java.nio.charset.StandardCharsets.UTF_8));
            byte[] bytes = reply.get();
            e.sendResponseHeaders(200,bytes.length);
            try(var out = e.getResponseBody()) { out.write(bytes); }
        });
        server.start();
        try {
            var client = new LocalTimingClient(json, "test-model",server.getAddress().getPort());
            when(assets.metadata("private-owner",1,2)).thenReturn(asset(times));
            var actual = new TimingService(assets,client).advise("private-owner",1,2);
            assertEquals("模拟建议",actual.text());
            assertEquals(times,actual.sourceMs());
            assertEquals("[80,160,100,60]",json.readTree(request.get()).at("/messages/1/content").asText());
            assertFalse(request.get().contains("private-owner"));
            reply.set("{}".getBytes());
            assertEquals(502,assertThrows(ResponseStatusException.class,
                () -> client.suggest(times)).getStatusCode().value());
        } finally { server.stop(0); }
    }
}
