import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.*;

/**
 * Quiz Leaderboard System
 * -----------------------
 * Polls the validator API 10 times (poll=0 to poll=9),
 * deduplicates events using (roundId + participant) as a composite key,
 * aggregates scores, and submits the final leaderboard once.
 */
public class QuizLeaderboard {

    // ── Configuration ─────────────────────────────────────────────────────────
    private static final String BASE_URL   = "https://devapigw.vidalhealthtpa.com/srm-quiz-task";
    private static final String REG_NO     = "2024CS101";   // <-- change to your reg number
    private static final int    TOTAL_POLLS = 10;
    private static final int    DELAY_MS    = 5000;         // 5 seconds between polls

    public static void main(String[] args) throws Exception {

        HttpClient client = HttpClient.newHttpClient();

        // ── Step 1 & 2: Poll the API 10 times and collect all events ──────────
        // Key: "roundId|participant"  →  ensures deduplication
        Set<String>            seenKeys  = new HashSet<>();
        Map<String, Integer>   scores    = new LinkedHashMap<>();

        System.out.println("=== Quiz Leaderboard System ===");
        System.out.println("Registration Number: " + REG_NO);
        System.out.println("Starting 10 polls with 5-second delay between each...\n");

        for (int poll = 0; poll < TOTAL_POLLS; poll++) {
            System.out.printf("[Poll %d/%d] Fetching data...%n", poll + 1, TOTAL_POLLS);

            String url = BASE_URL + "/quiz/messages?regNo=" + REG_NO + "&poll=" + poll;
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .header("Content-Type", "application/json")
                    .GET()
                    .build();

            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            
            // ✅ STATUS CHECK (IMPORTANT)
            if (response.statusCode() != 200) {
                System.out.println("Error: Failed to fetch poll " + poll + " | HTTP Status: " + response.statusCode());
                break;
            }
            
            String body = response.body();
            System.out.println("  Response: " + body);

            // ── Step 3: Deduplicate and aggregate ─────────────────────────────
            processResponse(body, seenKeys, scores);

            // Wait 5 seconds between polls (skip after last poll)
            if (poll < TOTAL_POLLS - 1) {
                System.out.printf("  Waiting %d seconds before next poll...%n%n", DELAY_MS / 1000);
                Thread.sleep(DELAY_MS);
            }
        }

        // ── Step 5 & 6: Build sorted leaderboard and compute total ────────────
        System.out.println("\n=== Aggregated Scores (after deduplication) ===");
        scores.forEach((participant, score) ->
                System.out.printf("  %-20s -> %d%n", participant, score));

        List<Map.Entry<String, Integer>> sortedEntries = new ArrayList<>(scores.entrySet());
        sortedEntries.sort((a, b) -> b.getValue() - a.getValue());   // descending by score

        int totalScore = sortedEntries.stream().mapToInt(Map.Entry::getValue).sum();

        System.out.println("\n=== Final Leaderboard (sorted by totalScore DESC) ===");
        int rank = 1;
        for (Map.Entry<String, Integer> entry : sortedEntries) {
            System.out.printf("  #%d  %-20s  %d pts%n", rank++, entry.getKey(), entry.getValue());
        }
        System.out.println("\n  Combined Total Score: " + totalScore);

        // ── Step 7: Submit leaderboard once ───────────────────────────────────
        String leaderboardJson = buildLeaderboardJson(sortedEntries);
        String submitPayload   = "{\"regNo\":\"" + REG_NO + "\",\"leaderboard\":" + leaderboardJson + "}";

        System.out.println("\n=== Submitting Leaderboard ===");
        System.out.println("  Payload: " + submitPayload);

        HttpRequest submitRequest = HttpRequest.newBuilder()
                .uri(URI.create(BASE_URL + "/quiz/submit"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(submitPayload))
                .build();

        HttpResponse<String> submitResponse = client.send(submitRequest, HttpResponse.BodyHandlers.ofString());
        System.out.println("\n=== Submission Result ===");
        System.out.println("  HTTP Status : " + submitResponse.statusCode());
        System.out.println("  Response    : " + submitResponse.body());
        System.out.println("Submission completed successfully.");
    }

    /**
     * Parses a raw JSON response string, deduplicates events by (roundId + participant),
     * and accumulates scores into the shared map.
     *
     * Manual parsing avoids any external library dependency.
     */
    private static void processResponse(String json,
                                         Set<String> seenKeys,
                                         Map<String, Integer> scores) {
        // Extract the "events" array from the JSON string
        int eventsStart = json.indexOf("\"events\"");
        if (eventsStart == -1) {
            System.out.println("  [WARN] No 'events' key found in response.");
            return;
        }

        // Find the array boundaries
        int arrayStart = json.indexOf('[', eventsStart);
        int arrayEnd   = json.lastIndexOf(']');
        if (arrayStart == -1 || arrayEnd == -1) return;

        String eventsArray = json.substring(arrayStart + 1, arrayEnd);

        // Split individual event objects by "}" separator
        String[] rawObjects = eventsArray.split("\\}");

        for (String obj : rawObjects) {
            obj = obj.trim();
            if (obj.isEmpty() || obj.equals(",")) continue;

            String roundId    = extractValue(obj, "roundId");
            String participant = extractValue(obj, "participant");
            String scoreStr   = extractValue(obj, "score");

            if (roundId == null || participant == null || scoreStr == null) continue;

            // ── Deduplication key: roundId + participant ───────────────────
            String dedupKey = roundId + "|" + participant;

            if (seenKeys.contains(dedupKey)) {
                System.out.printf("  [SKIP]  Duplicate event: roundId=%s, participant=%s%n",
                        roundId, participant);
            } else {
                seenKeys.add(dedupKey);
                int score = Integer.parseInt(scoreStr.trim());
                scores.merge(participant, score, Integer::sum);
                System.out.printf("  [ADD]   roundId=%-6s participant=%-15s score=%d%n",
                        roundId, participant, score);
            }
        }
    }

    /**
     * Extracts a value for a given key from a simplified JSON object fragment.
     * Handles both string values ("key":"value") and numeric values ("key":42).
     */
    private static String extractValue(String fragment, String key) {
        String searchKey = "\"" + key + "\"";
        int keyIdx = fragment.indexOf(searchKey);
        if (keyIdx == -1) return null;

        int colonIdx = fragment.indexOf(':', keyIdx + searchKey.length());
        if (colonIdx == -1) return null;

        String rest = fragment.substring(colonIdx + 1).trim();

        if (rest.startsWith("\"")) {
            // String value: extract between quotes
            int end = rest.indexOf('"', 1);
            return end == -1 ? null : rest.substring(1, end);
        } else {
            // Numeric value: read until comma, space, or end
            int end = rest.length();
            for (int i = 0; i < rest.length(); i++) {
                char c = rest.charAt(i);
                if (c == ',' || c == '}' || c == ' ' || c == '\n') { end = i; break; }
            }
            return rest.substring(0, end).trim();
        }
    }

    /**
     * Builds a JSON array string from the sorted leaderboard entries.
     * Example: [{"participant":"Alice","totalScore":100},{"participant":"Bob","totalScore":80}]
     */
    private static String buildLeaderboardJson(List<Map.Entry<String, Integer>> entries) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < entries.size(); i++) {
            Map.Entry<String, Integer> e = entries.get(i);
            sb.append("{\"participant\":\"")
              .append(e.getKey())
              .append("\",\"totalScore\":")
              .append(e.getValue())
              .append("}");
            if (i < entries.size() - 1) sb.append(",");
        }
        sb.append("]");
        return sb.toString();
    }
}
