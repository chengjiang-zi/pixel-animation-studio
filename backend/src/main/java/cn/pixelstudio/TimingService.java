package cn.pixelstudio;

import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
class TimingService {
    record Analysis(int frames, int totalMs, int shortestMs, int longestMs,
                    int firstLongestFrame, double averageFps, boolean modelConfigured) {}
    record Advice(List<Integer> sourceMs, String text) {}

    private final AssetService assets;
    private final LocalTimingClient client;

    TimingService(AssetService assets, LocalTimingClient client) {
        this.assets = assets;
        this.client = client;
    }

    Analysis inspect(String name, long project, long animation) {
        var durations = assets.metadata(name, project, animation).durations();
        var stats = durations.stream().mapToInt(Integer::intValue).summaryStatistics();
        return new Analysis(durations.size(), Math.toIntExact(stats.getSum()), stats.getMin(),
            stats.getMax(), durations.indexOf(stats.getMax()) + 1,
            Math.round(100000.0 * durations.size() / stats.getSum()) / 100.0, client.configured());
    }

    Advice advise(String name, long project, long animation) {
        // Resolve the authenticated owner's asset before any request to the model.
        var times = assets.metadata(name, project, animation).durations();
        if (!client.configured())
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Local model not configured");
        String text = client.suggest(times);
        if (!times.equals(assets.metadata(name, project, animation).durations()))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Timing changed during analysis");
        return new Advice(times, text);
    }
}
