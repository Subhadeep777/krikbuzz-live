import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.regex.*;

public class KrikbuzzTimestampLatencyTest {

    static final String BASE =
        "https://krikbuzz-live-production-5e2d3916.up.railway.app";

    static final int CLIENTS = 50;

    static final long ANCHOR_NANO = System.nanoTime();
    static final long ANCHOR_MS = System.currentTimeMillis();

    static final Pattern SEQ = field("seq");
    static final Pattern ROUND = field("roundId");
    static final Pattern STAMP = field("recordedAtEpochMs");

    static final AtomicInteger errors = new AtomicInteger();
    static final AtomicInteger ordering = new AtomicInteger();
    static final AtomicInteger duplicates = new AtomicInteger();
    static final AtomicBoolean closing = new AtomicBoolean();

    static final List<WebSocket> sockets =
        new CopyOnWriteArrayList<>();

    static final ConcurrentMap<Long,
        ConcurrentMap<Integer, Sample>> arrivals =
        new ConcurrentHashMap<>();

    record Sample(double received, long recorded) {}

    record Clock(double low, double high, double rtt) {}

    static Pattern field(String name) {
        return Pattern.compile(
            "\"" + name + "\"\\s*:\\s*(\\d+)"
        );
    }

    static long number(Pattern p, String json) {
        Matcher m = p.matcher(json);
        return m.find() ? Long.parseLong(m.group(1)) : -1L;
    }

    static double now() {
        return ANCHOR_MS +
            (System.nanoTime() - ANCHOR_NANO) / 1_000_000.0;
    }

    static HttpResponse<String> get(
            HttpClient http, String path) throws Exception {

        HttpResponse<String> r = http.send(
            HttpRequest.newBuilder(URI.create(BASE + path))
                .timeout(Duration.ofSeconds(15))
                .GET()
                .build(),
            HttpResponse.BodyHandlers.ofString()
        );

        if (r.statusCode() != 200) {
            throw new IllegalStateException(
                path + " HTTP " + r.statusCode()
            );
        }

        return r;
    }

    static SortedSet<Long> sequences(String json) {

        SortedSet<Long> out = new TreeSet<>();
        Matcher m = SEQ.matcher(json);

        while (m.find()) {
            out.add(Long.parseLong(m.group(1)));
        }

        return out;
    }

    static SortedSet<Long> ballsAfter(
            HttpClient http, long seq) throws Exception {

        return sequences(
            get(http,
                "/api/matches/demo/balls?since=" + seq
            ).body()
        );
    }

    static long baseline(HttpClient http) throws Exception {

        for (int i = 0; i < 10; i++) {

            long round = number(
                ROUND,
                get(http, "/api/matches/demo").body()
            );

            if (round < 0) {
                throw new IllegalStateException("Missing roundId");
            }

            SortedSet<Long> s = sequences(
                get(http,
                    "/api/matches/" + round + "/balls?since=0"
                ).body()
            );

            if (!s.isEmpty()) {
                return s.last();
            }

            Thread.sleep(1000);
        }

        throw new IllegalStateException("No active demo balls");
    }

    static Clock calibrate(HttpClient http) throws Exception {

        Clock best = null;

        for (int i = 0; i < 8; i++) {

            double start = now();

            var r = get(http, "/api/health");

            double end = now();

            long server = Long.parseLong(
                r.headers()
                    .firstValue("X-Server-Epoch-Millis")
                    .orElseThrow()
            );

            Clock c = new Clock(
                server - end - 1,
                server - start + 1,
                end - start
            );

            if (best == null || c.rtt() < best.rtt()) {
                best = c;
            }
        }

        return best;
    }

    static class Listener implements WebSocket.Listener {

        final int id;
        long last;

        final StringBuilder buffer = new StringBuilder();

        Listener(int id, long start) {
            this.id = id;
            this.last = start;
        }

        public void onOpen(WebSocket ws) {
            sockets.add(ws);
            ws.request(1);
        }

        public CompletionStage<?> onText(
                WebSocket ws,
                CharSequence data,
                boolean finalPart) {

            buffer.append(data);

            if (finalPart) {

                double received = now();

                String json = buffer.toString();

                buffer.setLength(0);

                long seq = number(SEQ, json);

                if (seq >= 0) {

                    if (seq < last) {
                        ordering.incrementAndGet();
                    }

                    last = Math.max(last, seq);

                    long stamp = number(STAMP, json);

                    var clients = arrivals.computeIfAbsent(
                        seq, k -> new ConcurrentHashMap<>()
                    );

                    if (clients.putIfAbsent(
                        id, new Sample(received, stamp)
                    ) != null) {
                        duplicates.incrementAndGet();
                    }
                }
            }

            ws.request(1);

            return CompletableFuture.completedFuture(null);
        }

        public void onError(WebSocket ws, Throwable error) {

            if (!closing.get()) {
                errors.incrementAndGet();
            }
        }

        public CompletionStage<?> onClose(
                WebSocket ws, int code, String reason) {

            if (!closing.get()) {
                errors.incrementAndGet();
            }

            return CompletableFuture.completedFuture(null);
        }
    }

    public static void main(String[] args) throws Exception {

        HttpClient http = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(Duration.ofSeconds(20))
            .build();

        List<CompletableFuture<WebSocket>> pending =
            new ArrayList<>();

        try {

            System.out.println("Calibrating server clock...");

            Clock before = calibrate(http);

            long initial = baseline(http);

            System.out.println(
                "Opening 50 simultaneous connections..."
            );

            double setup = now();

            URI uri = URI.create(
                BASE.replace("https://", "wss://")
                + "/ws?matchId=demo&since=" + initial
            );

            for (int i = 0; i < CLIENTS; i++) {

                pending.add(
                    http.newWebSocketBuilder()
                        .connectTimeout(Duration.ofSeconds(90))
                        .buildAsync(
                            uri, new Listener(i, initial)
                        )
                );
            }

            CompletableFuture.allOf(
                pending.toArray(CompletableFuture[]::new)
            ).get(120, TimeUnit.SECONDS);

            System.out.printf(
                "Connected: %d/%d in %.2f seconds%n",
                sockets.size(),
                CLIENTS,
                (now() - setup) / 1000
            );

            SortedSet<Long> warm = ballsAfter(http, initial);

            long checkpoint =
                warm.isEmpty() ? initial : warm.last();

            System.out.println(
                "Measuring new deliveries for 30 seconds..."
            );

            Thread.sleep(30000);

            SortedSet<Long> expected =
                ballsAfter(http, checkpoint);

            Thread.sleep(3000);

            Clock after = calibrate(http);

            double low =
                Math.min(before.low(), after.low()) - 5;

            double high =
                Math.max(before.high(), after.high()) + 5;

            boolean stable =
                Math.max(before.low(), after.low())
                <= Math.min(before.high(), after.high()) + 10;

            int missing = 0;
            int count = 0;
            int unmeasured = 0;

            double maxLow = Double.NEGATIVE_INFINITY;
            double maxHigh = Double.NEGATIVE_INFINITY;
            double maxSpread = 0;

            System.out.println(
                "SEQ       RECEIVED   SPREAD(ms)   LATENCY LOW-HIGH(ms)"
            );

            for (long seq : expected) {

                Map<Integer, Sample> samples =
                    arrivals.getOrDefault(
                        seq, new ConcurrentHashMap<>()
                    );

                count += samples.size();
                missing += CLIENTS - samples.size();

                double first = Double.POSITIVE_INFINITY;
                double last = Double.NEGATIVE_INFINITY;
                double lo = Double.NEGATIVE_INFINITY;
                double hi = Double.NEGATIVE_INFINITY;

                long stamp = -1;

                for (Sample s : samples.values()) {

                    first = Math.min(first, s.received());
                    last = Math.max(last, s.received());

                    if (s.recorded() < 0) {
                        unmeasured++;
                        continue;
                    }

                    if (stamp >= 0 && stamp != s.recorded()) {
                        unmeasured++;
                    }

                    stamp = s.recorded();

                    lo = Math.max(
                        lo, s.received() + low - stamp
                    );

                    hi = Math.max(
                        hi, s.received() + high - stamp
                    );
                }

                double spread =
                    samples.isEmpty() ? 0 : last - first;

                maxSpread = Math.max(maxSpread, spread);
                maxLow = Math.max(maxLow, lo);
                maxHigh = Math.max(maxHigh, hi);

                System.out.printf(
                    "%-9d %-10d %-12.2f %.2f - %.2f%n",
                    seq,
                    samples.size(),
                    spread,
                    lo,
                    hi
                );
            }

            long active = sockets.stream()
                .filter(ws ->
                    !ws.isInputClosed() &&
                    !ws.isOutputClosed()
                )
                .count();

            boolean delivery =
                active == CLIENTS &&
                !expected.isEmpty() &&
                missing == 0 &&
                duplicates.get() == 0 &&
                ordering.get() == 0 &&
                errors.get() == 0;

            String latency =
                !delivery || unmeasured > 0 || !stable
                ? "INCONCLUSIVE"
                : maxLow > 1000
                    ? "EXCEEDED"
                    : maxHigh <= 1000
                        ? "PASS (measured sample)"
                        : "INCONCLUSIVE";

            System.out.println(
                "\n========= FINAL TIMESTAMP RESULTS ========="
            );

            System.out.println("Active clients: " + active);

            System.out.println(
                "Deliveries: " + expected.size()
            );

            System.out.println(
                "Expected messages: " +
                expected.size() * CLIENTS
            );

            System.out.println("Received messages: " + count);
            System.out.println("Missing messages: " + missing);
            System.out.println("Duplicates: " + duplicates.get());
            System.out.println("Ordering errors: " + ordering.get());
            System.out.println("Socket errors: " + errors.get());
            System.out.println("Timestamp issues: " + unmeasured);

            System.out.printf(
                "Calibration uncertainty: %.2f ms%n",
                high - low
            );

            System.out.println(
                "Clock calibration consistent: " + stable
            );

            System.out.printf(
                "Maximum fanout spread: %.2f ms%n",
                maxSpread
            );

            System.out.printf(
                "Maximum latency bounds: %.2f - %.2f ms%n",
                maxLow, maxHigh
            );

            System.out.println(
                "Delivery result: " +
                (delivery ? "PASS" : "FAIL")
            );

            System.out.println(
                "One-second result: " + latency
            );

        } finally {

            closing.set(true);

            pending.forEach(f -> f.cancel(true));

            sockets.forEach(WebSocket::abort);

            System.out.println("All test sockets closed.");
        }
    }
}
